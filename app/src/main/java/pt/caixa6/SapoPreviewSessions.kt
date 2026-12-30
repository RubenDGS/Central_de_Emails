package pt.caixa6

/** Preview ownership is independent of the selected tab and of mail monitoring. */
internal class SapoPreviewSessions<T : Any> {
    private val pages = mutableMapOf<String, T>()
    fun get(accountId: String): T? = pages[accountId]
    fun put(accountId: String, page: T): T? = pages.put(accountId, page)
    fun take(accountId: String, expected: T? = null): T? {
        val current = pages[accountId] ?: return null
        if (expected != null && current !== expected) return null
        return pages.remove(accountId)
    }
}
