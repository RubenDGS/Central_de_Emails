package pt.caixa6

/** Match a completed scan to its worker run; a stale page cannot finish a new scan. */
internal class SapoCheckProgress {
    private var sequence = 0L
    private val tokens = mutableMapOf<String, String>()
    private val finished = mutableMapOf<String, String>()
    fun begin(accountId: String): String = (++sequence).toString().also {
        tokens[accountId] = it
        finished.remove(accountId)
    }
    fun currentToken(accountId: String): String? = tokens[accountId]
    fun complete(accountId: String, token: String) {
        if (token.isNotEmpty() && tokens[accountId] == token) finished[accountId] = token
    }
    fun shouldFinish(accountId: String, token: String, started: Long, now: Long): Boolean =
        tokens[accountId] != token || finished[accountId] == token || now - started >= 45_000L
}
