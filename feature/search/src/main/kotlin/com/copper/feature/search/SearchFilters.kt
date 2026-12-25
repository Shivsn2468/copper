package com.copper.feature.search

import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Which days to look in. Months are whole ones, from the 1st to the last day. */
internal sealed interface SearchDates {
    data object AnyTime : SearchDates
    data object ThisMonth : SearchDates

    /** This month and the two before it, as on "Spending by category". */
    data object ThreeMonths : SearchDates
    data object ThisYear : SearchDates

    /** Both days are included. */
    data class Between(val first: LocalDate, val last: LocalDate) : SearchDates
}

/** The first and last day to look in, both included; null for any time. */
internal fun SearchDates.days(today: LocalDate): ClosedRange<LocalDate>? {
    val month = YearMonth.from(today)
    return when (this) {
        SearchDates.AnyTime -> null
        SearchDates.ThisMonth -> month.atDay(1)..month.atEndOfMonth()
        SearchDates.ThreeMonths -> month.minusMonths(2).atDay(1)..month.atEndOfMonth()
        SearchDates.ThisYear -> LocalDate.of(today.year, 1, 1)..LocalDate.of(today.year, 12, 31)
        is SearchDates.Between -> first..last
    }
}

/** What to look for. Everything set must match; what is left empty matches all. */
internal data class SearchFilters(
    val text: String = "",
    val dates: SearchDates = SearchDates.AnyTime,
    /** Any one of these; null in the set is "Not sorted yet". */
    val categories: Set<Long?> = emptySet(),
    val accountId: Long? = null,
    /** Spent or received. Moves between your own accounts are neither. */
    val direction: Direction? = null,
) {
    val anySet: Boolean get() = this != SearchFilters(text = text)
}

/**
 * The entries that match [filters]. Every word typed must be somewhere in the name, the note, the
 * category ([categoryNames]) or the person you marked it with, or be the amount. Capitals don't matter.
 */
internal fun List<Transaction>.matching(
    filters: SearchFilters,
    categoryNames: Map<Long, String>,
    today: LocalDate,
    zone: ZoneId,
): List<Transaction> {
    val words = filters.text.trim().split(SPACES).filter { it.isNotEmpty() }
    val days = filters.dates.days(today)
    return filter { t ->
        (days == null || t.occurredAt.atZone(zone).toLocalDate() in days) &&
            (filters.categories.isEmpty() || t.isIn(filters.categories)) &&
            (filters.accountId == null || t.accountId == filters.accountId) &&
            (filters.direction == null || (t.direction == filters.direction && t.countsInTotals)) &&
            words.all { word -> t.has(word, categoryNames[t.categoryId]) }
    }
}

private val SPACES = Regex("""\s+""")

/**
 * A transfer has no category because it needs none, so it isn't "Not sorted yet". Neither is money
 * lent or borrowed, and a category it may have had doesn't count while it is marked.
 */
private fun Transaction.isIn(categories: Set<Long?>): Boolean =
    categoryId in categories && (if (loan == null) categoryId != null || !isTransfer else countsInTotals)

private fun Transaction.has(word: String, categoryName: String?): Boolean =
    listOfNotNull(merchant, note, categoryName, loan?.people).any { it.contains(word, ignoreCase = true) } || amount.isTyped(word)

/** "250" finds ₹250 and ₹250.40; "250.40" only the exact amount. Commas and ₹ may be typed too. */
private fun Money.isTyped(word: String): Boolean {
    val typed = Money.parse(word) ?: return false
    return this == typed || ('.' !in word && paise / 100 == typed.paise / 100)
}
