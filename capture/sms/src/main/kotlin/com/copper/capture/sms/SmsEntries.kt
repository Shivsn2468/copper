package com.copper.capture.sms

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** One SMS as it arrived: who sent it, its text, and when the bank sent it. The text is never stored. */
data class IncomingSms(val sender: String, val body: String, val receivedAt: Instant)

/** Turns bank SMS into ledger entries, leaving out anything already there. Plain logic, tested. */
object SmsEntries {
    /** The same note the widget's ATM button uses, so both read alike in lists. */
    const val ATM_NOTE = "ATM withdrawal"
    const val REVERSAL_NOTE = "Reversal"

    /** Without a UPI number, the same amount on the same account this close together is one payment. */
    val SAME_PAYMENT_WINDOW: Duration = Duration.ofMinutes(2)

    /**
     * The entries [messages] should add, given what the ledger already holds around their times
     * ([existing]). An SMS seen twice, or a payment already saved, adds nothing.
     */
    fun newEntries(messages: List<IncomingSms>, existing: List<Transaction>, zone: ZoneId): List<Transaction> {
        val known = existing.toMutableList()
        val added = mutableListOf<Transaction>()
        for (sms in messages.sortedBy { it.receivedAt }) {
            val read = SmsReader.read(sms.sender, sms.body) ?: continue
            for (entry in entriesFor(read, sms.receivedAt)) {
                if (alreadySaved(entry, known, zone)) continue
                known += entry
                added += entry
            }
        }
        return added
    }

    /** What one bank SMS means for the ledger: nothing, one entry, or two for an ATM withdrawal. */
    fun entriesFor(sms: BankSms, receivedAt: Instant): List<Transaction> {
        val payment = sms.reading as? SmsReading.Payment ?: return emptyList()
        val isAtm = payment.method == PaymentMethod.ATM && payment.direction == Direction.DEBIT
        val bankEntry = Transaction(
            amount = payment.amount,
            direction = payment.direction,
            accountId = sms.bank.account.id,
            categoryId = null,
            occurredAt = receivedAt,
            merchant = payment.counterparty,
            note = when {
                isAtm -> ATM_NOTE
                payment.isReversal -> REVERSAL_NOTE
                else -> null
            },
            source = TransactionSource.SMS,
            upiReference = payment.upiReference,
            isTransfer = isAtm,
        )
        if (!isAtm) return listOf(bankEntry)
        // The cash you took out lands in your wallet (D-052): a transfer, so it is never counted as income.
        val cashEntry = bankEntry.copy(
            direction = Direction.CREDIT,
            accountId = DefaultAccount.CASH.id,
            merchant = null,
            upiReference = null,
        )
        return listOf(bankEntry, cashEntry)
    }

    /** Whether [entry] is already among [existing]. */
    fun alreadySaved(entry: Transaction, existing: List<Transaction>, zone: ZoneId): Boolean =
        existing.any { other ->
            other.accountId == entry.accountId &&
                other.direction == entry.direction &&
                other.amount == entry.amount &&
                when {
                    entry.upiReference != null && other.upiReference != null ->
                        entry.upiReference == other.upiReference
                    // An ATM withdrawal you already added by hand that day (D-052).
                    entry.accountId == DefaultAccount.CASH.id && entry.isTransfer && other.isTransfer ->
                        entry.occurredAt.atZone(zone).toLocalDate() == other.occurredAt.atZone(zone).toLocalDate()
                    else ->
                        abs(Duration.between(entry.occurredAt, other.occurredAt).toMillis()) <= SAME_PAYMENT_WINDOW.toMillis()
                }
        }
}
