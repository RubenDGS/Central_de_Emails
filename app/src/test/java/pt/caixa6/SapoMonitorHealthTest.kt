package pt.caixa6

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SapoMonitorHealthTest {
    @Test fun missingNativeContactIsDistinguishableFromAConfirmedZero() {
        val health = SapoMonitorHealth()
        assertTrue(health.describe(1000, 0).contains("sem leitura"))
        health.message(JSONObject().put("type", "sapo_count"), 1000)
        health.count = 0;health.countAt = 1000
        val status = health.describe(2000, 1)
        assertTrue(status.contains("Entrada: 0"))
        assertFalse(status.contains("sem leitura"))
    }
    @Test fun supportStatusDoesNotExposeMessageFieldsOrUnknownTypeText() {
        val health = SapoMonitorHealth()
        health.message(JSONObject().put("type", "private-type@example.test")
            .put("body", "private body").put("token", "private-token")
            .put("unreadIds", "private-message-id"), 1000)
        val status = health.describe(2000, 0)
        for (secret in listOf("private-type", "private body", "private-token", "private-message-id"))
            assertFalse(status.contains(secret))
    }
}
