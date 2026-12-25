package com.copper.feature.transactions

import com.copper.core.model.Category
import com.copper.core.model.categoryKind
import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Loan
import com.copper.core.model.Money
import com.copper.core.model.Rule
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** An entry you moved by hand to [target]: a category id, or [Rule.OWN_TRANSFER]. [from] is null if it was unsorted. */
internal data class NewPlace(val payee: String, val target: Long, val from: Long?, val direction: Direction)

private val Transaction.place: Long? get() = if (isTransfer) Rule.OWN_TRANSFER else categoryId

/**
 * What you have typed on the add/edit screen. Kept as text until you save, so a half-typed
 * amount like "49." is never thrown away. Plain logic with no Android in it, so it is tested.
 */
internal data class TransactionForm(
    val amountText: String,
    val direction: Direction,
    val accountId: Long,
    val categoryId: Long?,
    val date: LocalDate,
    val time: LocalTime,
    val merchant: String,
    val note: String,
    /** Money that only moved between your own accounts: no category, and in no total. */
    val isTransfer: Boolean = false,
    /** The saved transaction being edited; null when adding. Keeps fields this screen doesn't show. */
    val original: Transaction? = null,
) {
    val amount: Money? get() = Money.parse(amountText)

    val isNew: Boolean get() = original == null

    /** What is marked as lent, borrowed or split; the lending screens change it, not this one. */
    val loan: Loan? get() = original?.loan

    /** Money that is all lent or borrowed needs no category. */
    val needsCategory: Boolean get() = !isTransfer && (loan == null || original?.countsInTotals == true)

    /** Switching between spent and received drops a category of the wrong kind. */
    fun withDirection(newDirection: Direction, categories: List<Category>): TransactionForm {
        val kind = newDirection.categoryKind
        val keep = categories.firstOrNull { it.id == categoryId }?.kind == kind
        return copy(direction = newDirection, categoryId = if (keep) categoryId else null)
    }

    /** The transaction to save, or null while the amount isn't a valid one. */
    fun toTransaction(zone: ZoneId): Transaction? {
        val money = amount ?: return null
        val occurredAt = date.atTime(time).atZone(zone).toInstant()
        val base = original ?: Transaction(
            amount = money,
            direction = direction,
            accountId = accountId,
            categoryId = categoryId,
            occurredAt = occurredAt,
            source = TransactionSource.MANUAL,
        )
        return base.copy(
            amount = money,
            direction = direction,
            accountId = accountId,
            categoryId = if (isTransfer) null else categoryId,
            isTransfer = isTransfer,
            occurredAt = occurredAt,
            merchant = merchant.trim().ifEmpty { null },
            note = note.trim().ifEmpty { null },
        )
    }

    /**
     * After saving [saved] over an older version: whether you moved it somewhere new, so it is worth
     * asking if all of that payee's payments belong there.
     */
    fun newPlace(saved: Transaction): NewPlace? {
        val before = original ?: return null
        val payee = saved.merchant ?: return null
        val target = saved.place ?: return null
        if (target == before.place) return null
        return NewPlace(payee, target, before.place, saved.direction)
    }

    companion object {
        /**
         * A new entry: spent, now, to the minute. In cash (most hand-typed entries are) and with no
         * category, unless the widget picked them. The widget's quick-add sheet can also hand over
         * what was typed there: an amount, received instead of spent, and a note.
         */
        fun new(
            now: Instant,
            zone: ZoneId,
            accountId: Long? = null,
            categoryId: Long? = null,
            amount: Money? = null,
            direction: Direction = Direction.DEBIT,
            note: String? = null,
        ): TransactionForm {
            val local = now.atZone(zone).truncatedTo(ChronoUnit.MINUTES)
            return TransactionForm(
                amountText = amount?.toInput().orEmpty(),
                direction = direction,
                accountId = accountId ?: DefaultAccount.CASH.id,
                categoryId = categoryId,
                date = local.toLocalDate(),
                time = local.toLocalTime(),
                merchant = "",
                note = note.orEmpty().take(200),
            )
        }

        fun from(transaction: Transaction, zone: ZoneId): TransactionForm {
            val local = transaction.occurredAt.atZone(zone)
            return TransactionForm(
                amountText = transaction.amount.toInput(),
                direction = transaction.direction,
                accountId = transaction.accountId,
                categoryId = transaction.categoryId,
                date = local.toLocalDate(),
                // Seconds are kept: editing only the note must not move the time.
                time = local.toLocalTime(),
                merchant = transaction.merchant.orEmpty(),
                note = transaction.note.orEmpty(),
                isTransfer = transaction.isTransfer,
                original = transaction,
            )
        }
    }
}

