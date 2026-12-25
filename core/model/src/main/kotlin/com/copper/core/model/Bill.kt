package com.copper.core.model

import java.time.LocalDate
import java.time.YearMonth

enum class Repeats(val months: Long) { MONTHLY(1), YEARLY(12) }

/**
 * Something you pay every month or year: a subscription Copper found and you confirmed, or a bill
 * you typed. It says what to expect; it is never counted as spending. Only the payment itself is.
 */
data class Bill(
    val id: Long = 0,
    val name: String,
    /** What it usually costs. May be null only when it [amountChanges]. */
    val amount: Money?,
    /** For bills such as electricity: a payment of any amount can be the one. */
    val amountChanges: Boolean = false,
    val repeats: Repeats = Repeats.MONTHLY,
    /** The month it is first due in. A yearly bill is due in this month every year. */
    val from: YearMonth,
    /** 1 to 31. In a month without that day it is due on the last day (D-097). */
    val dueDay: Int,
    val categoryId: Long? = null,
    /** Who the money goes to, as the bank names them; null until Copper has seen a payment for it. */
    val payee: String? = null,
    /** How many days before the due date to remind you; 0 is on the day itself. */
    val remindDays: Int = DEFAULT_REMIND_DAYS,
) {
    init {
        require(name.isNotBlank()) { "A bill needs a name" }
        require(dueDay in 1..31) { "The due day must be 1 to 31" }
        require(amount != null || amountChanges) { "A bill needs an amount unless it changes" }
        require(amount == null || amount > Money.ZERO) { "A bill's amount must be more than zero" }
        require(remindDays in 0..MAX_REMIND_DAYS) { "Reminders come 0 to $MAX_REMIND_DAYS days before" }
    }

    /** The due date in [month]: the 31st becomes the 30th, 28th or 29th where it has to. */
    fun dueIn(month: YearMonth): LocalDate = month.atDay(minOf(dueDay, month.lengthOfMonth()))

    fun monthAfter(month: YearMonth): YearMonth = month.plusMonths(repeats.months)

    /**
     * The due month that a payment on [date] would be for. Each due date owns the days from
     * [EARLY_DAYS] before it until [EARLY_DAYS] before the next one, so an early payment and a late
     * one both count, and no day belongs to two. Anything before the first due date counts for the first.
     */
    fun monthFor(date: LocalDate): YearMonth {
        var month = from
        while (!date.isBefore(startOf(monthAfter(month)))) month = monthAfter(month)
        return month
    }

    /** The first day a payment counts for [month]. */
    fun startOf(month: YearMonth): LocalDate = dueIn(month).minusDays(EARLY_DAYS)

    companion object {
        const val DEFAULT_REMIND_DAYS = 3
        const val MAX_REMIND_DAYS = 7
        const val EARLY_DAYS = 10L

        /** The first month from [today] on in which [dueDay] is still to come (or is today). */
        fun firstMonth(today: LocalDate, dueDay: Int): YearMonth {
            val month = YearMonth.from(today)
            val due = month.atDay(minOf(dueDay, month.lengthOfMonth()))
            return if (due.isBefore(today)) month.plusMonths(1) else month
        }
    }
}

/** What happened to one bill in one due month. No record means unpaid and not reminded yet. */
data class BillMonth(
    val billId: Long,
    val month: YearMonth,
    /** The day it was paid; null while it isn't. */
    val paidOn: LocalDate? = null,
    /** The payment that settled it; null when you marked it paid yourself, for example in cash. */
    val transactionId: Long? = null,
    val reminded: Boolean = false,
)

/** Where a bill stands today. */
data class BillStatus(val bill: Bill, val month: YearMonth, val record: BillMonth?) {
    val isPaid: Boolean get() = record?.paidOn != null

    /** The date to look out for: this one, or the one after it once this is paid. */
    val nextDue: LocalDate get() = bill.dueIn(if (isPaid) bill.monthAfter(month) else month)
}

/** [months] may hold every bill's records. */
fun Bill.status(months: List<BillMonth>, today: LocalDate): BillStatus {
    val month = monthFor(today)
    return BillStatus(this, month, months.firstOrNull { it.billId == id && it.month == month })
}
