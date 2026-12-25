package com.copper.feature.insights

import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import com.copper.core.model.spendingByCategory
import com.copper.core.model.totals

/** What was paid to one shop or person. */
internal data class PayeeSpend(
    /** The same for every spelling of the name ([Sorting.payeeKey]). */
    val key: String,
    /** The name as the newest payment shows it. */
    val name: String,
    val spent: Money,
    val payments: Int,
    /** The category most of the money went to; null is "Not sorted yet". */
    val categoryId: Long?,
)

/**
 * Who was paid the most, largest first. Payments without a name are left out, as are money received,
 * own transfers and ignored entries.
 */
internal fun List<Transaction>.spendingByPayee(): List<PayeeSpend> =
    filter { it.direction == Direction.DEBIT && it.countsInTotals }
        .groupBy { Sorting.payeeKey(it.merchant) }
        .mapNotNull { (key, items) ->
            if (key == null) return@mapNotNull null
            PayeeSpend(
                key = key,
                name = items.maxBy { it.occurredAt }.merchant.orEmpty().trim(),
                spent = items.totals().spent,
                payments = items.size,
                categoryId = items.spendingByCategory().first().categoryId,
            )
        }
        .sortedWith(compareByDescending<PayeeSpend> { it.spent }.thenBy { it.key })
