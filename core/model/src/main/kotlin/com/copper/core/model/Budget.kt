package com.copper.core.model

import java.time.YearMonth

/**
 * A monthly limit that holds from month [from] until a later [Budget] of the same category takes
 * over. Keeping the month means that changing a limit never rewrites earlier months.
 */
data class Budget(
    /** A spending category, or [OVERALL] for everything spent in the month. */
    val categoryId: Long,
    val from: YearMonth,
    val limit: Money,
    /** Whether what is left at the end of a month is added to the next one. */
    val rollover: Boolean = false,
) {
    init {
        require(limit > Money.ZERO) { "A limit must be more than zero" }
    }

    companion object {
        /** Stands for all spending together. Real category ids start at 1. */
        const val OVERALL = 0L
    }
}

/** One threshold ([percent], such as 80) reached by one category's budget. */
data class BudgetAlert(val categoryId: Long, val percent: Int)
