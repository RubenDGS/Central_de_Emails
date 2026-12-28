package pt.caixa6
import org.junit.Assert.*
import org.junit.Test
class SapoCheckProgressTest {
    @Test fun slowScanIsNotInterruptedAfterSixOrElevenSeconds() {
        val progress = SapoCheckProgress(); val token = progress.begin("rita")
        assertFalse(progress.shouldFinish("rita", token, 0, 6_500))
        assertFalse(progress.shouldFinish("rita", token, 0, 11_000))
        assertFalse(progress.shouldFinish("rita", token, 0, 44_999))
        assertTrue(progress.shouldFinish("rita", token, 0, 45_000))
    }
    @Test fun completedCycleCanFinishImmediately() {
        val progress = SapoCheckProgress(); val token = progress.begin("rita")
        progress.complete("rita", token)
        assertTrue(progress.shouldFinish("rita", token, 0, 1_000))
    }
    @Test fun oldPageCompletionCannotFinishANewScan() {
        val progress = SapoCheckProgress(); val old = progress.begin("rita"); val current = progress.begin("rita")
        progress.complete("rita", old)
        assertFalse(progress.shouldFinish("rita", current, 0, 2_000))
    }
    @Test fun completionFromAnotherAccountIsIgnored() {
        val progress = SapoCheckProgress(); val rita = progress.begin("rita"); val leonor = progress.begin("leonor")
        progress.complete("rita", leonor)
        assertFalse(progress.shouldFinish("rita", rita, 0, 2_000))
        progress.complete("leonor", leonor)
        assertTrue(progress.shouldFinish("leonor", leonor, 0, 2_000))
        assertFalse(progress.shouldFinish("rita", rita, 0, 2_000))
    }
}
