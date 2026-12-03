package app.assistant.domain.engine.report

import app.assistant.domain.engine.study.StudyLogEntry
import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.model.Habit
import app.assistant.domain.model.HabitCheck
import app.assistant.domain.model.HabitKind
import app.assistant.domain.model.MoodEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class WeeklyReportsTest {
    private val thu = LocalDate.of(2026, 12, 3)

    @Test
    fun weekRunsMondayToSunday() {
        assertEquals(LocalDate.of(2026, 11, 30) to LocalDate.of(2026, 12, 6), WeeklyReports.weekOf(thu))
    }

    @Test
    fun studyMinutesDoNotCountTimerAndTickTwice() {
        val logs = listOf(
            StudyLogEntry(thu, "STUDY:Polity", "Polity", 90),
            StudyLogEntry(thu, StudyPlanner.timerKey("Polity"), "Polity", 75),
            StudyLogEntry(thu.minusDays(1), "STUDY:Economy", "Economy", 60),
            StudyLogEntry(thu.minusDays(7), "STUDY:Economy", "Economy", 60),
        )
        val (from, to) = WeeklyReports.weekOf(thu)
        assertEquals(150, WeeklyReports.studyMinutes(logs, from, to))
        assertEquals(2, WeeklyReports.studyDays(logs, from, to))
    }

    @Test
    fun habitsCountOnlyDaysSoFar() {
        val h = Habit(1, "Walk", HabitKind.values().first(), listOf(LocalTime.of(7, 0)), DayOfWeek.values().toSet(), true, LocalDate.of(2026, 1, 1))
        val (from, to) = WeeklyReports.weekOf(thu)
        val checks = listOf(HabitCheck(1, from, LocalTime.of(7, 0)), HabitCheck(1, thu, LocalTime.of(7, 0)))
        assertEquals(2 to 4, WeeklyReports.habits(listOf(h), checks, from, to, thu))
    }

    @Test
    fun moodAverageInTenths() {
        assertEquals(37, WeeklyReports.moodTenths(listOf(MoodEntry(thu, 4, 2), MoodEntry(thu, 3, 2), MoodEntry(thu, 4, 2))))
        assertNull(WeeklyReports.moodTenths(emptyList()))
    }
}
