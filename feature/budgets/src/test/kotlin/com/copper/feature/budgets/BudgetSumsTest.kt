package com.copper.feature.budgets

import com.copper.core.model.Budget
import com.copper.core.model.Direction
import com.copper.core.model.Loan
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class BudgetSumsTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val october = YearMonth.of(2026, 10)
    private val november = YearMonth.of(2026, 11)
    private val december = YearMonth.of(2026, 12)

    private fun paid(rupees: Long, category: Long? = 1, at: String = "2026-12-10T06:00:00Z") = Transaction(
        amount = Money(rupees * 100),
        direction = Direction.DEBIT,
        accountId = 1,
        categoryId = category,
        occurredAt = Instant.parse(at),
    )

    private fun budget(rupees: Long, category: Long = 1, from: YearMonth = december, rollover: Boolean = false) =
        Budget(category, from, Money(rupees * 100), rollover)

    private fun status(budgets: List<Budget>, items: List<Transaction>, month: YearMonth = december) =
        budgetStatuses(budgets, items, month, ist).single()

    @Test
    fun `a category counts its own spending, and all spending counts everything, unsorted too`() {
        val items = listOf(paid(100), paid(50, category = 2), paid(25, category = null))
        val (food, overall) = budgetStatuses(listOf(budget(500), budget(1_000, Budget.OVERALL)), items, december, ist)
        assertEquals(Money(100_00), food.spent)
        assertEquals(Money(400_00), food.left)
        assertEquals(Money(175_00), overall.spent)
    }

    @Test
    fun `money received, own transfers and ignored entries don't use up a budget`() {
        val items = listOf(
            paid(100),
            paid(10).copy(direction = Direction.CREDIT),
            paid(20).copy(isTransfer = true),
            paid(30).copy(isIgnored = true),
        )
        listOf(1L, Budget.OVERALL).forEach { assertEquals(Money(100_00), status(listOf(budget(500, it)), items).spent) }
    }

    @Test
    fun `money lent doesn't use up a budget, and of a split bill only your share does`() {
        val items = listOf(paid(500).copy(loan = Loan(Money(500_00), "Asha")), paid(400).copy(loan = Loan(Money(300_00), "Asha, Ravi")))
        listOf(1L, Budget.OVERALL).forEach { assertEquals(Money(100_00), status(listOf(budget(500, it)), items).spent) }
    }

    @Test
    fun `a month runs from the 1st to its last day in India`() {
        val items = listOf(
            paid(1, at = "2026-11-30T18:29:59Z"), // 30 Nov, 23:59:59
            paid(10, at = "2026-11-30T18:30:00Z"), // 1 Dec, 00:00
            paid(100, at = "2026-12-31T18:29:59Z"), // 31 Dec, 23:59:59
            paid(1_000, at = "2026-12-31T18:30:00Z"), // 1 Jan, 00:00
        )
        assertEquals(Money(110_00), status(listOf(budget(500, from = october)), items).spent)
    }

    @Test
    fun `80 and 100 percent are reached exactly there, not a paisa before`() {
        fun percents(paise: Long) =
            BudgetStatus(1, Money(1_000_00), false, Money.ZERO, Money(paise)).alerts().map { it.percent }
        assertEquals(emptyList<Int>(), percents(799_99))
        assertEquals(listOf(80), percents(800_00))
        assertEquals(listOf(80), percents(999_99))
        assertEquals(listOf(80, 100), percents(1_000_00))
    }

    @Test
    fun `a budget is over only above its limit`() {
        val full = BudgetStatus(1, Money(1_000_00), false, Money.ZERO, Money(1_000_00))
        assertFalse(full.isOver)
        val over = full.copy(spent = Money(1_000_01))
        assertTrue(over.isOver)
        assertEquals(Money(-1), over.left)
    }

    @Test
    fun `a limit holds in later months, and a new one leaves earlier months alone`() {
        val limits = listOf(budget(100, from = october), budget(300, from = december))
        assertEquals(Money(100_00), status(limits, emptyList(), november).limit)
        assertEquals(Money(300_00), status(limits, emptyList(), december).limit)
        assertTrue(budgetStatuses(limits, emptyList(), october.minusMonths(1), ist).isEmpty())
    }

    @Test
    fun `unspent money stays behind unless carrying over is on`() {
        val spent = listOf(paid(300, at = "2026-11-10T06:00:00Z"))
        assertEquals(Money.ZERO, status(listOf(budget(1_000, from = november)), spent).carried)
        val on = status(listOf(budget(1_000, from = november, rollover = true)), spent)
        assertEquals(Money(700_00), on.carried)
        assertEquals(Money(1_700_00), on.available)
    }

    @Test
    fun `leftovers add up over months, and overspending is never carried`() {
        val limits = listOf(budget(1_000, from = october, rollover = true))
        val october600 = paid(600, at = "2026-10-10T06:00:00Z")
        // October leaves 400, November may spend 1,400 and leaves 200.
        val november1200 = paid(1_200, at = "2026-11-10T06:00:00Z")
        assertEquals(Money(200_00), status(limits, listOf(october600, november1200)).carried)
        val november5000 = paid(5_000, at = "2026-11-10T06:00:00Z")
        assertEquals(Money.ZERO, status(limits, listOf(october600, november5000)).carried)
    }

    @Test
    fun `leftovers use the limit of their own month`() {
        val limits = listOf(budget(500, from = november, rollover = true), budget(2_000, from = december, rollover = true))
        val status = status(limits, listOf(paid(100, at = "2026-11-10T06:00:00Z")))
        assertEquals(Money(400_00), status.carried)
        assertEquals(Money(2_400_00), status.available)
    }

    @Test
    fun `carrying over starts with the month it was switched on in, and stops when switched off`() {
        val switchedOn = listOf(budget(500, from = november), budget(500, from = december, rollover = true))
        assertEquals(Money.ZERO, status(switchedOn, emptyList()).carried)
        assertEquals(Money(500_00), status(switchedOn, emptyList(), december.plusMonths(1)).carried)
        val switchedOff = listOf(budget(500, from = november, rollover = true), budget(500, from = december))
        assertEquals(Money.ZERO, status(switchedOff, emptyList()).carried)
    }

    @Test
    fun `earlier months are read only when money carries over`() {
        assertEquals(december, listOf(budget(1, from = october)).firstMonthNeeded(december))
        assertEquals(november, listOf(budget(1, from = october), budget(1, 2, november, true)).firstMonthNeeded(december))
        assertEquals(december, emptyList<Budget>().firstMonthNeeded(december))
    }
}
