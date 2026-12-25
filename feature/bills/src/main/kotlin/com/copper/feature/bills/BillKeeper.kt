package com.copper.feature.bills

import com.copper.core.database.BillRecords
import com.copper.core.database.BillRepository
import com.copper.core.database.LedgerRepository
import com.copper.core.feature.DailyChecks
import com.copper.core.model.Bill
import com.copper.core.model.Repeats
import com.copper.core.model.Transaction
import dagger.Lazy
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** Shows reminders. Kept apart so the rules in [BillKeeper] can be tested without a phone. */
internal interface ReminderSender {
    /** Whether bills are on: the switch in Settings, and Android lets Copper notify. */
    suspend fun isOn(): Boolean

    fun send(reminder: Reminder, today: LocalDate)

    /** Takes a bill's reminder away, once it is paid or removed. */
    fun cancel(billId: Long)
}

/**
 * Changes bills, ticks them off when a matching payment is saved, and gives reminders when the daily
 * job asks. It runs on those events only and never changes a payment.
 */
@Singleton
internal class BillKeeper(
    private val bills: BillRepository,
    // Lazy: the ledger tells this class about changes, so neither can wait for the other to be built.
    private val ledger: Lazy<LedgerRepository>,
    private val sender: ReminderSender,
    private val daily: DailyChecks,
    private val clock: () -> Clock,
) {
    @Inject
    constructor(bills: BillRepository, ledger: Lazy<LedgerRepository>, sender: BillNotifications, daily: DailyChecks) :
        this(bills, ledger, sender, daily, Clock::systemDefaultZone)

    /** One at a time, so two payments saved together can't both settle one bill. */
    private val lock = Mutex()

    /** After a change to the ledger: tick off what it paid, and open again what lost its payment. */
    suspend fun ledgerChanged() = lock.withLock { if (sender.isOn()) updatePaid() }

    /** Gives every reminder that is due and returns how many, or null when bills are off. */
    suspend fun checkReminders(): Int? = lock.withLock {
        if (!sender.isOn()) return@withLock null
        updatePaid()
        val records = bills.records()
        val today = LocalDate.now(clock())
        val due = remindersDue(records.bills, records.months, today)
        for (reminder in due) {
            sender.send(reminder, today)
            bills.markReminded(reminder.bill.id, reminder.month)
        }
        due.size
    }

    /** Adds or changes a bill. For a yearly one [dueMonth] says which month, 1 to 12. */
    suspend fun save(bill: Bill, dueMonth: Int) = change {
        val earlier = bills.records().bills.firstOrNull { it.id == bill.id }
        bills.save(bill.copy(from = firstMonth(bill, dueMonth, earlier, LocalDate.now(clock()))))
    }

    /** "Yes, that repeats": the newest payment counts as paid, so the next date shows at once. */
    suspend fun confirm(suggestion: Suggestion) = change {
        val from = YearMonth.from(suggestion.latestOn)
        val id = bills.save(
            Bill(
                name = suggestion.name,
                amount = suggestion.amount,
                repeats = suggestion.repeats,
                from = from,
                dueDay = suggestion.dueDay,
                categoryId = suggestion.latest.categoryId,
                payee = suggestion.latest.merchant,
            ),
        )
        bills.markPaid(id, from, suggestion.latestOn, suggestion.latest)
    }

    suspend fun remove(billId: Long) = change {
        bills.remove(billId)
        sender.cancel(billId)
    }

    /** By [payment], or without one because you paid some other way, for example in cash. */
    suspend fun markPaid(billId: Long, month: YearMonth, payment: Transaction?) = change {
        val now = clock()
        val day = payment?.occurredAt?.atZone(now.zone)?.toLocalDate() ?: LocalDate.now(now)
        bills.markPaid(billId, month, day, payment)
        sender.cancel(billId)
    }

    /** Undoes a tick. A payment that was wrong is never matched to this bill again. */
    suspend fun markUnpaid(billId: Long, month: YearMonth, payment: Transaction?) = change {
        bills.markUnpaid(billId, month, payment, never = true)
    }

    suspend fun reject(billId: Long, payment: Transaction) = change { bills.reject(billId, payment.id) }

    suspend fun dismiss(suggestion: Suggestion) = bills.dismiss(suggestion.key, suggestion.name)

    suspend fun bringBack(payeeKey: String) = bills.bringBack(payeeKey)

    private suspend fun change(block: suspend () -> Unit) {
        lock.withLock {
            block()
            updatePaid()
        }
        // The daily job exists only while there is a bill to look at.
        daily.refresh()
    }

    private suspend fun updatePaid() {
        var records = bills.records()
        if (records.bills.isEmpty()) return
        val now = clock()
        val today = LocalDate.now(now)
        if (reopenWithoutPayment(records, today)) records = bills.records()
        // The due date now and the one before it are all that can still be settled.
        val first = records.bills.minOf { it.startOf(it.monthFor(today).minusMonths(it.repeats.months)) }
        val payments = ledger.get().transactionsBetween(first.atStartOfDay(now.zone).toInstant(), Instant.ofEpochMilli(Long.MAX_VALUE))
        for (match in BillMatching(records.bills, records.months, records.rejected, payments, today, now.zone).matches()) {
            val day = match.transaction.occurredAt.atZone(now.zone).toLocalDate()
            bills.markPaid(match.bill.id, match.month, day, match.transaction)
            sender.cancel(match.bill.id)
        }
    }

    /** A bill whose payment you deleted, ignored or turned into a transfer isn't paid any more. */
    private suspend fun reopenWithoutPayment(records: BillRecords, today: LocalDate): Boolean {
        var changed = false
        for (bill in records.bills) {
            val now = bill.monthFor(today)
            val recent = records.months.filter { it.billId == bill.id && it.month >= now.minusMonths(bill.repeats.months) }
            for (record in recent) {
                val payment = ledger.get().get(record.transactionId ?: continue)
                if (payment != null && BillMatching.canPay(payment)) continue
                bills.markUnpaid(bill.id, record.month)
                changed = true
            }
        }
        return changed
    }
}

/**
 * The month a bill starts in: the next time its day comes round. Changing only the day keeps the
 * months it already has, so what is paid stays paid.
 */
internal fun firstMonth(bill: Bill, dueMonth: Int, earlier: Bill?, today: LocalDate): YearMonth {
    if (bill.repeats == Repeats.MONTHLY) {
        val next = Bill.firstMonth(today, bill.dueDay)
        return if (earlier?.repeats == Repeats.MONTHLY) minOf(earlier.from, next) else next
    }
    if (earlier?.repeats == Repeats.YEARLY && earlier.from.monthValue == dueMonth) return earlier.from
    val month = YearMonth.of(today.year, dueMonth)
    return if (bill.dueIn(month).isBefore(today)) month.plusYears(1) else month
}
