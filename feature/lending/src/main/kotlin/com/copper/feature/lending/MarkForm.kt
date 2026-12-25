package com.copper.feature.lending

import com.copper.core.model.DebtEntry
import com.copper.core.model.Debts
import com.copper.core.model.Direction
import com.copper.core.model.LoanPart
import com.copper.core.model.Money
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction

/**
 * What is chosen on the "Lent, borrowed or split" screen for one payment. Plain logic, tested.
 * The histories it is given must leave this payment out, so changing a mark doesn't count it twice.
 */
internal data class MarkForm(
    val amount: Money,
    val direction: Direction,
    /** In the order you picked them. Money coming in is from one person only. */
    val chosen: List<Long> = emptyList(),
    /** Each person's part as typed. */
    val typed: Map<Long, String> = emptyMap(),
    /** Whether you are one of those sharing the bill. */
    val withMe: Boolean = false,
    /** Whether paying for your share of what they paid counts as spending. */
    val countShare: Boolean = true,
) {
    fun toggle(personId: Long, history: List<DebtEntry>): MarkForm {
        if (personId in chosen) return copy(chosen = chosen - personId).filled()
        if (direction == Direction.CREDIT) {
            return copy(chosen = listOf(personId), typed = mapOf(personId to Debts.suggested(amount, direction, history).toInput()))
        }
        // One person usually got it all; with several it is usually a shared bill.
        return copy(chosen = chosen + personId, withMe = withMe || chosen.size == 1).filled()
    }

    fun withMe(on: Boolean): MarkForm = copy(withMe = on).filled()

    fun type(personId: Long, text: String): MarkForm = copy(typed = typed + (personId to text))

    /** Equal parts for everyone chosen. If you aren't sharing, odd paise go to the first, so nothing is left over. */
    private fun filled(): MarkForm {
        if (chosen.isEmpty()) return copy(typed = emptyMap(), withMe = false)
        val each = if (withMe) Debts.equalShare(amount, chosen.size) else Money(amount.paise / chosen.size)
        val odd = if (withMe) Money.ZERO else amount - Money(each.paise * chosen.size)
        return copy(typed = chosen.withIndex().associate { (index, id) -> id to (if (index == 0) each + odd else each).toInput() })
    }

    fun partOf(personId: Long): Money? = Money.parse(typed[personId].orEmpty())

    private val sum: Money get() = Money(chosen.sumOf { partOf(it)?.paise ?: 0 })

    val tooMuch: Boolean get() = sum > amount

    /** What still counts as your own spending, or as money received. */
    val left: Money get() = amount - sum

    val isValid: Boolean get() = chosen.isNotEmpty() && chosen.all { partOf(it) != null } && !tooMuch

    /** How much of this pays for your share of what these people paid for. */
    fun shareIn(histories: Map<Long, List<DebtEntry>>): Money =
        if (direction == Direction.CREDIT) {
            Money.ZERO
        } else {
            Money(chosen.sumOf { minOf(partOf(it) ?: Money.ZERO, Debts.shareToPay(histories[it].orEmpty())).paise })
        }

    /** The balance with this person once this is saved. */
    fun balanceAfter(personId: Long, history: List<DebtEntry>): Money {
        val part = partOf(personId) ?: Money.ZERO
        val before = Debts.balance(history)
        return if (direction == Direction.DEBIT) before + part else before - part
    }

    /** What to save, or null while something is missing or too much. */
    fun parts(histories: Map<Long, List<DebtEntry>>): List<LoanPart>? {
        if (!isValid) return null
        return chosen.flatMap { id ->
            val part = partOf(id)!!
            if (countShare) Debts.parts(id, part, direction, histories[id].orEmpty()) else listOf(LoanPart(id, part))
        }
    }

    companion object {
        /** The form as a payment was marked before; [marks] are its entries. */
        fun of(payment: Transaction, marks: List<DebtEntry>): MarkForm {
            val byPerson = marks.sortedBy { it.id }.groupBy { it.personId }.mapValues { (_, own) -> Money(own.sumOf { it.amount.paise }) }
            return MarkForm(
                amount = payment.amount,
                direction = payment.direction,
                chosen = byPerson.keys.toList(),
                typed = byPerson.mapValues { (_, part) -> part.toInput() },
                withMe = payment.direction == Direction.DEBIT && marks.isNotEmpty() && byPerson.values.sumOf { it.paise } < payment.amount.paise,
                countShare = marks.isEmpty() || marks.any { it.isSpending },
            )
        }
    }
}

/**
 * Payments to pick from on a person's page: the one that settles the balance exactly comes first, then
 * those with their name, then the newest. A nameless transfer is an ATM withdrawal or a cash count.
 */
internal fun paymentsToPick(all: List<Transaction>, person: Long, name: String, balance: Money, links: Map<String, Long>): List<Transaction> {
    fun settles(payment: Transaction) = when (payment.direction) {
        Direction.CREDIT -> payment.amount == balance
        Direction.DEBIT -> payment.amount == Money.ZERO - balance
    }

    fun isTheirs(payment: Transaction): Boolean {
        val key = Sorting.payeeKey(payment.merchant) ?: return false
        return links[key] == person || key.contains(name.trim().lowercase())
    }
    return all.filter { it.loan == null && !it.isIgnored && (!it.isTransfer || it.merchant != null) }
        .sortedWith(
            compareByDescending<Transaction> { settles(it) }
                .thenByDescending { isTheirs(it) }
                .thenByDescending { it.occurredAt }
                .thenByDescending { it.id },
        )
}
