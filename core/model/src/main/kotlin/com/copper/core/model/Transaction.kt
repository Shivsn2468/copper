package com.copper.core.model

import java.time.Instant

/** Money leaving one of your accounts, or arriving in one. */
enum class Direction { DEBIT, CREDIT }

/** How a transaction got into the app. */
enum class TransactionSource { MANUAL, WIDGET, SMS, NOTIFICATION, STATEMENT_IMPORT }

/**
 * One debit or credit. [amount] is always positive; [direction] says which way it went.
 * A null [categoryId] means the transaction waits in the review inbox.
 *
 * Fields used by later phases ([upiReference], [isTransfer], [isIgnored]) are here from the
 * start so that adding them later does not need a database migration.
 */
data class Transaction(
    val id: Long = 0,
    val amount: Money,
    val direction: Direction,
    val accountId: Long,
    val categoryId: Long?,
    val occurredAt: Instant,
    val merchant: String? = null,
    val note: String? = null,
    val source: TransactionSource = TransactionSource.MANUAL,
    /** The 12-digit UPI reference number, used to find duplicates (Phase 4). */
    val upiReference: String? = null,
    /** A move between your own accounts, left out of spent and received (Phase 4). */
    val isTransfer: Boolean = false,
    /** Kept but left out of every total, never deleted silently. */
    val isIgnored: Boolean = false,
) {
    init {
        require(amount.paise > 0) { "Amount must be more than zero" }
        require(upiReference == null || UPI_REFERENCE.matches(upiReference)) {
            "UPI reference must be 12 digits"
        }
    }

    /** Whether this transaction counts towards spent and received totals. */
    val countsInTotals: Boolean get() = !isTransfer && !isIgnored

    private companion object {
        val UPI_REFERENCE = Regex("\\d{12}")
    }
}
