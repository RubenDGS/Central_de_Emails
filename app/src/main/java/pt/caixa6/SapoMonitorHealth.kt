package pt.caixa6

import org.json.JSONObject

/** Local support state: no email bodies, addresses, tokens or message IDs. */
internal class SapoMonitorHealth {
    var extension = "a instalar"
    var host = "sem página"
    var connectedAt: Long? = null
    var lastMessageAt: Long? = null
    var countAt: Long? = null
    var count: Int? = null
    var notificationAt: Long? = null
    private var lastType = "nenhuma"
    fun message(value: JSONObject?, now: Long) {
        val type = value?.optString("type")
        lastType = if (type in setOf("sapo_context", "sapo_count", "sapo_known", "sapo_state", "sapo_cycle")) type!! else "desconhecida"
        lastMessageAt = now
    }
    private fun age(time: Long?, now: Long): String =
        if (time == null) "sem registo" else "há ${((now - time).coerceAtLeast(0) / 1000)} s"
    fun describe(now: Long, ports: Int): String =
        "Página: $host\nExtensão: $extension\nLigações ativas: $ports\n" +
        "Último contacto: ${age(lastMessageAt, now)}\n" +
        "Última mensagem: $lastType\n" +
        "Última leitura da Entrada: ${count?.toString() ?: "sem leitura"} (${age(countAt, now)})\n" +
        "Última notificação: ${age(notificationAt, now)}"
}
