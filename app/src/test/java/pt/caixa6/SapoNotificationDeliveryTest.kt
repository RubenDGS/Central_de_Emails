package pt.caixa6

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = Application::class)
class SapoNotificationDeliveryTest {
    private lateinit var app: Caixa6App
    private lateinit var manager: NotificationManager
    private fun application(): Caixa6App = Caixa6App().also {
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java).apply {
            isAccessible = true
        }.invoke(it, RuntimeEnvironment.getApplication())
    }
    @Before fun setup() {
        app = application()
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.getSharedPreferences("central-emails", Context.MODE_PRIVATE).edit().clear().commit()
        manager = app.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        Caixa6App::class.java.getDeclaredMethod("createNotificationChannel").apply { isAccessible = true }.invoke(app)
    }
    private fun snapshot(account: String, ids: Set<String>, folder: String = "INBOX",
                         known: Set<String> = emptySet(), complete: Boolean = true) {
        Caixa6App::class.java.getDeclaredMethod("updateSapoUnread", String::class.java, Int::class.javaPrimitiveType,
            Set::class.java, String::class.java, Boolean::class.javaPrimitiveType, Set::class.java,
            Boolean::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(app, account, ids.size, ids, folder, false, known, complete)
    }
    @Test fun newMailCreatesAVisibleStandaloneNotificationWithTheRightAccount() {
        snapshot("rita_sapo", setOf("mid:old"))
        snapshot("rita_sapo", setOf("mid:old", "mid:new"))
        val alerts = manager.activeNotifications
        assertEquals(1, alerts.size)
        val notification = alerts.single().notification
        assertNull(notification.group)
        assertEquals(Notification.CATEGORY_EMAIL, notification.category)
        assertTrue(notification.extras.getString(Notification.EXTRA_TITLE)!!.contains("Rita Sapo"))
        assertEquals("rita_sapo", shadowOf(notification.contentIntent).savedIntent.getStringExtra("open_account"))
        assertEquals(NotificationManager.IMPORTANCE_HIGH, manager.getNotificationChannel("mail").importance)
    }
    @Test fun periodicChecksAndProcessRestartNeverRepeatTheSameMessage() {
        snapshot("rita_sapo", emptySet())
        snapshot("rita_sapo", setOf("mid:new"))
        repeat(30) { snapshot("rita_sapo", setOf("mid:new")) }
        assertEquals(1, manager.activeNotifications.size)
        manager.cancelAll(); app = application()
        snapshot("rita_sapo", setOf("mid:new"))
        assertTrue(manager.activeNotifications.isEmpty())
    }
    @Test fun leonorNotificationDoesNotOpenOrNameRita() {
        snapshot("rita_sapo", emptySet());snapshot("leonor_sapo", emptySet())
        snapshot("leonor_sapo", setOf("mid:leonor"))
        val notification = manager.activeNotifications.single().notification
        assertTrue(notification.extras.getString(Notification.EXTRA_TITLE)!!.contains("Leonor Sapo"))
        assertEquals("leonor_sapo", shadowOf(notification.contentIntent).savedIntent.getStringExtra("open_account"))
    }
    @Test fun partialSnapshotStillNotifiesResolvedNewMailAfterTheBaseline() {
        snapshot("rita_sapo", setOf("mid:old"))
        snapshot("rita_sapo", setOf("mid:old", "mid:new"), complete = false)
        snapshot("rita_sapo", setOf("mid:old", "mid:new"), complete = false)
        assertEquals(1, manager.activeNotifications.size)
    }
    @Test fun partialFirstSnapshotDoesNotTurnOldRecoveredMailIntoNewMail() {
        snapshot("rita_sapo", setOf("mid:old-a"), complete = false)
        snapshot("rita_sapo", setOf("mid:old-a", "mid:old-b"))
        assertTrue(manager.activeNotifications.isEmpty())
        snapshot("rita_sapo", setOf("mid:old-a", "mid:old-b", "mid:new"))
        assertEquals(1, manager.activeNotifications.size)
    }
    @Test fun knownMovesAndSpamUseOnePersistentJournal() {
        snapshot("rita_sapo", emptySet());snapshot("rita_sapo", emptySet(), folder = "SPAM")
        snapshot("rita_sapo", setOf("mid:moved"), known = setOf("mid:moved"))
        snapshot("rita_sapo", setOf("mid:moved"), folder = "SPAM")
        assertTrue(manager.activeNotifications.isEmpty())
        snapshot("rita_sapo", setOf("mid:moved", "mid:spam-new"), folder = "SPAM")
        assertEquals(1, manager.activeNotifications.size)
    }
    @Test fun trashNeverCreatesAndroidNotificationsEvenWithUnreadMessages() {
        snapshot("rita_sapo", emptySet(), folder = "TRASH")
        snapshot("rita_sapo", setOf("mid:deleted-unread"), folder = "TRASH")
        assertTrue(manager.activeNotifications.isEmpty())
    }
}
