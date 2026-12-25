package com.copper.feature.insights

import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.totals
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** What the screen adds up: one calendar month or one calendar year. */
internal sealed interface SpendingPeriod {
    val first: LocalDate
    val endExclusive: LocalDate
    fun previous(): SpendingPeriod
    fun next(): SpendingPeriod

    data class Month(val month: YearMonth) : SpendingPeriod {
        override val first: LocalDate get() = month.atDay(1)
        override val endExclusive: LocalDate get() = month.plusMonths(1).atDay(1)
        override fun previous() = Month(month.minusMonths(1))
        override fun next() = Month(month.plusMonths(1))
    }

    data class Year(val year: Int) : SpendingPeriod {
        override val first: LocalDate get() = LocalDate.of(year, 1, 1)
        override val endExclusive: LocalDate get() = LocalDate.of(year + 1, 1, 1)
        override fun previous() = Year(year - 1)
        override fun next() = Year(year + 1)
    }

    /** Whether the next period has begun; there's nothing to see before that. */
    fun hasNext(thisMonth: YearMonth): Boolean = endExclusive <= thisMonth.atDay(1)

    /** The year this belongs to. */
    fun toYear(): Year = Year(first.year)

    /** The latest month of this period that has begun. */
    fun toMonth(thisMonth: YearMonth): Month = when (this) {
        is Month -> this
        is Year -> Month(minOf(YearMonth.of(year, 12), thisMonth))
    }
}

/** A category you tapped; a null [categoryId] is "Not sorted yet". */
internal data class ChosenCategory(val categoryId: Long?)

internal data class MonthSpend(val month: YearMonth, val spent: Money)

/** What was spent in the [chosen] category. Money received, own transfers and ignored entries are left out. */
internal fun List<Transaction>.spentOn(chosen: ChosenCategory): List<Transaction> =
    filter { it.direction == Direction.DEBIT && it.countsInTotals && it.categoryId == chosen.categoryId }

/** What was spent in each month of [year], January first, up to [thisMonth] or the last month with an entry. */
internal fun List<Transaction>.spentByMonth(year: Int, thisMonth: YearMonth, zone: ZoneId): List<MonthSpend> {
    val byMonth = groupBy { YearMonth.from(it.occurredAt.atZone(zone)) }.filterKeys { it.year == year }
    val last = if (year < thisMonth.year) 12 else maxOf(thisMonth.monthValue, byMonth.keys.maxOfOrNull { it.monthValue } ?: 1)
    return (1..last).map { number ->
        val month = YearMonth.of(year, number)
        MonthSpend(month, byMonth[month].orEmpty().totals().spent)
    }
}

/** [part] as a whole-number share of [total], rounded to the nearest; 0 when nothing was spent. */
internal fun percentOf(part: Money, total: Money): Int =
    if (total <= Money.ZERO) 0 else Math.round(part.paise * 100.0 / total.paise).toInt()
