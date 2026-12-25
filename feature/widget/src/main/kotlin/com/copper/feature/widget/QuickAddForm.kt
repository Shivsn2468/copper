package com.copper.feature.widget

import com.copper.core.model.Category
import com.copper.core.model.CategoryKind
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * What you have typed in the widget's quick-add sheet. Always cash and always "now"; the full
 * add screen ("More") is there for anything else. Plain logic with no Android in it, so it is tested.
 */
internal data class QuickAddForm(
    val amountText: String = "",
    val direction: Direction = Direction.DEBIT,
    val categoryId: Long? = null,
    val note: String = "",
    /** An ATM withdrawal: cash coming in from your bank, so not income and no category. */
    val atm: Boolean = false,
) {
    val amount: Money? get() = Money.parse(amountText)

    /** For "Cash in hand": what you counted. Unlike [amount], zero is fine (an empty wallet). */
    val counted: Money? get() = if (ZERO_INPUT.matches(amountText)) Money.ZERO else amount

    /** Only digits, one point and commas can be typed; [Money.parse] decides if it's valid. Null keeps the old text. */
    fun withAmountText(text: String): QuickAddForm? =
        if (text.all { it.isDigit() || it == '.' || it == ',' } && text.count { it == '.' } <= 1 && text.length <= 16) {
            copy(amountText = text)
        } else {
            null
        }

    fun withNote(text: String): QuickAddForm = copy(note = text.take(NOTE_LIMIT))

    /** Switching between spent and received drops a category of the wrong kind (and leaves ATM). */
    fun withDirection(newDirection: Direction, categories: List<Category>): QuickAddForm {
        val keep = !atm && categories.firstOrNull { it.id == categoryId }?.kind == newDirection.categoryKind
        return copy(direction = newDirection, categoryId = if (keep) categoryId else null, atm = false)
    }

    /** An ATM withdrawal has no category. */
    fun withAtm(): QuickAddForm = copy(atm = true, direction = Direction.CREDIT, categoryId = null)

    /** Tapping the chosen category again clears it. */
    fun withCategory(id: Long): QuickAddForm = copy(categoryId = if (categoryId == id) null else id)

    /** The categories to offer: active ones of the right kind for spent or received; none for ATM. */
    fun choices(categories: List<Category>): List<Category> =
        if (atm) emptyList() else categories.filter { !it.archived && it.kind == direction.categoryKind }

    /**
     * The cash entry to save, at [now] to the minute, or null while the amount isn't a valid one.
     * An ATM withdrawal with no note of your own gets [atmNote], so the lists say what it was.
     */
    fun toTransaction(cashAccountId: Long, now: Instant, atmNote: String? = null): Transaction? {
        val money = amount ?: return null
        val typedNote = note.trim().ifEmpty { null }
        return Transaction(
            amount = money,
            direction = if (atm) Direction.CREDIT else direction,
            accountId = cashAccountId,
            categoryId = if (atm) null else categoryId,
            occurredAt = now.truncatedTo(ChronoUnit.MINUTES),
            note = if (atm) typedNote ?: atmNote else typedNote,
            source = TransactionSource.WIDGET,
            isTransfer = atm,
        )
    }

    companion object {
        /** The same limit as the full add screen. */
        const val NOTE_LIMIT = 200

        /** "0", "0.", "0.00", "00" and the like: an empty wallet when counting cash. */
        private val ZERO_INPUT = Regex("""0+(?:\.0{0,2})?""")
    }
}

internal val Direction.categoryKind: CategoryKind
    get() = if (this == Direction.DEBIT) CategoryKind.SPENDING else CategoryKind.INCOME
