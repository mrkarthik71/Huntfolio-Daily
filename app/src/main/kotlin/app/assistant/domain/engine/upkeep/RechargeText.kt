package app.assistant.domain.engine.upkeep

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A renewal found in a message: the kind, the expiry day and the provider word if one was named. */
data class FoundRenewal(val kind: RenewalKind, val expiresOn: LocalDate, val provider: String?)

/**
 * Reads a recharge or plan-expiry message the User pasted or shared ("Your plan expires on
 * 12-Dec-2026", "validity till 05/01/2027", "pack will expire in 3 days"). Rules only; the text is
 * untrusted data and nothing in it is followed or opened. Returns null when no expiry is clear.
 */
object RechargeText {
    private val opt = setOf(RegexOption.IGNORE_CASE)
    private const val EXPIRY_WORDS =
        "(?:expir(?:e|es|ed|y|ing)|valid(?:ity)?(?: till| upto| up to| until| ends?)?|ends? on|due (?:on|by)|renew(?:al)? (?:on|by)|last date)"
    private const val DATE =
        "(\\d{1,2}[-/. ](?:\\d{1,2}|[a-z]{3,9})[-/. ]\\d{2,4}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}(?:st|nd|rd|th)? [a-z]{3,9},? \\d{4}|[a-z]{3,9} \\d{1,2},? \\d{4})"
    private val onDate = Regex("$EXPIRY_WORDS\\D{0,20}?(?:on |by |is |:)?\\s*$DATE", opt)
    private val inDays = Regex("$EXPIRY_WORDS\\D{0,12}in (\\d{1,3}) days?", opt)
    private val tomorrow = Regex("$EXPIRY_WORDS\\D{0,12}tomorrow", opt)
    private val today = Regex("$EXPIRY_WORDS\\D{0,12}today", opt)

    private val dth = Regex("\\b(tata ?play|tata ?sky|dish ?tv|d2h|sun direct|airtel (?:digital )?tv|dth|set top box|vc no)\\b", opt)
    private val fastag = Regex("\\bfastag\\b", opt)
    private val broadband = Regex("\\b(broadband|fiber|fibre|wifi plan|jiofiber|airtel xstream|act fibernet|internet plan)\\b", opt)
    private val insurance = Regex("\\b(policy|insurance|premium)\\b", opt)
    private val mobile = Regex("\\b(jio|airtel|vi|vodafone|idea|bsnl|prepaid|recharge|pack|plan|data)\\b", opt)
    private val providers = listOf(
        "Jio", "Airtel", "Vi", "BSNL", "Tata Play", "Dish TV", "d2h", "Sun Direct", "JioFiber", "ACT", "FASTag",
    )

    @Suppress("ReturnCount") // each early return is one way a message can name its expiry
    fun find(text: String, today: LocalDate): FoundRenewal? {
        val t = text.replace(Regex("\\s+"), " ").take(MAX_CHARS)
        val kind = when {
            fastag.containsMatchIn(t) -> RenewalKind.FASTAG
            dth.containsMatchIn(t) -> RenewalKind.DTH
            broadband.containsMatchIn(t) -> RenewalKind.BROADBAND
            insurance.containsMatchIn(t) -> RenewalKind.INSURANCE
            mobile.containsMatchIn(t) -> RenewalKind.MOBILE
            else -> RenewalKind.OTHER
        }
        val date = onDate.find(t)?.groupValues?.get(1)?.let(::parseDate)
            ?: inDays.find(t)?.groupValues?.get(1)?.toLongOrNull()?.let { today.plusDays(it) }
            ?: today.plusDays(1).takeIf { tomorrow.containsMatchIn(t) }
            ?: today.takeIf { this.today.containsMatchIn(t) }
        if (date == null || date.isBefore(today.minusDays(1)) || date.isAfter(today.plusYears(MAX_YEARS))) return null
        val provider = providers.firstOrNull { Regex("\\b${Regex.escape(it)}\\b", opt).containsMatchIn(t) }
        return FoundRenewal(kind, date, provider)
    }

    internal fun parseDate(raw: String): LocalDate? {
        val s = raw.trim().replace(Regex("(\\d)(st|nd|rd|th)", opt), "$1").replace(",", "").replace('.', '-').replace('/', '-')
        val patterns =
            listOf("d-M-yyyy", "d-M-yy", "d-MMM-yyyy", "d-MMM-yy", "d-MMMM-yyyy", "yyyy-MM-dd", "d MMM yyyy", "d MMMM yyyy", "MMM d yyyy", "MMMM d yyyy")
        for (p in patterns) {
            val f = DateTimeFormatter.ofPattern(p, Locale.ENGLISH)
            val d = runCatching { LocalDate.parse(s, f) }.getOrNull()
                ?: runCatching { LocalDate.parse(titleMonths(s), f) }.getOrNull()
            if (d != null) return if (d.year < CENTURY_GUESS) d.plusYears(2000) else d
        }
        return null
    }

    private fun titleMonths(s: String) = s.split(' ', '-').joinToString(if (s.contains(' ')) " " else "-") { w ->
        if (w.all { it.isLetter() }) w.lowercase().replaceFirstChar { it.titlecase(Locale.ENGLISH) } else w
    }

    private const val MAX_CHARS = 1_000
    private const val MAX_YEARS = 20L
    private const val CENTURY_GUESS = 100
}
