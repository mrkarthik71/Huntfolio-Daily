package app.assistant.domain.engine.assist

import app.assistant.domain.model.EnergyTag
import java.time.LocalDate

/** An open task as "Do next" weighs it. */
data class NextCandidate(
    val id: Long,
    val title: String,
    val minutes: Int?,
    val priority: Int,
    val energy: EnergyTag,
    val due: LocalDate?,
    val planned: LocalDate?,
)

/** Why this task is the one to do now; the screen turns it into a short line. */
enum class NextReason { OVERDUE, DUE_TODAY, FITS_BEFORE_NEXT, TOP_PRIORITY, QUICK_WIN }

data class NextAction(val task: NextCandidate, val reason: NextReason, val freeMinutes: Int?)

/**
 * Picks the single task to do right now from today's and overdue work: what is overdue or due today
 * first, then what fits in the free time before the next meeting, then priority; a short task wins
 * when only a few minutes are free; deep work is held back when energy is low. Rules only.
 */
object NextActionRules {
    private const val DEFAULT_MINUTES = 30
    private const val QUICK = 15
    private const val SHORT_GAP = 30
    private const val W_OVERDUE = 60
    private const val W_DUE = 50
    private const val W_PRIORITY = 8
    private const val W_FITS = 15
    private const val W_QUICK = 10
    private const val W_TIRED_DEEP = 20
    private const val MAX_PRIORITY = 5

    /**
     * [skip] holds ids the User passed over this time. [freeMinutes] is the time until the next meeting
     * (or the end of the working day); null when nothing bounds it.
     */
    fun pick(open: List<NextCandidate>, today: LocalDate, freeMinutes: Int?, lowEnergy: Boolean, skip: Set<Long> = emptySet()): NextAction? {
        val pool = open.filter { it.id !in skip && relevant(it, today) }
        val best = pool.maxWithOrNull(compareBy<NextCandidate> { score(it, today, freeMinutes, lowEnergy) }.thenBy { -(it.minutes ?: DEFAULT_MINUTES) })
            ?: return null
        return NextAction(best, reasonFor(best, today, freeMinutes), freeMinutes)
    }

    private fun relevant(t: NextCandidate, today: LocalDate): Boolean =
        (t.planned != null && !t.planned.isAfter(today)) || (t.due != null && !t.due.isAfter(today.plusDays(1)))

    private fun score(t: NextCandidate, today: LocalDate, free: Int?, lowEnergy: Boolean): Int {
        val minutes = t.minutes ?: DEFAULT_MINUTES
        var s = (MAX_PRIORITY + 1 - t.priority.coerceIn(1, MAX_PRIORITY)) * W_PRIORITY
        if (t.due != null && t.due.isBefore(today)) {
            s += W_OVERDUE
        } else if (t.due == today) {
            s += W_DUE
        }
        if (free != null && minutes <= free) s += W_FITS
        if (free != null && free < SHORT_GAP && minutes <= QUICK) s += W_QUICK
        if (lowEnergy && t.energy == EnergyTag.DEEP_WORK) s -= W_TIRED_DEEP
        return s
    }

    private fun reasonFor(t: NextCandidate, today: LocalDate, free: Int?): NextReason {
        val minutes = t.minutes ?: DEFAULT_MINUTES
        return when {
            t.due != null && t.due.isBefore(today) -> NextReason.OVERDUE
            t.due == today -> NextReason.DUE_TODAY
            free != null && free < SHORT_GAP && minutes <= QUICK -> NextReason.QUICK_WIN
            free != null && minutes <= free -> NextReason.FITS_BEFORE_NEXT
            else -> NextReason.TOP_PRIORITY
        }
    }
}
