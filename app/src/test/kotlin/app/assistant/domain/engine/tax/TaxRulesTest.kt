package app.assistant.domain.engine.tax

import app.assistant.domain.model.Paise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TaxRulesTest {
    @Test
    fun financialYearStartsInApril() {
        assertEquals(2026, TaxRules.fyOf(LocalDate.of(2026, 4, 1)))
        assertEquals(2025, TaxRules.fyOf(LocalDate.of(2026, 3, 31)))
        assertEquals(2026, TaxRules.fyOf(LocalDate.of(2026, 12, 3)))
    }

    @Test
    fun sectionsAreCappedAtTheirLimit() {
        val e = listOf(
            TaxEntry(1, 2026, TaxSection.C80, "PPF", Paise(100_000_00), LocalDate.of(2026, 5, 1)),
            TaxEntry(2, 2026, TaxSection.C80, "ELSS", Paise(80_000_00), LocalDate.of(2026, 9, 1)),
            TaxEntry(3, 2026, TaxSection.D80_SELF, "Health", Paise(20_000_00), LocalDate.of(2026, 6, 1)),
            TaxEntry(4, 2025, TaxSection.C80, "Old year", Paise(50_000_00), LocalDate.of(2025, 6, 1)),
        )
        val c = TaxRules.use(e, 2026).first { it.section == TaxSection.C80 }
        assertEquals(180_000_00L, c.used)
        assertEquals(0L, c.left)
        assertEquals(170_000_00L, TaxRules.totalDeduction(e, 2026))
    }

    @Test
    fun upcomingDatesAndAlerts() {
        val today = LocalDate.of(2026, 12, 3)
        val next = TaxRules.upcoming(today, 2)
        assertEquals(listOf(TaxDateKind.ADVANCE_3, TaxDateKind.ITR_BELATED), next.map { it.kind })
        assertEquals(LocalDate.of(2026, 12, 15), next.first().on)
        // The belated-return date for FY 2025-26 is 31 Dec 2026.
        assertEquals(LocalDate.of(2026, 12, 31), next[1].on)
        val alerts = TaxRules.alerts(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 9))
        assertEquals(listOf("tax:ADVANCE_3:2026-12-15:7"), alerts.map { it.first })
        assertEquals(TaxDateKind.ADVANCE_3, TaxRules.parseRef(alerts.first().first)!!.kind)
        assertNull(TaxRules.parseRef("tax:ADVANCE_3:2026-12-16:0"))
    }
}
