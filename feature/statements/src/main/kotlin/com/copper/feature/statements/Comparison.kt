package com.copper.feature.statements

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Doubles
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** A payment on the statement that needs a look first. */
internal data class Doubtful(
    val row: StatementRow,
    /** The entry in Copper it may be; null when Copper doesn't know the bank's wording. */
    val maybe: Transaction?,
)

/** What a statement holds, next to what Copper already has. */
internal data class Comparison(
    val saved: List<StatementRow>,
    val new: List<StatementRow>,
    val doubtful: List<Doubtful>,
)

/**
 * Compares statement rows with the ledger. Each entry in Copper stands for one row at most, so two
 * equal payments on a day need two entries. Plain logic with no Android in it, so it is tested.
 */
internal object StatementMatch {
    fun compare(rows: List<StatementRow>, ledger: List<Transaction>): Comparison {
        val entries = ledger.toMutableList()
        val saved = mutableSetOf<Int>()
        val maybe = mutableMapOf<Int, Transaction>()

        // The UPI number settles it, even if you changed the amount or the account since.
        rows.forEachIndexed { index, row ->
            val same = entries.firstOrNull { row.upiReference != null && it.upiReference == row.upiReference && it.direction == row.direction }
            if (same != null) {
                entries.remove(same)
                saved += index
            }
        }
        // Without a number on both sides: the same amount, nearest in time first.
        fun pairUp(fits: (StatementRow, Transaction) -> Boolean, found: (Int, Transaction) -> Unit) {
            rows.indices.filter { it !in saved && it !in maybe }
                .flatMap { index -> entries.filter { sameMoney(rows[index], it) && fits(rows[index], it) }.map { index to it } }
                .sortedBy { (index, entry) -> abs(ChronoUnit.MILLIS.between(rows[index].paidAt, entry.occurredAt)) }
                .forEach { (index, entry) ->
                    if (index !in saved && index !in maybe && entry in entries) {
                        entries.remove(entry)
                        found(index, entry)
                    }
                }
        }
        pairUp({ row, entry -> Doubles.closeInTime(row.toEntry(), entry) }) { index, _ -> saved += index }
        pairUp({ row, entry -> daysApart(row, entry) <= 1 && sameName(row, entry) }) { index, _ -> saved += index }
        pairUp({ row, entry -> daysApart(row, entry) <= 1 }) { index, entry -> maybe[index] = entry }

        val left = rows.indices.filter { it !in saved }
        return Comparison(
            saved = rows.filterIndexed { index, _ -> index in saved },
            new = left.filter { it !in maybe && rows[it].understood }.map { rows[it] },
            doubtful = left.filter { it in maybe || !rows[it].understood }.map { Doubtful(rows[it], maybe[it]) },
        )
    }

    /** Two different UPI numbers are two payments, however alike. */
    private fun sameMoney(row: StatementRow, entry: Transaction) =
        entry.accountId == DefaultAccount.KOTAK.id && entry.direction == row.direction && entry.amount == row.amount &&
            (row.upiReference == null || entry.upiReference == null)

    /** The statement cuts long names off, so one name may be the start of the other. */
    private fun sameName(row: StatementRow, entry: Transaction): Boolean {
        val one = Sorting.payeeKey(row.payee) ?: return false
        val other = Sorting.payeeKey(entry.merchant) ?: return false
        return one.startsWith(other) || other.startsWith(one)
    }

    private fun daysApart(row: StatementRow, entry: Transaction): Long = abs(ChronoUnit.DAYS.between(day(row.toEntry()), day(entry)))

    private fun day(entry: Transaction): LocalDate = entry.occurredAt.atZone(INDIA).toLocalDate()
}

/** The entry a row becomes: no category yet, like one from a bank SMS. */
internal fun StatementRow.toEntry() = Transaction(
    amount = amount,
    direction = direction,
    accountId = DefaultAccount.KOTAK.id,
    categoryId = null,
    occurredAt = paidAt,
    merchant = payee,
    source = TransactionSource.STATEMENT_IMPORT,
    upiReference = upiReference,
)
