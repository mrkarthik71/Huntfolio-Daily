package app.assistant.domain.engine.split

import app.assistant.domain.model.Paise
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SplitRulesTest {
    private val day = LocalDate.of(2026, 12, 3)
    private val g = SplitGroup(1, "Goa", listOf(SplitRules.ME, "Ravi", "Priya"), day, closed = false)

    @Test
    fun equalSplitIsExactToThePaisa() {
        val e = SplitExpense(1, 1, "Dinner", SplitRules.ME, Paise(100), day)
        val shares = SplitRules.sharesOf(e, g.members)
        assertEquals(100L, shares.values.sum())
        assertEquals(34L, shares[SplitRules.ME])
    }

    @Test
    fun balancesAndSettleUp() {
        val expenses = listOf(
            SplitExpense(1, 1, "Hotel", SplitRules.ME, Paise(900_000), day),
            SplitExpense(2, 1, "Cab", "Ravi", Paise(300_000), day),
        )
        val b = SplitRules.balances(g, expenses)
        assertEquals(500_000L, b[SplitRules.ME])
        assertEquals(-100_000L, b["Ravi"])
        assertEquals(-400_000L, b["Priya"])
        assertEquals(0L, b.values.sum())
        val t = SplitRules.settle(b)
        assertEquals(listOf(Transfer("Priya", SplitRules.ME, 400_000), Transfer("Ravi", SplitRules.ME, 100_000)), t)
        assertEquals(400_000L, SplitRules.myShare(g, expenses))
    }

    @Test
    fun customSharesOnlyChargeThoseIncluded() {
        val e = SplitExpense(1, 1, "Drinks", "Ravi", Paise(60_000), day, mapOf("Ravi" to 30_000L, "Priya" to 30_000L))
        val b = SplitRules.balances(g, listOf(e))
        assertEquals(0L, b[SplitRules.ME])
        assertEquals(30_000L, b["Ravi"])
    }
}
