package com.copper.core.model

import java.time.Instant
import java.time.temporal.ChronoUnit

/** Your Cash account's id, found by its fixed key. */
fun List<Account>.cashAccountId(): Long =
    firstOrNull { it.key == DefaultAccount.CASH.key }?.id ?: DefaultAccount.CASH.id

/**
 * What should be left in [accountId]: money in minus money out, over every entry given.
 * Transfers count here (an ATM withdrawal puts cash in your wallet) even though they never
 * count as spent or received. Ignored entries never count. It can go below zero, which means
 * some cash spending or an ATM withdrawal hasn't been added yet.
 */
fun Iterable<Transaction>.balanceOf(accountId: Long): Money {
    var balance = Money.ZERO
    for (t in this) {
        if (t.accountId != accountId || t.isIgnored) continue
        balance = when (t.direction) {
            Direction.CREDIT -> balance + t.amount
            Direction.DEBIT -> balance - t.amount
        }
    }
    return balance
}

/**
 * The entry that makes [accountId]'s balance match the cash you [counted], given the
 * [current] balance; null when they already match. It is a transfer with no category, so it
 * never shows up as spending or income. Also how you set a starting balance.
 */
fun cashCountEntry(
    counted: Money,
    current: Money,
    accountId: Long,
    at: Instant,
    note: String?,
    source: TransactionSource,
): Transaction? {
    require(counted >= Money.ZERO) { "Counted cash can't be below zero" }
    val difference = counted - current
    if (difference == Money.ZERO) return null
    val more = difference > Money.ZERO
    return Transaction(
        amount = if (more) difference else Money.ZERO - difference,
        direction = if (more) Direction.CREDIT else Direction.DEBIT,
        accountId = accountId,
        categoryId = null,
        occurredAt = at.truncatedTo(ChronoUnit.MINUTES),
        note = note,
        source = source,
        isTransfer = true,
    )
}
