package com.copper.feature.widget

import com.copper.core.model.Account
import com.copper.core.model.Category
import com.copper.core.model.CategoryKind
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.cashAccountId
import com.copper.core.model.totals
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the widget shows: cash spent today and the category buttons, most used first. */
internal data class CashSummary(val spentToday: Money, val chips: List<Category>)

internal object CashSummaries {
    /** Two rows of two buttons fit a 4×2 widget. */
    const val CHIP_COUNT = 4

    /** How far back "most used" looks. */
    const val LOOKBACK_DAYS = 60L

    /** Used until you have enough cash history of your own. */
    val STARTERS = listOf(DefaultCategory.FOOD, DefaultCategory.GROCERIES, DefaultCategory.TRANSPORT, DefaultCategory.SHOPPING)

    /** The first moment the widget needs to read from, for [today]. */
    fun lookbackStart(today: LocalDate, zone: ZoneId): Instant =
        today.minusDays(LOOKBACK_DAYS - 1).atStartOfDay(zone).toInstant()

    /** The end of [today]: the first moment of tomorrow. */
    fun endOfDay(today: LocalDate, zone: ZoneId): Instant = today.plusDays(1).atStartOfDay(zone).toInstant()

    /** Your Cash account's id, found by its fixed key. */
    fun cashAccountId(accounts: List<Account>): Long = accounts.cashAccountId()

    /**
     * [transactions] are those from [lookbackStart] to [endOfDay]; [categories] are the active ones.
     * Only spending from [cashAccountId] counts; transfers and ignored entries never do.
     */
    fun summarise(
        transactions: List<Transaction>,
        categories: List<Category>,
        today: LocalDate,
        zone: ZoneId,
        cashAccountId: Long,
    ): CashSummary {
        val cashSpends = transactions.filter {
            it.accountId == cashAccountId && it.direction == Direction.DEBIT && it.countsInTotals
        }
        val spentToday = cashSpends.filter { it.occurredAt.atZone(zone).toLocalDate() == today }.totals().spent
        return CashSummary(spentToday, topCategories(cashSpends, categories))
    }

    /**
     * Most used first (by how often, not how much); a tie goes to the one used last. Gaps are
     * filled with [STARTERS], then the other spending categories in their usual order.
     */
    private fun topCategories(cashSpends: List<Transaction>, categories: List<Category>): List<Category> {
        val spending = categories.filter { it.kind == CategoryKind.SPENDING && !it.archived }
        val byId = spending.associateBy { it.id }

        val used = cashSpends
            .filter { it.categoryId != null && it.categoryId in byId }
            .groupBy { it.categoryId!! }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<Long, List<Transaction>>> { it.value.size }
                    .thenByDescending { entry -> entry.value.maxOf { it.occurredAt } }
                    .thenBy { it.key },
            )
            .map { byId.getValue(it.key) }

        val starters = STARTERS.mapNotNull { byId[it.id] }
        return (used + starters + spending.sortedBy { it.id }).distinctBy { it.id }.take(CHIP_COUNT)
    }
}
