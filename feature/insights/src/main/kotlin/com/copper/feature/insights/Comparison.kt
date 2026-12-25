package com.copper.feature.insights

import com.copper.core.model.CategorySpend
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.spendingByCategory
import com.copper.core.model.totals
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The days a month is compared with: the 1st to [lastDay] of the month before. */
internal data class EarlierDays(val month: YearMonth, val lastDay: Int) {
    val wholeMonth: Boolean get() = lastDay == month.lengthOfMonth()
}

/** The whole month before, or only as many days of it as have begun when this month is still running. */
internal fun YearMonth.earlierDays(today: LocalDate): EarlierDays {
    val before = minusMonths(1)
    val days = if (this == YearMonth.from(today)) today.dayOfMonth else before.lengthOfMonth()
    return EarlierDays(before, minOf(days, before.lengthOfMonth()))
}

/** What was spent in the [days] a month is compared with. */
internal data class Comparison(val days: EarlierDays, val spent: Money, val byCategory: Map<Long?, Money>) {
    fun spentOn(categoryId: Long?): Money = byCategory[categoryId] ?: Money.ZERO
}

/** [before] is everything saved for the month before; null when that is nothing, as there's nothing to compare with. */
internal fun compare(before: List<Transaction>, days: EarlierDays, zone: ZoneId): Comparison? {
    if (before.isEmpty()) return null
    val end = days.month.atDay(days.lastDay).plusDays(1).atStartOfDay(zone).toInstant()
    val counted = before.filter { it.occurredAt < end }
    return Comparison(days, counted.totals().spent, counted.spendingByCategory().associate { it.categoryId to it.spent })
}

/** Adds the categories that had spending in the [comparison] but have none now, at ₹0, largest before first. */
internal fun List<CategorySpend>.withEarlier(comparison: Comparison?): List<CategorySpend> {
    val present = map { it.categoryId }.toSet()
    return this + comparison?.byCategory.orEmpty()
        .filterKeys { it !in present }
        .map { (category, _) -> CategorySpend(category, Money.ZERO) }
}
