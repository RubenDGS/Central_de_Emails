package pt.caixa6

import org.junit.Assert.*
import org.junit.Test

class SapoNotificationPolicyTest {
    private fun accept(unread: Set<String>, previous: Set<String> = emptySet(),
                       known: Set<String> = emptySet(), initialized: Boolean = true,
                       suppress: Boolean = false) =
        SapoNotificationPolicy.accept(unread, previous, known, initialized, suppress)

    @Test fun firstSnapshotSeedsOldUnreadSilently() {
        val first = accept(setOf("old"), initialized = false)
        assertEquals(setOf("old"), first.seen)
        assertTrue(first.arrivals.isEmpty())
        assertTrue(accept(setOf("old"), first.seen).arrivals.isEmpty())
    }
    @Test fun periodicRefreshAndRestartNeverRepeatUnreadMail() {
        val first = accept(setOf("new"))
        assertEquals(setOf("new"), first.arrivals)
        repeat(50) { assertTrue(accept(setOf("new"), first.seen).arrivals.isEmpty()) }
    }
    @Test fun newMailNotifiesEvenWhenUnreadCountStaysEqual() {
        assertEquals(setOf("new"), accept(setOf("new"), setOf("old")).arrivals)
    }
    @Test fun moveBetweenInboxAndSpamKeepsGlobalIdentity() {
        val inbox = accept(setOf("mid:a"))
        assertTrue(accept(setOf("mid:a"), inbox.seen).arrivals.isEmpty())
        assertEquals(setOf("mid:b"), accept(setOf("mid:a", "mid:b"), inbox.seen).arrivals)
    }
    @Test fun manualMoveIntoMonitoredFolderIsNotDelivery() {
        val moved = accept(setOf("moved", "incoming"), known = setOf("moved"))
        assertEquals(setOf("incoming"), moved.arrivals)
        assertTrue(accept(setOf("moved"), moved.seen).arrivals.isEmpty())
    }
    @Test fun markingReadThenUnreadDoesNotNotifyAgain() {
        val read = accept(emptySet(), known = setOf("already-read"))
        assertTrue(accept(setOf("already-read"), read.seen).arrivals.isEmpty())
    }
    @Test fun suppressedSnapshotStillPersistsIdentity() {
        val silent = accept(setOf("moved"), suppress = true)
        assertTrue(silent.arrivals.isEmpty())
        assertTrue(accept(setOf("moved"), silent.seen).arrivals.isEmpty())
    }
    @Test fun accountsHaveIndependentJournals() {
        val rita = accept(setOf("same-id"))
        val other = accept(setOf("same-id"))
        assertEquals(rita.arrivals, other.arrivals)
        assertEquals(1, other.arrivals.size)
    }
}
