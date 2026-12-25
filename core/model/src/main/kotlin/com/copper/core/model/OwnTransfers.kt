package com.copper.core.model

import java.time.Duration

/**
 * Finds your own money moving from Kotak to Jupiter: money out of Kotak (its SMS) and money into
 * Jupiter (the Jupiter app's notification) for the same amount, minutes apart (D-094). The
 * notification has no UPI number and names nobody, so time and amount are all there is to go by.
 * Plain logic with no Android in it, so it is tested.
 */
object OwnTransfers {
    val WINDOW: Duration = Duration.ofMinutes(5)

    /**
     * The ids to mark as transfers among [all]. At least one half of each pair must be in [newIds]
     * (just added): older entries are never looked at again, so a match you undo stays undone.
     */
    fun match(all: List<Transaction>, newIds: Set<Long>, rules: List<Rule>, kinds: Map<Long, CategoryKind>): Set<Long> {
        val (matchedCredits, credits) = all.filter(::isNotifiedCredit).partition { it.isTransfer }
        val payments = all.filter { couldBeOwn(it, rules, kinds) }.toMutableList()
        // A payment that already has its other half can't take a second one.
        for (credit in matchedCredits.sortedBy { it.occurredAt }) {
            payments.filter { it.isTransfer && fits(it, credit) }.minByOrNull { gap(it, credit) }?.let(payments::remove)
        }
        val matched = mutableSetOf<Long>()
        credits.flatMap { credit -> payments.filter { fits(it, credit) }.map { it to credit } }
            .filter { (payment, credit) -> payment.id in newIds || credit.id in newIds }
            .sortedBy { (payment, credit) -> gap(payment, credit) }
            .forEach { (payment, credit) ->
                if (payment.id !in matched && credit.id !in matched) matched += listOf(payment.id, credit.id)
            }
        return matched
    }

    /** Whether adding [transaction] could complete a pair, so there is something to look for. */
    fun couldMatter(transaction: Transaction): Boolean = isKotakPayment(transaction) || isNotifiedCredit(transaction)

    private fun isKotakPayment(it: Transaction) =
        it.accountId == DefaultAccount.KOTAK.id && it.direction == Direction.DEBIT && it.categoryId == null && !it.isIgnored && it.loan == null

    private fun isNotifiedCredit(it: Transaction) =
        it.accountId == DefaultAccount.JUPITER.id && it.direction == Direction.CREDIT &&
            it.source == TransactionSource.NOTIFICATION && it.categoryId == null && !it.isIgnored && it.loan == null

    /** Not a payment to a shop or a payee Copper can sort, and not an ATM withdrawal (a transfer with no UPI number). */
    private fun couldBeOwn(payment: Transaction, rules: List<Rule>, kinds: Map<Long, CategoryKind>): Boolean {
        if (!isKotakPayment(payment)) return false
        val place = Sorting.choose(payment.copy(isTransfer = false), rules, kinds)
        if (payment.isTransfer) return place == Rule.OWN_TRANSFER || payment.upiReference != null
        return place == null || place == Rule.OWN_TRANSFER
    }

    private fun fits(payment: Transaction, credit: Transaction) =
        payment.amount == credit.amount && gap(payment, credit) <= WINDOW

    private fun gap(payment: Transaction, credit: Transaction): Duration =
        Duration.between(payment.occurredAt, credit.occurredAt).abs()
}
