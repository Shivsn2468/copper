package com.copper.feature.bills

import com.copper.core.model.Bill
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Repeats
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Payments to one name that look like a subscription or bill, waiting for your yes or no. */
internal data class Suggestion(
    /** [Sorting.payeeKey] of the name. */
    val key: String,
    /** The name as the newest payment shows it. */
    val name: String,
    val amount: Money,
    val repeats: Repeats,
    val dueDay: Int,
    val payments: Int,
    val latest: Transaction,
    val latestOn: LocalDate,
)

/** Within 20% of the [usual] amount, so a small price change is still the same bill. */
internal fun Money.isSimilarTo(usual: Money): Boolean = Math.abs(paise - usual.paise) * 5 <= usual.paise

/**
 * Finds payments that repeat (D-096). Plain logic with no Android in it, so it is tested.
 *
 * - The same name, similar amounts, and every gap a month (26 to 35 days) or a year (350 to 380).
 * - Two payments are enough when that is all you ever paid them; three in everyday categories.
 * - A name you also pay at other times needs three payments of exactly one amount.
 * - A repeat that has stopped isn't suggested.
 */
internal object RepeatFinder {
    private val GAPS = mapOf(Repeats.MONTHLY to 26L..35L, Repeats.YEARLY to 350L..380L)

    /** How long after the next payment was expected a repeat still counts as going on. */
    private const val LATE_DAYS = 10

    /** Where visiting the same place twice, a month apart, is most likely chance. */
    private val EVERYDAY = setOf(
        DefaultCategory.FOOD,
        DefaultCategory.GROCERIES,
        DefaultCategory.TRANSPORT,
        DefaultCategory.FUEL,
        DefaultCategory.SHOPPING,
    ).map { it.id }.toSet()

    private class Paid(val transaction: Transaction, val on: LocalDate) {
        val amount get() = transaction.amount
    }

    /** [dismissed] holds payee keys. A repeat already covered by one of your [bills] isn't suggested again. */
    fun find(all: List<Transaction>, bills: List<Bill>, dismissed: Set<String>, today: LocalDate, zone: ZoneId): List<Suggestion> =
        all.filter { it.direction == Direction.DEBIT && it.countsInTotals }
            .groupBy { Sorting.payeeKey(it.merchant) }
            .flatMap { (key, items) ->
                if (key == null || key in dismissed) return@flatMap emptyList()
                val paid = items.map { Paid(it, it.occurredAt.atZone(zone).toLocalDate()) }
                    .filter { !it.on.isAfter(today) }
                    .sortedBy { it.transaction.occurredAt }
                repeatsOf(key, paid, today)
            }
            .filterNot { found -> bills.any { it.covers(found) } }
            .sortedWith(compareByDescending<Suggestion> { it.amount }.thenBy { it.key })

    private fun Bill.covers(found: Suggestion): Boolean =
        Sorting.payeeKey(payee) == found.key && (amountChanges || amount?.let(found.amount::isSimilarTo) == true)

    private fun repeatsOf(key: String, paid: List<Paid>, today: LocalDate): List<Suggestion> {
        val needed = if (paid.lastOrNull()?.transaction?.categoryId in EVERYDAY) 3 else 2
        val everything = suggestion(key, paid, today)
        if (everything != null && everything.payments == paid.size && paid.size >= needed) return listOf(everything)
        // This name is paid at other times too, so only an exact amount tells the bill from the rest.
        return paid.groupBy { it.amount }.values.mapNotNull { same -> suggestion(key, same, today)?.takeIf { it.payments >= 3 } }
    }

    /** The unbroken run of regular payments that ends with the newest one, if it is still going on. */
    private fun suggestion(key: String, paid: List<Paid>, today: LocalDate): Suggestion? {
        if (paid.size < 2) return null
        val repeats = repeatsWith(paid[paid.size - 2], paid.last()) ?: return null
        var run = paid.takeLast(1)
        for (earlier in paid.dropLast(1).asReversed()) {
            val longer = listOf(earlier) + run
            if (repeatsWith(earlier, run.first()) != repeats || !areSimilar(longer)) break
            run = longer
        }
        val latest = run.last()
        val stopped = today.isAfter(latest.on.plusDays(GAPS.getValue(repeats).last + LATE_DAYS))
        if (run.size < 2 || stopped) return null
        return Suggestion(
            key = key,
            name = latest.transaction.merchant.orEmpty().trim(),
            amount = latest.amount,
            repeats = repeats,
            dueDay = dueDay(run),
            payments = run.size,
            latest = latest.transaction,
            latestOn = latest.on,
        )
    }

    private fun repeatsWith(one: Paid, next: Paid): Repeats? {
        val days = ChronoUnit.DAYS.between(one.on, next.on)
        return GAPS.entries.firstOrNull { (_, gap) -> days in gap }?.key
    }

    private fun areSimilar(run: List<Paid>): Boolean {
        val usual = run.map { it.amount }.sorted()[run.size / 2]
        return run.all { it.amount.isSimilarTo(usual) }
    }

    /** The newest payment's day; if that was the last day of a short month, the later day it stands for. */
    private fun dueDay(run: List<Paid>): Int {
        val latest = run.last().on
        if (latest.dayOfMonth < latest.lengthOfMonth()) return latest.dayOfMonth
        return run.map { it.on }.filter { it.dayOfMonth == it.lengthOfMonth() }.maxOf { it.dayOfMonth }
    }
}
