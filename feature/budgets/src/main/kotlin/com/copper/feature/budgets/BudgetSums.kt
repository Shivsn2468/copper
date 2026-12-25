package com.copper.feature.budgets

import com.copper.core.model.Budget
import com.copper.core.model.BudgetAlert
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.totals
import java.time.YearMonth
import java.time.ZoneId

/** The shares of a budget, in percent, at which Copper alerts. */
internal val THRESHOLDS = listOf(80, 100)

/** How one budget stands in one month. */
internal data class BudgetStatus(
    val categoryId: Long,
    val limit: Money,
    val rollover: Boolean,
    /** Left over from the month before; zero unless carrying over is on. */
    val carried: Money,
    val spent: Money,
) {
    /** What may be spent this month: the limit plus what was carried over. */
    val available: Money get() = limit + carried

    /** Below zero once the budget is over. */
    val left: Money get() = available - spent

    val isOver: Boolean get() = left < Money.ZERO

    /** The share used, for the bar and for sorting; above 1 once the budget is over. */
    val used: Float get() = (spent.paise.toDouble() / available.paise).toFloat()

    /** The alerts this much spending calls for. Whole paise, so exactly 80% counts and a paisa less doesn't. */
    fun alerts(): List<BudgetAlert> =
        THRESHOLDS.filter { spent.paise * 100 >= available.paise * it }.map { BudgetAlert(categoryId, it) }
}

/** The earliest month whose payments are needed to work out [month]: further back only when money carries over. */
internal fun List<Budget>.firstMonthNeeded(month: YearMonth): YearMonth =
    filter { it.rollover && it.from < month }.minOfOrNull { it.from } ?: month

/**
 * Every budget that holds in [month]. [items] are the payments from [firstMonthNeeded] to the end of
 * [month]. Spending is counted as on Home: money received, own transfers and ignored entries are left out.
 */
internal fun budgetStatuses(budgets: List<Budget>, items: List<Transaction>, month: YearMonth, zone: ZoneId): List<BudgetStatus> {
    val byMonth = items.filter { it.direction == Direction.DEBIT }.groupBy { YearMonth.from(it.occurredAt.atZone(zone)) }

    fun spent(categoryId: Long, during: YearMonth): Money =
        byMonth[during].orEmpty().filter { categoryId == Budget.OVERALL || it.categoryId == categoryId }.totals().spent

    return budgets.groupBy { it.categoryId }.mapNotNull { (categoryId, limits) ->
        fun holding(during: YearMonth): Budget? = limits.filter { it.from <= during }.maxByOrNull { it.from }

        val now = holding(month) ?: return@mapNotNull null
        var carried = Money.ZERO
        var past = limits.firstMonthNeeded(month)
        while (past < month) {
            val then = holding(past)
            // Carried only if it was on in the month with money left and still is in the next one.
            carried = if (then?.rollover == true && holding(past.plusMonths(1))?.rollover == true) {
                maxOf(Money.ZERO, then.limit + carried - spent(categoryId, past))
            } else {
                Money.ZERO
            }
            past = past.plusMonths(1)
        }
        BudgetStatus(categoryId, now.limit, now.rollover, carried, spent(categoryId, month))
    }
}
