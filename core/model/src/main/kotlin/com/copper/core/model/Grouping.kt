package com.copper.core.model

import java.time.LocalDate
import java.time.ZoneId

/** One day's transactions, newest first, with what was spent that day. */
data class DayGroup(val date: LocalDate, val transactions: List<Transaction>, val spent: Money)

/** Groups transactions by their day in [zone]; the newest day comes first. */
fun List<Transaction>.byDay(zone: ZoneId): List<DayGroup> =
    sortedWith(compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id })
        .groupBy { it.occurredAt.atZone(zone).toLocalDate() }
        .map { (date, items) -> DayGroup(date, items, items.totals().spent) }

/** Spending in one category; a null [categoryId] means not yet sorted. */
data class CategorySpend(val categoryId: Long?, val spent: Money)

/** Where the money went: spending per category, largest first. Credits, transfers and ignored are left out. */
fun List<Transaction>.spendingByCategory(): List<CategorySpend> =
    filter { it.direction == Direction.DEBIT && it.countsInTotals }
        .groupBy { it.categoryId }
        .map { (category, items) -> CategorySpend(category, items.totals().spent) }
        .sortedWith(compareByDescending<CategorySpend> { it.spent }.thenBy { it.categoryId ?: Long.MAX_VALUE })
