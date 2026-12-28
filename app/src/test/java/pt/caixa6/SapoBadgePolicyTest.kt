package pt.caixa6

import org.junit.Assert.*
import org.junit.Test

class SapoBadgePolicyTest {
    @Test fun liveInboxZeroIsNotReplacedByABackgroundCount() {
        val policy = SapoBadgePolicy()
        assertTrue(policy.accept("rita", 100, true, 0))
        assertFalse(policy.accept("rita", 200, false, 1_000))
        assertTrue(policy.accept("rita", 300, true, 10_000))
        assertFalse(policy.accept("rita", 400, false, 20_000))
    }
    @Test fun serverTakesOverAfterTheSidebarStopsReporting() {
        val policy = SapoBadgePolicy()
        assertTrue(policy.accept("rita", 100, true, 0))
        assertTrue(policy.accept("rita", 200, false, 15_000))
    }
    @Test fun unopenedAccountCanUseServerCountsImmediately() {
        assertTrue(SapoBadgePolicy().accept("mae", 100, false, 0))
    }
    @Test fun accountsDoNotBlockEachOther() {
        val policy = SapoBadgePolicy()
        assertTrue(policy.accept("rita", 100, true, 0))
        assertTrue(policy.accept("mae", 200, false, 1_000))
    }
    @Test fun delayedSnapshotsCannotResurrectAnOldBadge() {
        val policy = SapoBadgePolicy()
        assertTrue(policy.accept("rita", 200, true, 0))
        assertFalse(policy.accept("rita", 100, true, 1_000))
        assertFalse(policy.accept("rita", 100, false, 20_000))
    }
    @Test fun returningToThePageRestoresSidebarAuthority() {
        val policy = SapoBadgePolicy()
        assertTrue(policy.accept("rita", 100, false, 0))
        assertTrue(policy.accept("rita", 200, true, 1_000))
        assertFalse(policy.accept("rita", 300, false, 2_000))
    }
}
