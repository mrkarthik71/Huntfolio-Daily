package app.assistant.domain.engine.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class StudyPlannerTest {
    private val start = LocalDate.of(2026, 12, 7) // a Monday

    private fun plan(
        days: Long = 200,
        minutes: Int = 360,
        review: DayOfWeek? = DayOfWeek.SUNDAY,
        daily: String = "Newspaper",
        subjects: List<StudySubject> = listOf(StudySubject("Polity", 3), StudySubject("History", 2), StudySubject("Geography", 1)),
    ) = StudyPlan(1, "UPSC", ExamKind.UPSC, start, start.plusDays(days), minutes, subjects, daily, 60, review)

    @Test
    fun phasesFollowTheExamDate() {
        val p = plan()
        assertEquals(StudyPhase.LEARN, StudyPlanner.phaseOf(p, start))
        assertEquals(StudyPhase.REVISE, StudyPlanner.phaseOf(p, start.plusDays(140)))
        assertEquals(StudyPhase.MOCK, StudyPlanner.phaseOf(p, start.plusDays(190)))
        assertNull(StudyPlanner.phaseOf(p, start.plusDays(200)))
        assertNull(StudyPlanner.phaseOf(p, start.minusDays(1)))
    }

    @Test
    fun everyDayAddsUpToTheDailyHours() {
        val p = plan()
        StudyPlanner.days(p, start, 200).forEach { d -> assertEquals(d.date.toString(), 360, d.minutes) }
    }

    @Test
    fun dailySlotComesFirstAndSundayIsReview() {
        val p = plan()
        val mon = StudyPlanner.day(p, start)
        assertEquals(SlotKind.DAILY, mon.slots.first().kind)
        assertEquals(2, mon.slots.count { it.kind == SlotKind.STUDY })
        val sun = StudyPlanner.day(p, start.plusDays(6))
        assertEquals(listOf(SlotKind.DAILY, SlotKind.WEEKLY_REVIEW), sun.slots.map { it.kind })
    }

    @Test
    fun heavierSubjectsGetMoreTime() {
        val weeks = StudyPlanner.weeks(plan(review = null)).take(10)
        val total = weeks.flatMap { it.bySubject }.groupBy { it.first }.mapValues { e -> e.value.sumOf { it.second } }
        assertTrue(total.toString(), total.getValue("Polity") > total.getValue("History"))
        assertTrue(total.toString(), total.getValue("History") > total.getValue("Geography"))
    }

    @Test
    fun rotationSpreadsSubjects() {
        val r = StudyPlanner.rotation(listOf(StudySubject("A", 2), StudySubject("B", 1), StudySubject("C", 1)))
        assertEquals(4, r.size)
        assertEquals(2, r.count { it == "A" })
        r.zipWithNext().forEach { (a, b) -> assertTrue(r.toString(), a != b) }
    }

    @Test
    fun mockPhaseAlternatesMockTests() {
        val p = plan(days = 40, minutes = 240, daily = "")
        val mocks = StudyPlanner.days(p, start, 40).filter { it.phase == StudyPhase.MOCK }
        assertTrue(mocks.isNotEmpty())
        assertEquals(SlotKind.MOCK, mocks[0].slots.first().kind)
        assertEquals(SlotKind.REVISE, mocks[1].slots.first().kind)
    }

    @Test
    fun progressCountsDoneMinutesAndStreak() {
        val p = plan(review = null)
        val today = start.plusDays(2)
        val logs = listOf(
            StudyLogEntry(start, "STUDY:Polity", "Polity", 100),
            StudyLogEntry(start.plusDays(1), "STUDY:History", "History", 100),
            StudyLogEntry(today, "STUDY:Polity", "Polity", 50),
        )
        val pr = StudyPlanner.progress(p, logs, today)
        assertEquals(3, pr.streak)
        assertEquals(250, pr.doneToDate)
        assertEquals(3 * 360, pr.plannedToDate)
        assertEquals(150, pr.subjects.first { it.name == "Polity" }.doneMinutes)
        assertEquals(198, pr.daysLeft)
    }

    @Test
    fun streakBreaksOnAMissedDay() {
        val p = plan()
        val today = start.plusDays(5)
        val logs = listOf(StudyLogEntry(start, "x", null, 30), StudyLogEntry(today.minusDays(1), "x", null, 30))
        assertEquals(1, StudyPlanner.progress(p, logs, today).streak)
    }
}
