package pt.caixa6

/** Provider filenames are labels, never filesystem paths. */
internal object AttachmentNames {
    fun safeName(value: String?, fallback: String): String {
        val cleaned = value.orEmpty().replace(Regex("[\\p{Cntrl}/\\\\]"), "_").trim()
        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") return fallback
        if (cleaned.length <= 80) return cleaned
        val extension = cleaned.substringAfterLast('.', "").takeIf { it.length in 1..12 }
        return cleaned.take(64) + (extension?.let { ".$it" } ?: "")
    }
}
