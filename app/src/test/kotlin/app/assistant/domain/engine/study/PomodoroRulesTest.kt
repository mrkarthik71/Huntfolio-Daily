package app.assistant.domain.engine.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class PomodoroRulesTest {
    private val t0 = Instant.parse("2026-12-03T10:00:00Z")
    private fun min(m: Long) = t0.plus(Duration.ofMinutes(m))
    private val base = PomodoroRules.idle(1, "Polity", 25, 5, 15)

    @Test
    fun focusEndsIntoBreakAndCountsMinutes() {
        val s = PomodoroRules.advance(PomodoroRules.startFocus(base, t0), min(26))
        assertEquals(TimerPhase.BREAK, s.timer.phase)
        assertEquals(25, s.focusDone)
        assertEquals(1, s.timer.round)
        assertEquals(5, s.timer.minutes)
        assertEquals(min(25), s.timer.startedAt)
    }

    @Test
    fun breakEndsIntoReadyNotAnotherRound() {
        val s = PomodoroRules.advance(PomodoroRules.startFocus(base, t0), min(120))
        assertEquals(TimerPhase.IDLE, s.timer.phase)
        assertNull(s.timer.startedAt)
        assertEquals(25, s.focusDone)
    }

    @Test
    fun everyFourthBreakIsLong() {
        var t = base.copy(round = 3)
        t = PomodoroRules.advance(PomodoroRules.startFocus(t, t0), min(25)).timer
        assertEquals(4, t.round)
        assertEquals(15, t.minutes)
    }

    @Test
    fun skipAndStopKeepMinutesStudied() {
        val running = PomodoroRules.startFocus(base, t0)
        assertEquals(10, PomodoroRules.skip(running, min(10)).focusDone)
        val stopped = PomodoroRules.stop(running, min(7))
        assertEquals(7, stopped.focusDone)
        assertEquals(TimerPhase.IDLE, stopped.timer.phase)
        assertEquals(0, PomodoroRules.stop(PomodoroRules.skip(running, min(10)).timer, min(12)).focusDone)
    }

    @Test
    fun timerAndTickedMinutesAreNotCountedTwice() {
        val d = LocalDate.of(2026, 12, 3)
        val logs = listOf(
            StudyLogEntry(d, "STUDY:Polity", "Polity", 120),
            StudyLogEntry(d, StudyPlanner.timerKey("Polity"), "Polity", 100),
            StudyLogEntry(d, "MOCK:", null, 120),
        )
        assertEquals(240, StudyPlanner.countedLogs(logs).sumOf { it.minutes })
    }
}
