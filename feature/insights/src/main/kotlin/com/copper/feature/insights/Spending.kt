package com.copper.feature.insights

import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import com.copper.core.model.totals
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** What the screen adds up: one calendar month, three of them, or one calendar year. */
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

    /** [last] and the two months before it. */
    data class ThreeMonths(val last: YearMonth) : SpendingPeriod {
        override val first: LocalDate get() = last.minusMonths(2).atDay(1)
        override val endExclusive: LocalDate get() = last.plusMonths(1).atDay(1)
        override fun previous() = ThreeMonths(last.minusMonths(3))
        override fun next() = ThreeMonths(last.plusMonths(3))
    }

    data class Year(val year: Int) : SpendingPeriod {
        override val first: LocalDate get() = LocalDate.of(year, 1, 1)
        override val endExclusive: LocalDate get() = LocalDate.of(year + 1, 1, 1)
        override fun previous() = Year(year - 1)
        override fun next() = Year(year + 1)
    }

    /** Whether the next period has begun; there's nothing to see before that. */
    fun hasNext(thisMonth: YearMonth): Boolean = endExclusive <= thisMonth.atDay(1)

    /** The next period, but never one that ends after [thisMonth] or its year. */
    fun nextUpTo(thisMonth: YearMonth): SpendingPeriod = when {
        !hasNext(thisMonth) -> this
        this is ThreeMonths -> ThreeMonths(minOf(next().last, thisMonth))
        else -> next()
    }

    /** The year this belongs to: for three months, the year they end in. */
    fun toYear(): Year = Year(endExclusive.minusDays(1).year)

    /** The latest month of this period that has begun. */
    fun toMonth(thisMonth: YearMonth): Month = when (this) {
        is Month -> this
        is ThreeMonths -> Month(last)
        is Year -> Month(minOf(YearMonth.of(year, 12), thisMonth))
    }
}

/** What you tapped to see its payments. */
internal sealed interface Chosen

/** A null [categoryId] is "Not sorted yet". */
internal data class ChosenCategory(val categoryId: Long?) : Chosen

/** A shop or person: [key] finds its payments in every spelling, [name] is shown. */
internal data class ChosenPayee(val key: String, val name: String) : Chosen

internal data class MonthSpend(val month: YearMonth, val spent: Money)

/** What was spent on the [chosen] category or payee. Money received, own transfers and ignored entries are left out. */
internal fun List<Transaction>.spentOn(chosen: Chosen): List<Transaction> =
    filter {
        it.direction == Direction.DEBIT && it.countsInTotals && when (chosen) {
            is ChosenCategory -> it.categoryId == chosen.categoryId
            is ChosenPayee -> Sorting.payeeKey(it.merchant) == chosen.key
        }
    }

/** What was spent in each month of [year], January first, up to [thisMonth] or the last month with an entry. */
internal fun List<Transaction>.spentByMonth(year: Int, thisMonth: YearMonth, zone: ZoneId): List<MonthSpend> {
    val byMonth = groupBy { YearMonth.from(it.occurredAt.atZone(zone)) }.filterKeys { it.year == year }
    val last = if (year < thisMonth.year) 12 else maxOf(thisMonth.monthValue, byMonth.keys.maxOfOrNull { it.monthValue } ?: 1)
    return spentIn((1..last).map { YearMonth.of(year, it) }, zone)
}

/** What was spent in each of [months], in that order, empty ones included. */
internal fun List<Transaction>.spentIn(months: List<YearMonth>, zone: ZoneId): List<MonthSpend> {
    val byMonth = groupBy { YearMonth.from(it.occurredAt.atZone(zone)) }
    return months.map { MonthSpend(it, byMonth[it].orEmpty().totals().spent) }
}

/** [part] as a whole-number share of [total], rounded to the nearest; 0 when nothing was spent. */
internal fun percentOf(part: Money, total: Money): Int =
    if (total <= Money.ZERO) 0 else Math.round(part.paise * 100.0 / total.paise).toInt()
