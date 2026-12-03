package app.assistant.domain.engine.tax

import app.assistant.domain.model.Paise
import java.time.LocalDate
import java.time.Month
import java.time.temporal.ChronoUnit

/**
 * Income-tax deduction sections the User records payments under. [limit] is the usual yearly cap
 * in paise (null = no fixed cap). These are the old-regime deductions; the screen says so.
 */
enum class TaxSection(val limit: Long?) {
    C80(150_000_00),
    CCD1B(50_000_00),
    D80_SELF(25_000_00),
    D80_PARENTS(25_000_00),
    E80(null),
    G80(null),
    TTA80(10_000_00),
    HOME_LOAN_24B(200_000_00),
    OTHER(null),
}

/** One payment the User recorded for a financial year ([fy] is the starting year: 2026 means FY 2026-27). */
data class TaxEntry(val id: Long, val fy: Int, val section: TaxSection, val title: String, val amount: Paise, val on: LocalDate)

data class SectionUse(val section: TaxSection, val used: Long, val limit: Long?) {
    val left: Long? get() = limit?.let { (it - used).coerceAtLeast(0) }
    val counted: Long get() = limit?.let { minOf(used, it) } ?: used
}

enum class TaxDateKind { ADVANCE_1, ADVANCE_2, ADVANCE_3, ADVANCE_4, ITR, ITR_BELATED }

/** A usual tax date; [percent] is the share of advance tax due by then (0 for return dates). */
data class TaxDate(val kind: TaxDateKind, val on: LocalDate, val percent: Int)

/**
 * Rules for the tax helper: which financial year a day falls in, how much of each section is used,
 * and the usual advance-tax and return dates. Record-keeping only; nothing is filed or paid.
 */
object TaxRules {
    /** India's financial year starts on 1 April. */
    fun fyOf(date: LocalDate): Int = if (date.monthValue >= Month.APRIL.value) date.year else date.year - 1

    fun use(entries: List<TaxEntry>, fy: Int): List<SectionUse> {
        val mine = entries.filter { it.fy == fy }
        return TaxSection.entries.map { s -> SectionUse(s, mine.filter { it.section == s }.sumOf { it.amount.value }, s.limit) }
    }

    /** The total that counts for deduction: each section up to its cap. */
    fun totalDeduction(entries: List<TaxEntry>, fy: Int): Long = use(entries, fy).sumOf { it.counted }

    /** The usual dates for [fy]: four advance-tax instalments in the year, then the return dates after it. */
    fun dates(fy: Int): List<TaxDate> = listOf(
        TaxDate(TaxDateKind.ADVANCE_1, LocalDate.of(fy, Month.JUNE, MID), FIRST),
        TaxDate(TaxDateKind.ADVANCE_2, LocalDate.of(fy, Month.SEPTEMBER, MID), SECOND),
        TaxDate(TaxDateKind.ADVANCE_3, LocalDate.of(fy, Month.DECEMBER, MID), THIRD),
        TaxDate(TaxDateKind.ADVANCE_4, LocalDate.of(fy + 1, Month.MARCH, MID), ALL),
        TaxDate(TaxDateKind.ITR, LocalDate.of(fy + 1, Month.JULY, LAST_JULY), 0),
        TaxDate(TaxDateKind.ITR_BELATED, LocalDate.of(fy + 1, Month.DECEMBER, LAST_DEC), 0),
    )

    /** The next dates from [today] on, across this and last year's list. */
    fun upcoming(today: LocalDate, count: Int = 3): List<TaxDate> =
        (dates(fyOf(today) - 1) + dates(fyOf(today))).filter { !it.on.isBefore(today) }.sortedBy { it.on }.take(count)

    fun daysLeft(d: TaxDate, today: LocalDate): Int = ChronoUnit.DAYS.between(today, d.on).toInt()

    /** Reminders a week before each date and on the day, between [from] and [to]. Ref: `tax:KIND:date:lead`. */
    fun alerts(from: LocalDate, to: LocalDate): List<Pair<String, LocalDate>> = upcoming(from, ALERT_DATES).flatMap { d ->
        listOf(LEAD, 0).map { lead -> "tax:${d.kind}:${d.on}:$lead" to maxOf(d.on.minusDays(lead.toLong()), from) }
    }.filter { !it.second.isAfter(to) }.distinctBy { it.first }

    fun parseRef(ref: String): TaxDate? {
        val p = ref.split(':').takeIf { it.size == REF_PARTS && it[0] == "tax" } ?: return null
        val kind = runCatching { TaxDateKind.valueOf(p[1]) }.getOrNull() ?: return null
        val on = runCatching { LocalDate.parse(p[2]) }.getOrNull() ?: return null
        return dates(fyOf(on)).plus(dates(fyOf(on) - 1)).firstOrNull { it.kind == kind && it.on == on }
    }

    private const val MID = 15
    private const val LAST_JULY = 31
    private const val LAST_DEC = 31
    private const val FIRST = 15
    private const val SECOND = 45
    private const val THIRD = 75
    private const val ALL = 100
    private const val LEAD = 7
    private const val ALERT_DATES = 2
    private const val REF_PARTS = 4
}
