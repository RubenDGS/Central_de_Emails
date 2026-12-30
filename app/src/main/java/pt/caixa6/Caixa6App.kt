package pt.caixa6

import android.app.ActivityManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebResponse
import org.mozilla.geckoview.WebNotification
import org.mozilla.geckoview.WebNotificationDelegate
import java.net.HttpURLConnection
import java.net.URLDecoder
import java.net.URL
import java.util.concurrent.TimeUnit

class Caixa6App : Application(), Configuration.Provider {

    private class GmailApiException(
        val httpCode: Int,
        message: String
    ) : IllegalStateException(message)


    companion object {
        const val GMAIL_MODIFY =
            "https://www.googleapis.com/auth/gmail.modify"
    }

    interface UnreadListener {
        fun onUnreadChanged(accountId: String, count: Int)
    }

    override val workManagerConfiguration: Configuration
        get() =
            Configuration.Builder()
                .setMinimumLoggingLevel(Log.INFO)
                .build()

    interface SapoPreviewListener {
        fun onSapoPreviewChanged(accountId: String)
    }
    private val sapoPreviews = SapoPreviewSessions<GeckoSession>()
    private val previewListeners = mutableSetOf<SapoPreviewListener>()
    fun addPreviewListener(listener: SapoPreviewListener) { previewListeners.add(listener) }
    fun removePreviewListener(listener: SapoPreviewListener) { previewListeners.remove(listener) }
    fun getSapoPreview(accountId: String): GeckoSession? = sapoPreviews.get(accountId)
    fun closeSapoPreview(accountId: String, expected: GeckoSession? = null) {
        val page = sapoPreviews.take(accountId, expected) ?: return
        // Detach its view before closing Gecko; the mail session is untouched.
        previewListeners.toList().forEach { it.onSapoPreviewChanged(accountId) }
        page.setFocused(false)
        page.setActive(false)
        if (page.isOpen) page.close()
    }

    private fun isInternalSapoWindow(uri: String): Boolean {
        if (uri == "about:blank") return true
        val parsed = try { Uri.parse(if (uri.startsWith("blob:")) uri.removePrefix("blob:") else uri) }
            catch (_: Exception) { return false }
        val host = parsed.host?.lowercase() ?: return false
        return parsed.scheme in setOf("http", "https") &&
            (host == "mail.sapo.pt" || host.endsWith(".sapo.pt"))
    }

    private fun createSapoPreview(accountId: String): GeckoSession {
        // onNewSession requires a NEW, UNOPENED session. Gecko opens it with
        // the opener's runtime and loads the requested URI itself.
        val page = GeckoSession(GeckoSessionSettings.Builder()
            .contextId("central-emails-$accountId")
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE).build())
        page.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) { closeSapoPreview(accountId, session) }
            override fun onCrash(session: GeckoSession) { closeSapoPreview(accountId, session) }
            override fun onKill(session: GeckoSession) { closeSapoPreview(accountId, session) }
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) { saveSapoDownload(response) }
        })
        page.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny>? {
                val scheme = Uri.parse(request.uri).scheme?.lowercase()
                if (scheme in setOf("mailto", "tel")) {
                    openExternalUri(request.uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                    if (isInternalSapoWindow(request.uri)) session.loadUri(request.uri)
                    else openExternalUri(request.uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return null
            }
        })
        val previous = sapoPreviews.put(accountId, page)
        // GeckoResult listeners may themselves be queued. Attaching an unopened
        // session to a GeckoView could open a second runtime and break the popup.
        fun showWhenOpened(attempt: Int = 0) {
            if (!page.isOpen) {
                if (attempt < 600) handler.postDelayed({ showWhenOpened(attempt + 1) }, 50)
                else closeSapoPreview(accountId, page)
                return
            }
            if (sapoPreviews.get(accountId) !== page) { page.close();return }
            previewListeners.toList().forEach { it.onSapoPreviewChanged(accountId) }
            if (previous?.isOpen == true) previous.close()
        }
        handler.post { showWhenOpened() }
        return page
    }

    private var runtime: GeckoRuntime? = null
    private var sapoExtension: WebExtension? = null
    private var sapoInstallationFailed = false
    private val pendingMonitorLoads = java.util.IdentityHashMap<GeckoSession, String>()

    private val sapoPorts = java.util.IdentityHashMap<GeckoSession, WebExtension.Port>()
    private val sapoHealth = mutableMapOf<String, SapoMonitorHealth>()
    private fun health(accountId: String) = sapoHealth.getOrPut(accountId) { SapoMonitorHealth() }

    private val pendingMonitorSessions =
        mutableListOf<Pair<String, GeckoSession>>()

    private val handler =
        Handler(Looper.getMainLooper())

    private val sapoSessions = SapoSessions<GeckoSession>()
    val sessions = sapoSessions.browsing
    private val monitoringSessions = sapoSessions.monitoring

    var selectedAccountId: String = "rita_sapo"
        private set

    private var attachmentSession: GeckoSession? = null

    fun protectSapoAttachmentSession(session: GeckoSession?) {
        attachmentSession = session
    }

    private fun isAttachmentProtected(accountId: String): Boolean =
        attachmentSession != null && sessions[accountId] === attachmentSession


    private var notificationHintAccountId: String? = null
    private var notificationHintUntil = 0L

    private val lastWebNotificationAt =
        mutableMapOf<String, Long>()

    private val lastSapoMonitorNotificationAt =
        mutableMapOf<String, Long>()

    private val unreadCounts =
        linkedMapOf<String, Int>()

    private val sapoBadgePolicy = SapoBadgePolicy()

    private val unreadListeners =
        mutableSetOf<UnreadListener>()

    /*
     * Última vez em que o monitor SAPO conseguiu realmente ler a INBOX.
     * Serve para distinguir uma página SAPO carregada de uma página de erro
     * do GeckoView (DNS/rede/etc.).
     */
    private val sapoChecks = SapoCheckProgress()

    private val sapoLastStateAt =
        mutableMapOf<String, Long>()

    override fun onCreate() {
        super.onCreate()

        DEFAULT_ACCOUNTS.forEach { account ->
            unreadCounts[account.id] =
                if (account.id == "rita_gmail") {
                    0
                } else {
                    loadUnread(account.id)
                }
        }

        if (isMainApplicationProcess()) {
            createNotificationChannel()

            try {
                schedulePeriodicMailCheck()
            } catch (error: Exception) {
                Log.e(
                    "CentralEmails",
                    "Não foi possível agendar verificação periódica",
                    error
                )
            }
        }
    }

    private fun isMainApplicationProcess(): Boolean {
        val pid = android.os.Process.myPid()

        val manager =
            getSystemService(
                Context.ACTIVITY_SERVICE
            ) as ActivityManager

        val processName =
            manager.runningAppProcesses
                ?.firstOrNull { it.pid == pid }
                ?.processName

        return processName == null ||
            processName == packageName
    }

    private fun getRuntime(): GeckoRuntime {
        runtime?.let { return it }

        val created =
            GeckoRuntime.create(
                this,
                GeckoRuntimeSettings.Builder()
                    .javaScriptEnabled(true)
                    .build()
            )

        created.setWebNotificationDelegate(
            object : WebNotificationDelegate {
                override fun onShowNotification(
                    notification: WebNotification
                ) {
                    handleWebNotification(notification)
                }

                override fun onCloseNotification(
                    notification: WebNotification
                ) {
                    notification.dismiss()
                }
            }
        )

        created.webExtensionController
            .ensureBuiltIn(
                "resource://android/assets/sapo-monitor/",
                "sapo-monitor@central-emails.local"
            )
            .accept(
                { extension ->
                    if (extension != null) {
                        sapoExtension = extension
                        DEFAULT_ACCOUNTS.filter { it.id != "rita_gmail" }.forEach {
                            health(it.id).extension = extension.metaData?.version ?: "instalada"
                        }

                        val waiting =
                            pendingMonitorSessions.toList()

                        pendingMonitorSessions.clear()

                        waiting.forEach { (accountId, session) ->
                            attachMonitor(
                                accountId,
                                session,
                                extension
                            )
                        }
                        releaseMonitorLoads()
                    }
                },
                { error ->
                    sapoInstallationFailed = true
                    releaseMonitorLoads()
                    DEFAULT_ACCOUNTS.filter { it.id != "rita_gmail" }.forEach { health(it.id).extension = "falha de instalação" }
                    Log.e(
                        "CentralEmails",
                        "Erro ao instalar monitor SAPO",
                        error
                    )
                }
            )

        runtime = created
        return created
    }

    fun getOrCreateSession(account: Account): GeckoSession =
        sapoSessions.getOrCreate(account.id, false) { createSapoSession(account, false) }

    private fun getOrCreateMonitoringSession(account: Account): GeckoSession =
        sapoSessions.getOrCreate(account.id, true) { createSapoSession(account, true) }

    private fun loadMonitoredPage(account: Account, session: GeckoSession) {
        // Install the extension and bind the session delegate BEFORE the first
        // navigation. Registering afterwards cannot instrument a loaded document.
        if (sapoExtension != null || sapoInstallationFailed) session.loadUri(account.url)
        else pendingMonitorLoads[session] = account.url
    }

    private fun releaseMonitorLoads() {
        val waiting = pendingMonitorLoads.entries.map { it.key to it.value }
        pendingMonitorLoads.clear()
        waiting.forEach { (session, uri) ->
            if (DEFAULT_ACCOUNTS.any { sapoSessions.owns(it.id, session) }) session.loadUri(uri)
        }
    }

    fun loadSapoAccountOnce(account: Account, session: GeckoSession) {
        if (sapoSessions.needsInitialLoad(session)) loadMonitoredPage(account, session)
    }

    fun reloadSapoAccount(account: Account) {
        if (isAttachmentProtected(account.id)) return
        val session = getOrCreateSession(account)
        sapoSessions.needsInitialLoad(session)
        // Explicit user action only; no timer can navigate a browsing tab.
        loadMonitoredPage(account, session)
    }

    private fun createSapoSession(account: Account, background: Boolean): GeckoSession {
        val session =
            GeckoSession(
                GeckoSessionSettings.Builder()
                    .contextId(
                        "central-emails-${account.id}"
                    )
                    .userAgentMode(
                        GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                    )
                    .build()
            )

        session.setContentDelegate(
            object : GeckoSession.ContentDelegate {
                override fun onCrash(session: GeckoSession) {
                    forgetSession(account.id, session, background)
                }

                override fun onKill(session: GeckoSession) {
                    forgetSession(account.id, session, background)
                }

                /*
                 * GeckoView envia para aqui respostas que não consegue
                 * apresentar diretamente (por exemplo, anexos/downloads).
                 * Guardamos o ficheiro na pasta Downloads do Android.
                 */
                override fun onExternalResponse(
                    session: GeckoSession,
                    response: WebResponse
                ) {
                    if (!background) saveSapoDownload(response)
                }
            }
        )

        /*
         * Hiperligações SAPO.
         *
         * O SAPO usa frequentemente target="_blank"/window.open() nos links
         * que vêm dentro dos emails. Sem NavigationDelegate, esse pedido pode
         * falhar porque a app não fornece uma segunda janela GeckoView.
         *
         * - navegação normal continua dentro da própria sessão SAPO;
         * - links para uma "nova janela" abrem no navegador/app adequado;
         * - mailto: e tel: também são entregues ao Android.
         */
        session.setNavigationDelegate(
            object : GeckoSession.NavigationDelegate {

                override fun onLoadRequest(
                    session: GeckoSession,
                    request:
                        GeckoSession.NavigationDelegate.LoadRequest
                ): GeckoResult<AllowOrDeny>? {

                    if (background && request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    val uri =
                        request.uri

                    val parsed =
                        try {
                            Uri.parse(uri)
                        } catch (_: Exception) {
                            null
                        }

                    parsed?.host?.let { health(account.id).host = it }
                    val scheme =
                        parsed
                            ?.scheme
                            ?.lowercase()

                    val host =
                        parsed
                            ?.host
                            ?.lowercase()

                    if (
                        request.hasUserGesture &&
                        (
                            scheme == "mailto" ||
                            scheme == "tel"
                            )
                    ) {
                        openExternalUri(uri)

                        return GeckoResult.fromValue(
                            AllowOrDeny.DENY
                        )
                    }

                    // Let Gecko request a separate preview session for internal
                    // new windows. Never navigate the email's existing page here.
                    return null
                }

                override fun onNewSession(
                    session: GeckoSession,
                    uri: String
                ): GeckoResult<GeckoSession>? {
                    if (background || selectedAccountId != account.id) return null

                    if (isInternalSapoWindow(uri) && sapoSessions.owns(account.id, session)) {
                        return GeckoResult.fromValue(createSapoPreview(account.id))
                    }

                    openExternalUri(uri)
                    return null
                }
            }
        )

        session.setPermissionDelegate(
            object : GeckoSession.PermissionDelegate {
                override fun onContentPermissionRequest(
                    session: GeckoSession,
                    perm: GeckoSession.PermissionDelegate.ContentPermission
                ): GeckoResult<Int> {

                    val allow =
                        perm.permission ==
                            GeckoSession.PermissionDelegate
                                .PERMISSION_DESKTOP_NOTIFICATION

                    return GeckoResult.fromValue(
                        if (allow) {
                            GeckoSession.PermissionDelegate
                                .ContentPermission.VALUE_ALLOW
                        } else {
                            GeckoSession.PermissionDelegate
                                .ContentPermission.VALUE_DENY
                        }
                    )
                }
            }
        )

        session.open(getRuntime())
        (if (background) monitoringSessions else sessions)[account.id] = session

        sapoExtension?.let {
            attachMonitor(
                account.id,
                session,
                it
            )
        } ?: pendingMonitorSessions.add(
            account.id to session
        )

        return session
    }

    private fun attachMonitor(
        accountId: String,
        session: GeckoSession,
        extension: WebExtension
    ) {
        try {
            session.webExtensionController
                .setMessageDelegate(
                    extension,
                    object : WebExtension.MessageDelegate {
                        override fun onConnect(port: WebExtension.Port) {
                            val receiver = this
                            if (port.sender.session !== session || !port.sender.isTopLevel ||
                                !sapoSessions.owns(accountId, session)) { port.disconnect(); return }
                            sapoPorts.put(session, port)?.let { previous ->
                                if (previous !== port) previous.disconnect()
                            }
                            health(accountId).connectedAt = SystemClock.elapsedRealtime()
                            port.setDelegate(object : WebExtension.PortDelegate {
                                override fun onPortMessage(message: Any, source: WebExtension.Port) {
                                    val envelope = message as? JSONObject ?: return
                                    val requestId = envelope.optString("requestId")
                                    val payload = envelope.optJSONObject("payload") ?: return
                                    if (requestId.isBlank()) return
                                    fun reply(value: Any?, error: Boolean = false) {
                                        try { source.postMessage(JSONObject().put("replyTo", requestId)
                                            .put("payload", value ?: JSONObject.NULL).put("error", error)) }
                                        catch (_: Exception) { }
                                    }
                                    try {
                                        val result = receiver.onMessage("sapoMonitor", payload, source.sender)
                                        if (result == null) reply(null)
                                        else result.accept({ value -> reply(value) }, { _ -> reply(null, true) })
                                    } catch (_: Exception) { reply(null, true) }
                                }
                                override fun onDisconnect(source: WebExtension.Port) {
                                    if (sapoPorts[session] === source) sapoPorts.remove(session)
                                }
                            })
                        }

                        override fun onMessage(
                            nativeApp: String,
                            message: Any,
                            sender: WebExtension.MessageSender
                        ): GeckoResult<Any>? {

                            // Bind every counter/journal update to the actual top-level
                            // sender session. Never infer ownership from the selected tab.
                            if (sender.session !== session || !sender.isTopLevel ||
                                !sapoSessions.owns(accountId, sender.session)) return null
                            health(accountId).message(message as? JSONObject, SystemClock.elapsedRealtime())

                            if (nativeApp == "sapoMonitor" && message is JSONObject &&
                                message.optString("type") == "sapo_context") {
                                return GeckoResult.fromValue<Any>(JSONObject().put("background",
                                    monitoringSessions[accountId] === session).put("checkToken",
                                    sapoChecks.currentToken(accountId) ?: ""))
                            }

                            if (nativeApp == "sapoMonitor" && message is JSONObject &&
                                message.optString("type") == "sapo_cycle") {
                                val checked = message.optJSONArray("checkedFolders")
                                val folders = checked?.let { values ->
                                    (0 until values.length()).map { values.optString(it) }.toSet()
                                } ?: emptySet()
                                if (monitoringSessions[accountId] === session &&
                                    folders.containsAll(setOf("INBOX", "SPAM"))) {
                                    sapoChecks.complete(accountId, message.optString("checkToken"))
                                }
                                return null
                            }

                            if (nativeApp == "sapoMonitor" && message is JSONObject &&
                                message.optString("type") == "sapo_count") {
                                // The bridge emits only confirmed folder totals. A partial
                                // notification snapshot must never overwrite this count.
                                val value = message.opt("unread") as? Number
                                val count = value?.toDouble()
                                val observedAt = message.optLong("observedAt", -1L)
                                val fromSidebar = message.optString("source") == "sidebar"
                                if (observedAt >= 0L && message.optString("folder") == "INBOX" && count != null &&
                                    count.isFinite() && count >= 0 && count <= Int.MAX_VALUE &&
                                    count == count.toInt().toDouble()) {
                                    handler.post {
                                        val browsing = sessions[accountId] === session
                                        val owned = browsing || monitoringSessions[accountId] === session
                                        if (owned && (!fromSidebar || browsing) &&
                                            sapoBadgePolicy.accept(accountId, observedAt, fromSidebar,
                                                SystemClock.elapsedRealtime())) {
                                            val confirmed = count.toInt()
                                            health(accountId).count = confirmed
                                            health(accountId).countAt = SystemClock.elapsedRealtime()
                                            val changed = unreadCounts[accountId] != confirmed
                                            unreadCounts[accountId] = confirmed
                                            saveUnread(accountId, confirmed)
                                            if (changed) notifyUnreadListeners(accountId, confirmed)
                                        }
                                    }
                                }
                                return null
                            }

                            if (nativeApp == "sapoMonitor" && message is JSONObject &&
                                message.optString("type") == "sapo_known") {
                                val ids = message.optJSONArray("knownIds")
                                if (ids != null) handler.post {
                                    val prefs = getSharedPreferences("central-emails", MODE_PRIVATE)
                                    val key = "sapo_seen_v0911_$accountId"
                                    val seen = prefs.getStringSet(key, emptySet())!!.toMutableSet()
                                    for (i in 0 until ids.length()) {
                                        val id = ids.optString(i)
                                        if (id.startsWith("mid:")) seen.add(id)
                                    }
                                    prefs.edit().putStringSet(key, seen.toSet()).commit()
                                }
                                return null
                            }

                            if (
                                nativeApp == "sapoMonitor" &&
                                message is JSONObject &&
                                message.optString("type") == "sapo_state" &&
                                message.optString("folder") in setOf("INBOX", "SPAM") &&
                                message.has("unread") &&
                                !message.isNull("unread")
                            ) {
                                val unread =
                                    message.optInt(
                                        "unread",
                                        -1
                                    )

                                if (unread >= 0) {
                                    val unreadIds =
                                        linkedSetOf<String>()

                                    val ids =
                                        message.optJSONArray(
                                            "unreadIds"
                                        )

                                    if (ids != null) {
                                        for (
                                            i in 0 until
                                                ids.length()
                                        ) {
                                            val id =
                                                ids.optString(
                                                    i,
                                                    ""
                                                )

                                            if (
                                                id.isNotBlank()
                                            ) {
                                                unreadIds.add(id)
                                            }
                                        }
                                    }

                                    handler.post {
                                        if (monitoringSessions[accountId] === session) {
                                            sapoLastStateAt[accountId] = SystemClock.elapsedRealtime()
                                        }

                                        updateSapoUnread(
                                            accountId,
                                            unread,
                                            unreadIds,
                                            message.optString("folder"),
                                            message.optBoolean("suppress"),
                                            message.optJSONArray("knownIds")?.let { known ->
                                                (0 until known.length()).map { known.optString(it) }.toSet()
                                            } ?: emptySet(),
                                            message.optBoolean("complete", true)
                                        )
                                    }
                                }
                            }

                            return null
                        }
                    },
                    "sapoMonitor"
                )
        } catch (error: Exception) {
            health(accountId).extension = "falha ao ligar o monitor"
            Log.e(
                "CentralEmails",
                "Erro no monitor $accountId",
                error
            )
        }
    }

    private fun updateSapoUnread(
        accountId: String,
        newCount: Int,
        unreadIds: Set<String> = emptySet(),
        folder: String = "INBOX",
        suppress: Boolean = false,
        knownIds: Set<String> = emptySet(),
        complete: Boolean = true
    ) {
        if (folder !in setOf("INBOX", "SPAM")) return
        val prefs = getSharedPreferences("central-emails", MODE_PRIVATE)
        val baselineKey = "sapo_baseline_v0911_${accountId}_$folder"
        val seenKey = "sapo_seen_v0911_$accountId"
        val seen = prefs.getStringSet(seenKey, emptySet())!!.toMutableSet()
        // Badge totals are updated only by sapo_count (confirmed server totals).
        // Identity/source failures cannot freeze the badge or resurrect old totals.
        val initialized = prefs.getBoolean(baselineKey, false)
        val decision = SapoNotificationPolicy.accept(unreadIds, seen, knownIds, initialized, suppress)
        val fresh = decision.arrivals
        // Persist before dispatch: refresh/restart cannot repeat the alert.
        val saved = prefs.edit().putStringSet(seenKey, decision.seen)
            .putBoolean(baselineKey, initialized || complete).commit()
        if (!saved || !initialized || suppress || fresh.isEmpty()) return
        val folderLabel = if (folder == "SPAM") "Spam" else "Caixa de Entrada"
        showAccountNotification(accountId,
            if (fresh.size == 1) "1 novo email" else "${fresh.size} novos emails",
            "Tens $newCount emails por ler em $folderLabel.",
            "sapo_ids_" + fresh.sorted().joinToString("_").hashCode())
    }

    private fun Set<String>.takeLastSafe(
        max: Int
    ): List<String> =
        if (
            size <= max
        ) {
            toList()
        } else {
            toList()
                .takeLast(max)
        }

    private fun handleWebNotification(notification: WebNotification) {
        // Web reminders do not prove a new delivery. Only the ID monitor
        // may issue SAPO notifications.
    }

    private fun setHint(
        accountId: String,
        duration: Long = 30_000L
    ) {
        notificationHintAccountId =
            accountId

        notificationHintUntil =
            SystemClock.elapsedRealtime() +
                duration
    }

    private fun hintedAccount(): String {
        val hinted =
            notificationHintAccountId

        return if (
            hinted != null &&
            SystemClock.elapsedRealtime() <=
            notificationHintUntil
        ) {
            hinted
        } else {
            selectedAccountId
        }
    }

    private fun forgetSession(accountId: String, session: GeckoSession, background: Boolean) {
        handler.post {
            pendingMonitorLoads.remove(session)
            sapoPorts.remove(session)?.disconnect()
            sapoSessions.forget(accountId, background, session)
            pendingMonitorSessions.removeAll { it.first == accountId && it.second === session }
        }
    }

    fun selectAccount(accountId: String) {
        selectedAccountId = accountId
        setHint(accountId)
    }

    @Suppress("DEPRECATION")
    fun getSapoStatus(accountId: String): String {
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        val ports = sapoPorts.keys.count { sapoSessions.owns(accountId, it) }
        return "Central de Emails $version\n${accountLabel(accountId)}\n" +
            "Contador guardado: ${getUnread(accountId)}\n" +
            health(accountId).describe(SystemClock.elapsedRealtime(), ports)
    }

    fun getUnread(accountId: String): Int =
        unreadCounts[accountId] ?: 0

    fun setGmailUnread(count: Int) {
        val safe =
            count.coerceAtLeast(0)

        unreadCounts["rita_gmail"] =
            safe

        saveUnread(
            "rita_gmail",
            safe
        )

        notifyUnreadListeners(
            "rita_gmail",
            safe
        )
    }

    fun addUnreadListener(
        listener: UnreadListener
    ) {
        unreadListeners.add(listener)
    }

    fun removeUnreadListener(
        listener: UnreadListener
    ) {
        unreadListeners.remove(listener)
    }

    private fun notifyUnreadListeners(
        accountId: String,
        count: Int
    ) {
        unreadListeners
            .toList()
            .forEach {
                it.onUnreadChanged(
                    accountId,
                    count
                )
            }
    }

    private fun saveUnread(
        accountId: String,
        count: Int
    ) {
        getSharedPreferences(
            "central-emails",
            MODE_PRIVATE
        )
            .edit()
            .putInt(
                "unread_$accountId",
                count
            )
            .apply()
    }

    private fun loadUnread(
        accountId: String
    ): Int =
        getSharedPreferences(
            "central-emails",
            MODE_PRIVATE
        )
            .getInt(
                "unread_$accountId",
                0
            )

    private fun hasValidatedNetwork(): Boolean {
        return try {
            val manager =
                getSystemService(
                    ConnectivityManager::class.java
                )

            val network =
                manager.activeNetwork
                    ?: return false

            val capabilities =
                manager.getNetworkCapabilities(
                    network
                )
                    ?: return false

            capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
            ) &&
                capabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                )

        } catch (_: Exception) {
            false
        }
    }

    private fun deactivateMonitoringSession(accountId: String, session: GeckoSession) {
        // Rechecking ownership is mandatory for delayed worker callbacks.
        if (monitoringSessions[accountId] !== session) return
        pendingMonitorLoads.remove(session)
        try { session.setActive(false) } catch (_: Exception) { }
    }

    fun refreshAllSapoForWorker(onFinished: () -> Unit) {
        handler.post {
            val accounts = DEFAULT_ACCOUNTS.filter { it.id != "rita_gmail" }
            if (!hasValidatedNetwork()) {
                onFinished()
                return@post
            }
            fun next(index: Int) {
                if (index >= accounts.size) {
                    onFinished()
                    return
                }
                val account = accounts[index]
                val session = try { getOrCreateMonitoringSession(account) }
                    catch (_: Exception) { next(index + 1); return }
                val token = sapoChecks.begin(account.id)
                val started = SystemClock.elapsedRealtime()
                try {
                    session.setActive(true)
                    // Separate page: never reload the account the user is reading.
                    loadMonitoredPage(account, session)
                } catch (_: Exception) {
                    deactivateMonitoringSession(account.id, session)
                    next(index + 1)
                    return
                }
                fun awaitCycle() {
                    if (monitoringSessions[account.id] !== session) {
                        next(index + 1)
                        return
                    }
                    if (sapoChecks.shouldFinish(account.id, token, started,
                            SystemClock.elapsedRealtime()) || !hasValidatedNetwork()) {
                        deactivateMonitoringSession(account.id, session)
                        next(index + 1)
                    } else handler.postDelayed({ awaitCycle() }, 500L)
                }
                handler.postDelayed({ awaitCycle() }, 500L)
            }
            next(0)
        }
    }

    /*
     * Gmail em background:
     * tenta renovar/obter silenciosamente um access token já autorizado.
     * Se a Google exigir interação do utilizador (resolution), o worker
     * não abre qualquer janela e termina sem notificar.
     */
    /*
     * Guarda temporariamente o token que acabou de ser obtido enquanto a
     * utilizadora está dentro da app. O worker tenta primeiro este token.
     *
     * O token Google é de curta duração; se deixar de ser válido, o worker
     * tenta novamente a autorização silenciosa já concedida à aplicação.
     */
    fun rememberGmailAccessToken(token: String) {
        getSharedPreferences(
            "central-emails",
            MODE_PRIVATE
        )
            .edit()
            .putString(
                "gmail_access_token_v2",
                token
            )
            .apply()
    }

    fun clearGmailAccessToken(
        token: String,
        onFinished: () -> Unit = {}
    ) {
        clearCachedGmailAccessToken()

        val request =
            ClearTokenRequest.builder()
                .setToken(token)
                .build()

        Identity.getAuthorizationClient(this)
            .clearToken(request)
            .addOnCompleteListener {
                onFinished()
            }
    }

    private fun cachedGmailAccessToken(): String? =
        getSharedPreferences(
            "central-emails",
            MODE_PRIVATE
        )
            .getString(
                "gmail_access_token_v2",
                null
            )
            ?.takeIf { it.isNotBlank() }

    private fun clearCachedGmailAccessToken() {
        getSharedPreferences(
            "central-emails",
            MODE_PRIVATE
        )
            .edit()
            .remove("gmail_access_token_v2")
            .apply()
    }

    fun refreshGmailForWorker(
        onFinished: () -> Unit
    ) {
        val cached =
            cachedGmailAccessToken()

        if (cached != null) {
            refreshGmailWithToken(
                cached,
                retryAuthorizationOnFailure = true,
                onFinished = onFinished
            )
            return
        }

        authorizeGmailSilently(onFinished)
    }

    private fun authorizeGmailSilently(
        onFinished: () -> Unit
    ) {
        val request =
            AuthorizationRequest.builder()
                .setRequestedScopes(
                    listOf(
                        Scope(GMAIL_MODIFY)
                    )
                )
                .build()

        Identity.getAuthorizationClient(this)
            .authorize(request)
            .addOnSuccessListener { result ->

                /*
                 * Um Worker não pode abrir a janela de consentimento.
                 * Se a Google exigir interação, a autorização será renovada
                 * na próxima vez que a utilizadora abrir o separador Gmail.
                 */
                if (result.hasResolution()) {
                    Log.w(
                        "CentralEmails",
                        "Gmail background: Google exige interação."
                    )
                    onFinished()
                    return@addOnSuccessListener
                }

                val token =
                    result.accessToken

                if (token.isNullOrBlank()) {
                    onFinished()
                    return@addOnSuccessListener
                }

                rememberGmailAccessToken(token)

                refreshGmailWithToken(
                    token,
                    retryAuthorizationOnFailure = false,
                    onFinished = onFinished
                )
            }
            .addOnFailureListener { error ->
                Log.e(
                    "CentralEmails",
                    "Autorização Gmail em background",
                    error
                )
                onFinished()
            }
    }

    private fun refreshGmailWithToken(
        token: String,
        retryAuthorizationOnFailure: Boolean,
        onFinished: () -> Unit
    ) {
        Thread {
            try {
                /*
                 * 1) Contador real de não lidos da INBOX.
                 */
                val labelJson =
                    gmailApiGet(
                        token,
                        "https://gmail.googleapis.com/gmail/v1/users/me/labels/INBOX"
                    )

                val currentUnread =
                    JSONObject(labelJson)
                        .optInt(
                            "messagesUnread",
                            0
                        )

                /*
                 * 2) IDs dos emails que estão simultaneamente:
                 *    - na Caixa de Entrada;
                 *    - por ler.
                 *
                 * Isto evita depender apenas do contador. Se entrar um email
                 * novo e outro for marcado como lido, o total pode ficar igual;
                 * comparando IDs continuamos a detetar o email novo.
                 */
                val unreadJson =
                    gmailApiGet(
                        token,
                        "https://gmail.googleapis.com/gmail/v1/users/me/messages" +
                            "?labelIds=INBOX&q=is%3Aunread&maxResults=100"
                    )

                val root =
                    JSONObject(unreadJson)

                val array =
                    root.optJSONArray("messages")

                val currentIds =
                    linkedSetOf<String>()

                if (array != null) {
                    for (i in 0 until array.length()) {
                        val id =
                            array
                                .optJSONObject(i)
                                ?.optString("id", "")
                                .orEmpty()

                        if (id.isNotBlank()) {
                            currentIds.add(id)
                        }
                    }
                }

                handler.post {
                    updateGmailBackgroundState(
                        currentUnread,
                        currentIds
                    )
                    onFinished()
                }

            } catch (error: Exception) {
                Log.e(
                    "CentralEmails",
                    "Worker Gmail",
                    error
                )

                if (
                    error is GmailApiException &&
                    error.httpCode == 401
                ) {
                    /*
                     * O token expirou/ficou inválido.
                     * Limpamos também a cache do Google Identity Services;
                     * caso contrário authorize() pode voltar a entregar
                     * o mesmo token inválido.
                     */
                    clearGmailAccessToken(token) {
                        handler.post {
                            if (retryAuthorizationOnFailure) {
                                authorizeGmailSilently(onFinished)
                            } else {
                                onFinished()
                            }
                        }
                    }
                } else {
                    handler.post {
                        onFinished()
                    }
                }
            }
        }.start()
    }

    private fun updateGmailBackgroundState(
        currentUnread: Int,
        currentIds: Set<String>
    ) {
        val prefs =
            getSharedPreferences(
                "central-emails",
                MODE_PRIVATE
            )

        val baselineKey =
            "gmail_worker_ids_baseline_v3"

        val notifiedKey =
            "gmail_notified_message_ids_v1"

        val hadBaseline =
            prefs.getBoolean(
                baselineKey,
                false
            )

        val notifiedIds =
            prefs.getStringSet(
                notifiedKey,
                emptySet()
            )
                ?.toMutableSet()
                ?: mutableSetOf()

        if (!hadBaseline) {
            /*
             * Emails que já estavam por ler quando o worker estabelece a
             * referência são conhecidos e não devem gerar notificações antigas.
             */
            notifiedIds.addAll(
                currentIds
            )

            prefs.edit()
                .putBoolean(
                    baselineKey,
                    true
                )
                .putStringSet(
                    notifiedKey,
                    notifiedIds
                        .takeLastSafe(1000)
                        .toSet()
                )
                .apply()

            setGmailUnread(
                currentUnread
            )

            return
        }

        val newIds =
            currentIds -
                notifiedIds

        if (
            newIds.isNotEmpty()
        ) {
            notifiedIds.addAll(
                newIds
            )

            prefs.edit()
                .putStringSet(
                    notifiedKey,
                    notifiedIds
                        .takeLastSafe(1000)
                        .toSet()
                )
                .apply()
        }

        setGmailUnread(
            currentUnread
        )

        if (
            newIds.isNotEmpty()
        ) {
            val difference =
                newIds.size

            showAccountNotification(
                "rita_gmail",
                if (
                    difference == 1
                ) {
                    "1 novo email"
                } else {
                    "$difference novos emails"
                },
                if (
                    currentUnread == 1
                ) {
                    "Tens 1 email por ler na Caixa de Entrada."
                } else {
                    "Tens $currentUnread emails por ler na Caixa de Entrada."
                },
                "gmail_ids_" +
                    newIds
                        .sorted()
                        .joinToString("_")
                        .hashCode()
            )
        }
    }

    private fun gmailApiGet(
        token: String,
        url: String
    ): String {
        val connection =
            URL(url).openConnection()
                as HttpURLConnection

        connection.requestMethod =
            "GET"

        connection.setRequestProperty(
            "Authorization",
            "Bearer $token"
        )

        connection.setRequestProperty(
            "Accept",
            "application/json"
        )

        val code =
            connection.responseCode

        val stream =
            if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

        val result =
            stream
                ?.bufferedReader()
                ?.use {
                    it.readText()
                }
                ?: ""

        connection.disconnect()

        if (
            code !in 200..299
        ) {
            throw GmailApiException(
                code,
                "Gmail HTTP $code: $result"
            )
        }

        return result
    }

    private fun schedulePeriodicMailCheck() {
        val constraints =
            Constraints.Builder()
                .setRequiredNetworkType(
                    NetworkType.CONNECTED
                )
                .build()

        val request =
            PeriodicWorkRequestBuilder<
                MailRefreshWorker
                >(
                15,
                TimeUnit.MINUTES
            )
                .setConstraints(
                    constraints
                )
                .build()

        WorkManager
            .getInstance(this)
            .enqueueUniquePeriodicWork(
                "central-emails-15min",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
    }

    private fun saveSapoDownload(
        response: WebResponse
    ) {
        val body =
            response.body

        if (
            body == null
        ) {
            return
        }

        val contentType =
            response.headers[
                "content-type"
            ]
                ?.substringBefore(";")
                ?.trim()
                ?.ifBlank {
                    null
                }
                ?: "application/octet-stream"

        val filename =
            filenameFromResponse(
                response
            )

        Thread {
            try {
                body.use {
                    saveStreamToDownloads(
                        filename,
                        contentType,
                        it
                    )
                }

                handler.post {
                    Toast.makeText(
                        this,
                        "Anexo guardado em Downloads: $filename",
                        Toast.LENGTH_LONG
                    ).show()
                }

            } catch (error: Exception) {
                try {
                    body.close()
                } catch (_: Exception) {
                }

                Log.e(
                    "CentralEmails",
                    "Erro ao descarregar anexo SAPO",
                    error
                )

                handler.post {
                    Toast.makeText(
                        this,
                        "Não foi possível descarregar o anexo.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun filenameFromResponse(
        response: WebResponse
    ): String {
        val disposition =
            response.headers[
                "content-disposition"
            ]
                .orEmpty()

        val utf8 =
            Regex(
                """filename\*=UTF-8''([^;]+)""",
                RegexOption.IGNORE_CASE
            )
                .find(
                    disposition
                )
                ?.groupValues
                ?.getOrNull(1)

        if (
            !utf8.isNullOrBlank()
        ) {
            return try {
                URLDecoder.decode(
                    utf8,
                    "UTF-8"
                )
            } catch (_: Exception) {
                utf8
            }
        }

        val normal =
            Regex(
                """filename="?([^";]+)"?""",
                RegexOption.IGNORE_CASE
            )
                .find(
                    disposition
                )
                ?.groupValues
                ?.getOrNull(1)

        if (
            !normal.isNullOrBlank()
        ) {
            return normal
        }

        val fromUri =
            try {
                Uri.parse(
                    response.uri
                )
                    .lastPathSegment
            } catch (_: Exception) {
                null
            }

        return fromUri
            ?.takeIf {
                it.isNotBlank() &&
                    it.length < 120
            }
            ?: "anexo"
    }

    private fun saveStreamToDownloads(
        filename: String,
        mime: String,
        input: java.io.InputStream
    ) {
        if (
            Build.VERSION.SDK_INT >=
            29
        ) {
            val values =
                ContentValues()
                    .apply {
                        put(
                            MediaStore.Downloads.DISPLAY_NAME,
                            filename
                        )

                        put(
                            MediaStore.Downloads.MIME_TYPE,
                            mime
                        )

                        put(
                            MediaStore.Downloads.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS +
                                "/Central de Emails"
                        )

                        put(
                            MediaStore.Downloads.IS_PENDING,
                            1
                        )
                    }

            val resolver =
                contentResolver

            val uri =
                resolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
                )
                    ?: throw IllegalStateException(
                        "Não foi possível criar o ficheiro."
                    )

            try {
                resolver
                    .openOutputStream(
                        uri
                    )
                    ?.use {
                        output ->
                        input.copyTo(
                            output
                        )
                    }
                    ?: throw IllegalStateException(
                        "Não foi possível abrir o ficheiro."
                    )

                values.clear()

                values.put(
                    MediaStore.Downloads.IS_PENDING,
                    0
                )

                resolver.update(
                    uri,
                    values,
                    null,
                    null
                )

            } catch (error: Exception) {
                resolver.delete(
                    uri,
                    null,
                    null
                )

                throw error
            }

        } else {
            val directory =
                getExternalFilesDir(
                    Environment.DIRECTORY_DOWNLOADS
                )
                    ?: filesDir

            if (
                !directory.exists()
            ) {
                directory.mkdirs()
            }

            java.io.File(
                directory,
                filename
            )
                .outputStream()
                .use {
                    output ->
                    input.copyTo(
                        output
                    )
                }
        }
    }

    private fun openExternalUri(
        rawUri: String
    ) {
        try {
            val uri =
                Uri.parse(rawUri)

            val scheme =
                uri.scheme
                    ?.lowercase()

            if (
                scheme != "http" &&
                scheme != "https" &&
                scheme != "mailto" &&
                scheme != "tel"
            ) {
                return
            }

            val intent =
                Intent(
                    Intent.ACTION_VIEW,
                    uri
                ).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK
                    )
                }

            startActivity(intent)

        } catch (error: Exception) {
            Log.e(
                "CentralEmails",
                "Não foi possível abrir hiperligação SAPO: $rawUri",
                error
            )
        }
    }

    private fun accountLabel(
        accountId: String
    ): String =
        DEFAULT_ACCOUNTS
            .firstOrNull {
                it.id ==
                    accountId
            }
            ?.label
            ?: "Central de Emails"

    private fun showAccountNotification(
        accountId: String,
        titleText: String,
        body: String,
        sourceTag: String = ""
    ) {
        val manager =
            getSystemService(
                NotificationManager::class.java
            )

        // A disabled OS permission/channel cannot be bypassed by the app.
        if (!manager.areNotificationsEnabled() ||
            (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) ||
            manager.getNotificationChannel("mail")?.importance == NotificationManager.IMPORTANCE_NONE) return

        val label =
            accountLabel(accountId)

        val intent =
            Intent(
                this,
                MainActivity::class.java
            ).apply {
                flags =
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP

                putExtra(
                    "open_account",
                    accountId
                )
            }

        val pendingIntent =
            PendingIntent.getActivity(
                this,
                (
                    "open_$accountId$sourceTag"
                    ).hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )

        val builder =
            if (
                Build.VERSION.SDK_INT >=
                26
            ) {
                Notification.Builder(
                    this,
                    "mail"
                )
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }

        val notification =
            builder
                .setSmallIcon(
                    R.drawable.ic_mail
                )
                .setContentTitle(
                    "$label — $titleText"
                )
                .setContentText(body)
                .setSubText(label)
                .setStyle(
                    Notification
                        .BigTextStyle()
                        .bigText(body)
                )
                .setContentIntent(
                    pendingIntent
                )
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_EMAIL)
                .build()

        manager.notify(
            (
                "$accountId:$sourceTag:$titleText:$body:" +
                    System.currentTimeMillis()
                ).hashCode(),
            notification
        )
        health(accountId).notificationAt = SystemClock.elapsedRealtime()
    }

    private fun createNotificationChannel() {
        if (
            Build.VERSION.SDK_INT >=
            26
        ) {
            val manager =
                getSystemService(
                    NotificationManager::class.java
                )

            manager.createNotificationChannel(
                NotificationChannel(
                    "mail",
                    "Central de Emails",
                    NotificationManager
                        .IMPORTANCE_HIGH
                ).apply {
                    description =
                        "Novos emails"
                }
            )
        }
    }
}
