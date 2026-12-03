package app.assistant.domain.engine.assist

import app.assistant.domain.model.EnergyTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class NextActionTest {
    private val today = LocalDate.of(2026, 12, 4)
    private fun t(id: Long, p: Int, min: Int?, due: LocalDate? = null, planned: LocalDate? = today, energy: EnergyTag = EnergyTag.LIGHT_ADMIN) =
        NextCandidate(id, "t$id", min, p, energy, due, planned)

    @Test
    fun overdueBeatsPriority() {
        val a = NextActionRules.pick(listOf(t(1, 1, 60), t(2, 4, 20, due = today.minusDays(1))), today, null, lowEnergy = false)!!
        assertEquals(2L, a.task.id)
        assertEquals(NextReason.OVERDUE, a.reason)
    }

    @Test
    fun whatFitsBeforeTheNextMeetingWins() {
        val a = NextActionRules.pick(listOf(t(1, 2, 90), t(2, 2, 30)), today, freeMinutes = 40, lowEnergy = false)!!
        assertEquals(2L, a.task.id)
        assertEquals(NextReason.FITS_BEFORE_NEXT, a.reason)
    }

    @Test
    fun aQuickWinInAShortGap() {
        val a = NextActionRules.pick(listOf(t(1, 2, 45), t(2, 3, 10)), today, freeMinutes = 20, lowEnergy = false)!!
        assertEquals(2L, a.task.id)
        assertEquals(NextReason.QUICK_WIN, a.reason)
    }

    @Test
    fun deepWorkWaitsWhenTired() {
        val list = listOf(t(1, 1, 60, energy = EnergyTag.DEEP_WORK), t(2, 3, 30))
        assertEquals(1L, NextActionRules.pick(list, today, null, lowEnergy = false)!!.task.id)
        assertEquals(2L, NextActionRules.pick(list, today, null, lowEnergy = true)!!.task.id)
    }

    @Test
    fun skippedAndFutureTasksAreLeftOut() {
        val list = listOf(t(1, 1, 30), t(2, 1, 30, planned = today.plusDays(3)))
        assertNull(NextActionRules.pick(list, today, null, false, skip = setOf(1L)))
    }
}
