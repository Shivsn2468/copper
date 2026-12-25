package com.copper.feature.search

import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Loan
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Finding payments. All names and amounts are made up. */
class SearchFiltersTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 25)
    private val names = mapOf(DefaultCategory.FOOD.id to "Food and dining", DefaultCategory.GROCERIES.id to "Groceries")

    private fun entry(
        id: Long,
        paise: Long = 100_00,
        payee: String? = null,
        note: String? = null,
        category: DefaultCategory? = DefaultCategory.FOOD,
        at: String = "2026-12-10T06:30:00Z",
        account: DefaultAccount = DefaultAccount.KOTAK,
        direction: Direction = Direction.DEBIT,
        transfer: Boolean = false,
        ignored: Boolean = false,
    ) = Transaction(id, Money(paise), direction, account.id, category?.id, Instant.parse(at), payee, note, isTransfer = transfer, isIgnored = ignored)

    private fun List<Transaction>.found(filters: SearchFilters) = matching(filters, names, today, ist).map { it.id }

    private fun List<Transaction>.typed(text: String) = found(SearchFilters(text = text))

    @Test
    fun `nothing typed and no filters finds everything`() {
        val items = listOf(entry(1), entry(2, transfer = true), entry(3, ignored = true))
        assertEquals(listOf(1L, 2L, 3L), items.typed("  "))
    }

    @Test
    fun `words are found in the name, the note and the category, whatever the capitals`() {
        val items = listOf(
            entry(1, payee = "Ramesh Kirana", category = DefaultCategory.GROCERIES),
            entry(2, note = "Lunch with Asha"),
            entry(3, category = null),
        )
        assertEquals(listOf(1L), items.typed("KIRANA"))
        assertEquals(listOf(1L), items.typed("rames"))
        assertEquals(listOf(2L), items.typed("asha"))
        assertEquals(listOf(2L), items.typed("dining"))
        assertEquals(emptyList<Long>(), items.typed("petrol"))
    }

    @Test
    fun `every word must match, in any order and anywhere in the entry`() {
        val items = listOf(entry(1, payee = "Swiggy", note = "birthday"), entry(2, payee = "Swiggy"))
        assertEquals(listOf(1L), items.typed("birthday  swiggy"))
        assertEquals(listOf(1L, 2L), items.typed("swiggy food"))
    }

    @Test
    fun `an amount can be typed with or without paise, commas and the rupee sign`() {
        val items = listOf(entry(1, 250_00), entry(2, 250_40), entry(3, 1_250_00), entry(4, 25_00))
        assertEquals(listOf(1L, 2L), items.typed("250"))
        assertEquals(listOf(2L), items.typed("250.40"))
        assertEquals(listOf(2L), items.typed("250.4"))
        assertEquals(listOf(1L), items.typed("₹250.00"))
        assertEquals(listOf(3L), items.typed("1,250"))
    }

    @Test
    fun `dates are whole days in India, both ends included`() {
        val items = listOf(
            entry(1, at = "2026-12-04T18:29:59Z"), // 4 Dec, 23:59:59
            entry(2, at = "2026-12-04T18:30:00Z"), // 5 Dec, 00:00
            entry(3, at = "2026-12-06T18:29:59Z"), // 6 Dec, 23:59:59
            entry(4, at = "2026-12-06T18:30:00Z"), // 7 Dec, 00:00
        )
        val dates = SearchDates.Between(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 6))
        assertEquals(listOf(2L, 3L), items.found(SearchFilters(dates = dates)))
    }

    @Test
    fun `this month, three months and this year are whole months`() {
        fun days(dates: SearchDates, on: LocalDate = today) = dates.days(on)?.let { it.start to it.endInclusive }
        val end = LocalDate.of(2026, 12, 31)
        assertNull(days(SearchDates.AnyTime))
        assertEquals(LocalDate.of(2026, 12, 1) to end, days(SearchDates.ThisMonth))
        assertEquals(LocalDate.of(2026, 10, 1) to end, days(SearchDates.ThreeMonths))
        assertEquals(LocalDate.of(2026, 1, 1) to end, days(SearchDates.ThisYear))
        assertEquals(LocalDate.of(2026, 12, 1) to LocalDate.of(2027, 2, 28), days(SearchDates.ThreeMonths, LocalDate.of(2027, 2, 3)))
    }

    @Test
    fun `several categories may be chosen, and not sorted leaves transfers out`() {
        val items = listOf(
            entry(1),
            entry(2, category = DefaultCategory.GROCERIES),
            entry(3, category = null),
            entry(4, category = null, transfer = true),
            entry(5, category = DefaultCategory.FUEL),
        )
        assertEquals(listOf(1L, 2L), items.found(SearchFilters(categories = setOf(DefaultCategory.FOOD.id, DefaultCategory.GROCERIES.id))))
        assertEquals(listOf(3L), items.found(SearchFilters(categories = setOf(null))))
    }

    @Test
    fun `spent and received leave out own transfers and ignored entries, like every total`() {
        val items = listOf(
            entry(1),
            entry(2, direction = Direction.CREDIT, category = DefaultCategory.SALARY),
            entry(3, category = null, transfer = true),
            entry(4, ignored = true),
        )
        assertEquals(listOf(1L), items.found(SearchFilters(direction = Direction.DEBIT)))
        assertEquals(listOf(2L), items.found(SearchFilters(direction = Direction.CREDIT)))
    }

    @Test
    fun `money lent is found by the person's name and isn't in a category or waiting for one`() {
        val items = listOf(
            entry(1).copy(loan = Loan(entry(1).amount, "Asha")),
            entry(2, category = null).copy(loan = Loan(entry(2).amount, "Asha")),
            entry(3).copy(loan = Loan(Money(1), "Asha")),
        )
        assertEquals(listOf(1L, 2L, 3L), items.found(SearchFilters("asha")).sorted())
        assertEquals(listOf(3L), items.found(SearchFilters(categories = setOf(DefaultCategory.FOOD.id, null))))
    }

    @Test
    fun `filters and words work together`() {
        val items = listOf(
            entry(1, payee = "Swiggy"),
            entry(2, payee = "Swiggy", account = DefaultAccount.JUPITER),
            entry(3, payee = "Swiggy", at = "2026-08-10T06:30:00Z"),
            entry(4, payee = "Zomato"),
        )
        val filters = SearchFilters("swiggy", SearchDates.ThreeMonths, setOf(DefaultCategory.FOOD.id), DefaultAccount.KOTAK.id, Direction.DEBIT)
        assertEquals(listOf(1L), items.found(filters))
    }

    @Test
    fun `clear filters is offered only when a filter is set, not for typed words`() {
        assertFalse(SearchFilters(text = "swiggy").anySet)
        assertTrue(SearchFilters(dates = SearchDates.ThisMonth).anySet)
    }
}
