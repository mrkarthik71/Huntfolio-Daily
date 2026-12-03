package app.assistant.domain.engine.study

import java.time.Duration
import java.time.Instant

enum class TimerPhase { FOCUS, BREAK, IDLE }

/**
 * The study timer. [round] counts focus rounds finished in this sitting; every
 * [roundsBeforeLong]th break is the long one. [startedAt] is null while idle.
 */
data class StudyTimer(
    val planId: Long?,
    val subject: String,
    val phase: TimerPhase,
    val startedAt: Instant?,
    val minutes: Int,
    val round: Int,
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val roundsBeforeLong: Int = 4,
) {
    val endsAt: Instant? get() = startedAt?.plus(Duration.ofMinutes(minutes.toLong()))
}

/** What happened when the timer moved on: the new state and the focus minutes to record. */
data class TimerStep(val timer: StudyTimer, val focusDone: Int)

/** Pomodoro rules: focus, then a short break (a long one every 4th round), then wait for the User. */
object PomodoroRules {
    fun idle(planId: Long?, subject: String, focus: Int, shortBreak: Int, longBreak: Int) =
        StudyTimer(planId, subject, TimerPhase.IDLE, null, focus, 0, focus, shortBreak, longBreak)

    fun startFocus(t: StudyTimer, now: Instant): StudyTimer = t.copy(phase = TimerPhase.FOCUS, startedAt = now, minutes = t.focusMinutes)

    fun nextBreak(t: StudyTimer): Int = if (t.round > 0 && t.round % t.roundsBeforeLong == 0) t.longBreakMinutes else t.breakMinutes

    /** Moves through every phase that has ended by [now]. A finished focus round starts its break at once. */
    fun advance(t: StudyTimer, now: Instant): TimerStep {
        var cur = t
        var done = 0
        var end = cur.endsAt
        while (end != null && !now.isBefore(end)) {
            cur = when (cur.phase) {
                TimerPhase.FOCUS -> {
                    done += cur.minutes
                    val next = cur.copy(round = cur.round + 1)
                    next.copy(phase = TimerPhase.BREAK, startedAt = end, minutes = nextBreak(next))
                }
                else -> cur.copy(phase = TimerPhase.IDLE, startedAt = null, minutes = cur.focusMinutes)
            }
            end = cur.endsAt
        }
        return TimerStep(cur, done)
    }

    /** Ends the current phase now. Skipping focus keeps the whole minutes studied so far. */
    fun skip(t: StudyTimer, now: Instant): TimerStep {
        val start = t.startedAt ?: return TimerStep(t, 0)
        return when (t.phase) {
            TimerPhase.FOCUS -> {
                val studied = Duration.between(start, now).toMinutes().toInt().coerceIn(0, t.minutes)
                val next = t.copy(round = t.round + 1)
                TimerStep(next.copy(phase = TimerPhase.BREAK, startedAt = now, minutes = nextBreak(next)), studied)
            }
            else -> TimerStep(t.copy(phase = TimerPhase.IDLE, startedAt = null, minutes = t.focusMinutes), 0)
        }
    }

    /** Stops the sitting; minutes of a running focus round still count. */
    fun stop(t: StudyTimer, now: Instant): TimerStep {
        val start = t.startedAt
        val studied = if (t.phase == TimerPhase.FOCUS && start != null) {
            Duration.between(start, now).toMinutes().toInt().coerceIn(0, t.minutes)
        } else {
            0
        }
        return TimerStep(t.copy(phase = TimerPhase.IDLE, startedAt = null, minutes = t.focusMinutes, round = 0), studied)
    }

    /** Presets: focus / short break / long break minutes. */
    val PRESETS = listOf(Triple(25, 5, 15), Triple(50, 10, 20), Triple(90, 15, 30))
}
