package pt.caixa6

/** Folder-independent RFC identities, scoped to one authenticated account. */
internal object SapoNotificationPolicy {
    data class Result(val seen: Set<String>, val arrivals: Set<String>)

    fun accept(
        unread: Set<String>,
        previous: Set<String>,
        known: Set<String>,
        initialized: Boolean,
        suppress: Boolean
    ): Result {
        val arrivals = if (initialized && !suppress) unread - previous - known else emptySet()
        return Result(previous + unread + known, arrivals)
    }
}
