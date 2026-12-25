package com.copper.feature.bills

import com.copper.core.model.Bill
import com.copper.core.model.BillMonth
import com.copper.core.model.Direction
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import com.copper.core.model.status
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** [transaction] pays [bill] for the due date in [month]. */
internal data class Match(val bill: Bill, val month: YearMonth, val transaction: Transaction)

/** A payment you said wasn't for this bill. */
internal typealias Rejected = Set<Pair<Long, Long>>

/** Decides which payment settles which bill. Plain logic with no Android in it, so it is tested. */
internal class BillMatching(
    private val bills: List<Bill>,
    private val months: List<BillMonth>,
    private val rejected: Rejected,
    transactions: List<Transaction>,
    private val today: LocalDate,
    private val zone: ZoneId,
) {
    /** One payment settles one bill, once. */
    private val used = months.mapNotNull { it.transactionId }.toSet()
    private val free = transactions.filter { canPay(it) && it.id !in used }

    /**
     * Payments that settle an unpaid bill: the same name, a similar amount, and a date that belongs to
     * the due date now or the one before. The closest amount wins, then the day nearest the due date.
     */
    fun matches(): List<Match> {
        val possible = bills.flatMap { bill ->
            openMonths(bill).flatMap { month ->
                candidates(bill, month).filter { fits(bill, it) }.map { Match(bill, month, it) }
            }
        }.sortedWith(compareBy({ it.difference() }, { it.daysAway() }, { it.transaction.id }))
        val paid = mutableSetOf<Pair<Long, YearMonth>>()
        val spent = mutableSetOf<Long>()
        return possible.filter { match ->
            val slot = match.bill.id to match.month
            if (slot in paid || match.transaction.id in spent) return@filter false
            paid += slot
            spent += match.transaction.id
            true
        }
    }

    /**
     * The right name at the right time but a very different amount: Copper asks instead of deciding.
     * With several such payments it doesn't ask, because this is a name you pay for other things too.
     */
    fun questions(): List<Match> = bills.mapNotNull { bill ->
        val status = bill.status(months, today)
        if (status.isPaid) return@mapNotNull null
        val possible = candidates(bill, status.month)
        if (possible.any { fits(bill, it) }) return@mapNotNull null
        possible.singleOrNull()?.let { Match(bill, status.month, it) }
    }

    /** Payments to choose from when you mark [bill] as paid yourself, the likeliest first. */
    fun choices(bill: Bill): List<Transaction> {
        val month = bill.status(months, today).month
        return free.filter { bill.monthOf(it) == month && !it.day().isBefore(bill.startOf(month)) }
            .sortedWith(compareByDescending<Transaction> { t -> bill.amount?.let(t.amount::isSimilarTo) == true }.thenByDescending { it.occurredAt })
    }

    private fun openMonths(bill: Bill): List<YearMonth> {
        val now = bill.monthFor(today)
        return listOf(now.minusMonths(bill.repeats.months), now)
            .filter { !it.isBefore(bill.from) }
            .filter { month -> months.none { it.billId == bill.id && it.month == month && it.paidOn != null } }
    }

    private fun candidates(bill: Bill, month: YearMonth): List<Transaction> {
        val key = Sorting.payeeKey(bill.payee) ?: return emptyList()
        return free.filter {
            Sorting.payeeKey(it.merchant) == key && (bill.id to it.id) !in rejected &&
                bill.monthOf(it) == month && !it.day().isBefore(bill.startOf(month))
        }
    }

    private fun fits(bill: Bill, transaction: Transaction): Boolean =
        bill.amountChanges || bill.amount?.let(transaction.amount::isSimilarTo) == true

    private fun Match.difference(): Long = bill.amount?.let { Math.abs(it.paise - transaction.amount.paise) } ?: 0

    private fun Match.daysAway(): Long = Math.abs(transaction.day().toEpochDay() - bill.dueIn(month).toEpochDay())

    private fun Bill.monthOf(transaction: Transaction): YearMonth = monthFor(transaction.day())

    private fun Transaction.day(): LocalDate = occurredAt.atZone(zone).toLocalDate()

    companion object {
        /** Money out that counts as spending: own transfers and ignored entries never settle a bill. */
        fun canPay(transaction: Transaction): Boolean = transaction.direction == Direction.DEBIT && transaction.countsInTotals
    }
}

/**
 * Bills to remind you of on [today]: unpaid, inside the days you asked for, and not reminded yet. It
 * looks at whether the day has come, not whether it is today, so a check that ran late or was
 * missed while the phone was off still reminds you at the next one.
 */
internal fun remindersDue(bills: List<Bill>, months: List<BillMonth>, today: LocalDate): List<Reminder> =
    bills.map { it.status(months, today) }
        .filter { !it.isPaid && it.record?.reminded != true }
        .map { Reminder(it.bill, it.month, it.nextDue) }
        .filter { !today.isBefore(it.due.minusDays(it.bill.remindDays.toLong())) }
        .sortedBy { it.due }

internal data class Reminder(val bill: Bill, val month: YearMonth, val due: LocalDate)
