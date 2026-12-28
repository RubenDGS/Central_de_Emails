package pt.caixa6

/** Keep a displayed Inbox counter consistent with SAPO's own sidebar.
 * Server-only polling takes over when the browsing page stops reporting. */
internal class SapoBadgePolicy {
    private val lastObservation = mutableMapOf<String, Long>()
    private val lastSidebar = mutableMapOf<String, Long>()

    fun accept(accountId: String, observedAt: Long, sidebar: Boolean, now: Long): Boolean {
        if (observedAt < 0 || observedAt < (lastObservation[accountId] ?: 0L)) return false
        val live = lastSidebar[accountId]
        if (!sidebar && live != null && now - live < 15_000L) return false
        lastObservation[accountId] = observedAt
        if (sidebar) lastSidebar[accountId] = now
        return true
    }
}
