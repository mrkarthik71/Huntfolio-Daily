package app.assistant.domain.engine.reading

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A link the User saved to read later. The app never fetches it; tapping opens the User's browser. */
data class ReadItem(val id: Long, val url: String, val title: String, val addedOn: LocalDate, val readOn: LocalDate?, val note: String) {
    val unread: Boolean get() = readOn == null
}

data class FoundLink(val url: String, val title: String)

object ReadLaterRules {
    private val link = Regex("https?://[^\\s<>\"')\\]]+", RegexOption.IGNORE_CASE)

    /** The first web link in shared text, and the words around it as a title. Null when there is no link. */
    fun find(text: String): FoundLink? {
        val m = link.find(text) ?: return null
        val url = m.value.trimEnd('.', ',', ';', ':', '!', '?').take(MAX_URL)
        val rest = text.removeRange(m.range).replace(Regex("\\s+"), " ").trim().trim('-', '|', ':', '·').trim()
        val title = rest.take(MAX_TITLE).ifBlank { hostOf(url) }
        return FoundLink(url, title)
    }

    fun hostOf(url: String): String = url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.").take(MAX_TITLE)

    /** Only web links are opened, so a saved `intent:` or `file:` string can never launch anything else. */
    fun isWebLink(url: String): Boolean = url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    fun staleCount(items: List<ReadItem>, today: LocalDate, days: Int = STALE_DAYS): Int =
        items.count { it.unread && ChronoUnit.DAYS.between(it.addedOn, today) >= days }

    const val MAX_URL = 2_000
    const val MAX_TITLE = 120
    private const val STALE_DAYS = 7
}
