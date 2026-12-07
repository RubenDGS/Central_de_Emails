package pt.caixa6

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import java.io.File
import java.util.UUID

/** Bridges SAPO's HTML file inputs to Android's Storage Access Framework. */
internal class SapoFilePicker(private val activity: ComponentActivity) {
    private val app get() = activity.application as Caixa6App
    private data class Request(
        val session: GeckoSession,
        val prompt: GeckoSession.PromptDelegate.FilePrompt,
        val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    )
    private var pending: Request? = null
    private val sessions = linkedSetOf<GeckoSession>()
    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { selection ->
        val request = pending ?: return@registerForActivityResult
        val data = selection.data
        if (selection.resultCode != Activity.RESULT_OK || data == null) {
            dismiss(request)
            return@registerForActivityResult
        }
        val uris = linkedSetOf<Uri>()
        data.data?.let { uris.add(it) }
        data.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri)
        }
        val selected = if (request.prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE)
            uris.toList() else uris.take(1)
        if (selected.isEmpty()) dismiss(request) else copyAndConfirm(request, selected)
    }

    private val delegate = object : GeckoSession.PromptDelegate {
        override fun onFilePrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.FilePrompt
        ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            if (activity.isFinishing || activity.isDestroyed || pending != null) {
                result.complete(prompt.dismiss())
                return result
            }
            val request = Request(session, prompt, result)
            pending = request
            app.protectSapoAttachmentSession(session)
            prompt.setDelegate(object : GeckoSession.PromptDelegate.PromptInstanceDelegate {
                override fun onPromptDismiss(prompt: GeckoSession.PromptDelegate.BasePrompt) {
                    if (pending === request) dismiss(request)
                }
            })
            val accepted = prompt.mimeTypes.orEmpty().mapNotNull { value ->
                if (value.startsWith(".")) MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(value.drop(1).lowercase())
                else value.takeIf { it.matches(Regex("[\\w!#$&^.+-]+/(?:[\\w!#$&^.+-]+|\\*)")) }
            }.distinct()
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = if (accepted.size == 1) accepted[0] else "*/*"
                if (accepted.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, accepted.toTypedArray())
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE,
                    prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                launcher.launch(intent)
            } catch (_: Exception) {
                dismiss(request)
                toast("Não foi possível abrir o seletor de ficheiros do Android.")
            }
            return result
        }
    }

    fun attach(session: GeckoSession) {
        sessions.add(session)
        session.promptDelegate = delegate
        // Only old temporary copies; never files chosen in the document provider.
        val directory = File(activity.cacheDir, "sapo-attachments")
        val cutoff = System.currentTimeMillis() - 48L * 60 * 60 * 1000
        directory.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
    }

    private fun release(request: Request) {
        if (pending !== request) return
        pending = null
        request.prompt.setDelegate(null)
        app.protectSapoAttachmentSession(null)
    }

    private fun dismiss(request: Request) {
        if (pending !== request) return
        release(request)
        request.result.complete(request.prompt.dismiss())
    }

    private fun copyAndConfirm(request: Request, selected: List<Uri>) {
        toast("A preparar anexos…")
        val batch = File(activity.cacheDir, "sapo-attachments/${UUID.randomUUID()}")
        Thread {
            try {
                val files = selected.mapIndexed { index, uri ->
                    var name: String? = null
                    runCatching {
                        activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                            null, null, null)?.use { cursor ->
                            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (column >= 0 && cursor.moveToFirst()) name = cursor.getString(column)
                        }
                    }
                    val directory = File(batch, index.toString())
                    check(directory.mkdirs()) { "Não foi possível preparar a pasta do anexo." }
                    val file = File(directory, AttachmentNames.safeName(name, "anexo-${index + 1}"))
                    activity.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Não foi possível ler um dos ficheiros escolhidos.")
                    file
                }
                activity.runOnUiThread {
                    if (pending !== request || activity.isDestroyed || request.prompt.isComplete) {
                        batch.deleteRecursively()
                        if (pending === request) dismiss(request)
                        return@runOnUiThread
                    }
                    try {
                        // GeckoView 137 cannot resolve many content:// providers:
                        // it reads the legacy _data column. Use our readable copies.
                        val answer = if (request.prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE)
                            request.prompt.confirm(activity.applicationContext, files.map { Uri.fromFile(it) }.toTypedArray())
                        else request.prompt.confirm(activity.applicationContext, Uri.fromFile(files.single()))
                        release(request)
                        request.result.complete(answer)
                        // Copies stay available during SAPO's asynchronous upload.
                    } catch (_: Exception) {
                        batch.deleteRecursively()
                        dismiss(request)
                        toast("Não foi possível entregar os anexos ao SAPO. Tenta novamente.")
                    }
                }
            } catch (_: Exception) {
                batch.deleteRecursively()
                activity.runOnUiThread {
                    if (pending === request) {
                        dismiss(request)
                        toast("Não foi possível ler os anexos. Confirma que os ficheiros estão disponíveis e tenta novamente.")
                    }
                }
            }
        }.start()
    }

    fun close() {
        pending?.let { dismiss(it) }
        sessions.forEach { if (it.promptDelegate === delegate) it.promptDelegate = null }
        sessions.clear()
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
}
