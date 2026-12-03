package app.assistant.domain.engine.split

import app.assistant.domain.model.Paise
import java.time.LocalDate

/** A shared-expense group (a trip, a flat, a dinner). [members] always starts with [ME], the User. */
data class SplitGroup(val id: Long, val name: String, val members: List<String>, val createdOn: LocalDate, val closed: Boolean)

/** One expense. [shares] maps member to paise owed; empty means split equally between everyone. */
data class SplitExpense(
    val id: Long,
    val groupId: Long,
    val title: String,
    val payer: String,
    val amount: Paise,
    val on: LocalDate,
    val shares: Map<String, Long> = emptyMap(),
)

data class Transfer(val from: String, val to: String, val paise: Long)

/** Who paid what, who owes what, and the fewest payments that settle it. Rules only; nothing is paid from here. */
object SplitRules {
    const val ME = "@me"

    /** Equal split in whole paise; the leftover paise go to the first members so the total is exact. */
    fun sharesOf(e: SplitExpense, members: List<String>): Map<String, Long> {
        if (e.shares.isNotEmpty()) return e.shares
        if (members.isEmpty()) return emptyMap()
        val each = e.amount.value / members.size
        val extra = e.amount.value % members.size
        return members.mapIndexed { i, m -> m to each + if (i < extra) 1 else 0 }.toMap()
    }

    /** Positive: the member should get money back. Negative: the member owes. Sums to zero. */
    fun balances(group: SplitGroup, expenses: List<SplitExpense>): Map<String, Long> {
        val out = linkedMapOf<String, Long>()
        group.members.forEach { out[it] = 0 }
        expenses.filter { it.groupId == group.id }.forEach { e ->
            out[e.payer] = (out[e.payer] ?: 0) + e.amount.value
            sharesOf(e, group.members).forEach { (m, p) -> out[m] = (out[m] ?: 0) - p }
        }
        return out
    }

    /** Greedy settle-up: the biggest debtor pays the biggest creditor until everyone is square. */
    fun settle(balances: Map<String, Long>): List<Transfer> {
        val credit = balances.filterValues { it > 0 }.map { it.key to it.value }.toMutableList()
        val debt = balances.filterValues { it < 0 }.map { it.key to -it.value }.toMutableList()
        val out = mutableListOf<Transfer>()
        while (credit.isNotEmpty() && debt.isNotEmpty()) {
            credit.sortByDescending { it.second }
            debt.sortByDescending { it.second }
            val (c, cv) = credit[0]
            val (d, dv) = debt[0]
            val pay = minOf(cv, dv)
            out += Transfer(d, c, pay)
            if (cv == pay) credit.removeAt(0) else credit[0] = c to cv - pay
            if (dv == pay) debt.removeAt(0) else debt[0] = d to dv - pay
        }
        return out
    }

    fun total(group: SplitGroup, expenses: List<SplitExpense>): Long = expenses.filter { it.groupId == group.id }.sumOf { it.amount.value }

    /** The User's own share of everything (what the trip really cost them). */
    fun myShare(group: SplitGroup, expenses: List<SplitExpense>): Long =
        expenses.filter { it.groupId == group.id }.sumOf { sharesOf(it, group.members)[ME] ?: 0 }
}
