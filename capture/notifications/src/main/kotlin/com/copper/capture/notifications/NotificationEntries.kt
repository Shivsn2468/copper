package com.copper.capture.notifications

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Doubles
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import java.time.Instant

/** Turns a Jupiter notification into a ledger entry, leaving out money already there. Plain logic, tested. */
object NotificationEntries {

    /** The entry to add given what the ledger holds around that time ([existing]), or null for none. */
    fun newEntry(notification: PaymentNotification, existing: List<Transaction>): Transaction? {
        val amount = JupiterReader.moneyReceived(notification) ?: return null
        val entry = Transaction(
            amount = amount,
            direction = Direction.CREDIT,
            accountId = DefaultAccount.JUPITER.id,
            categoryId = null,
            occurredAt = Instant.ofEpochMilli(notification.paidAt),
            source = TransactionSource.NOTIFICATION,
        )
        return entry.takeUnless { existing.any { other -> isSameMoney(entry, other) } }
    }

    private fun isSameMoney(entry: Transaction, other: Transaction) =
        other.accountId == entry.accountId && other.direction == entry.direction && other.amount == entry.amount &&
            Doubles.closeInTime(entry, other)
}
