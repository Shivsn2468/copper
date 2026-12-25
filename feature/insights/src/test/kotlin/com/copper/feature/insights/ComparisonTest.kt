package com.copper.feature.insights

import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.spendingByCategory
import com.copper.core.model.totals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Comparing a month with the one before it. */
class ComparisonTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val november = YearMonth.of(2026, 11)
    private val food = DefaultCategory.FOOD.id
    private val fuel = DefaultCategory.FUEL.id

    private fun payment(
        rupees: Long,
        at: String,
        category: Long? = food,
        direction: Direction = Direction.DEBIT,
        transfer: Boolean = false,
    ) = Transaction(
        amount = Money(rupees * 100),
        direction = direction,
        accountId = DefaultAccount.KOTAK.id,
        categoryId = category,
        occurredAt = Instant.parse(at),
        isTransfer = transfer,
    )

    @Test
    fun `this month is compared with the same days of last month`() {
        assertEquals(EarlierDays(november, 10), YearMonth.of(2026, 12).earlierDays(LocalDate.of(2026, 12, 10)))
        assertEquals(EarlierDays(YearMonth.of(2025, 12), 1), YearMonth.of(2026, 1).earlierDays(LocalDate.of(2026, 1, 1)))
    }

    @Test
    fun `a finished month is compared with the whole month before`() {
        val days = november.earlierDays(LocalDate.of(2026, 12, 10))
        assertEquals(EarlierDays(YearMonth.of(2026, 10), 31), days)
        assertEquals(true, days.wholeMonth)
    }

    @Test
    fun `a shorter month before counts in full`() {
        val days = YearMonth.of(2026, 3).earlierDays(LocalDate.of(2026, 3, 31))
        assertEquals(EarlierDays(YearMonth.of(2026, 2), 28), days)
        assertEquals(true, days.wholeMonth)
    }

    @Test
    fun `only the days compared count, by the date in India, and transfers and money received don't`() {
        val before = listOf(
            payment(100, "2026-11-10T18:29:59Z"), // 10 Nov, 23:59:59
            payment(200, "2026-11-10T18:30:00Z"), // 11 Nov, 00:00
            payment(300, "2026-11-05T06:30:00Z", category = null, transfer = true),
            payment(400, "2026-11-05T06:30:00Z", direction = Direction.CREDIT),
        )
        val comparison = compare(before, EarlierDays(november, 10), ist)!!
        assertEquals(Money(100_00), comparison.spent)
        assertEquals(mapOf<Long?, Money>(food to Money(100_00)), comparison.byCategory)
    }

    @Test
    fun `nothing saved for the month before means no comparison`() {
        assertNull(compare(emptyList(), EarlierDays(november, 10), ist))
        // Something saved later that month: the days compared were simply ₹0.
        assertEquals(Money.ZERO, compare(listOf(payment(5, "2026-11-20T06:30:00Z")), EarlierDays(november, 10), ist)!!.spent)
    }

    @Test
    fun `categories that fell to nothing stay in the list, and the differences add up to the total's`() {
        val now = listOf(payment(150, "2026-12-02T06:30:00Z"), payment(20, "2026-12-03T06:30:00Z", category = null))
        val before = listOf(payment(100, "2026-11-02T06:30:00Z"), payment(70, "2026-11-03T06:30:00Z", category = fuel))
        val comparison = compare(before, EarlierDays(november, 10), ist)!!
        val rows = now.spendingByCategory().withEarlier(comparison)
        assertEquals(listOf(food, null, fuel), rows.map { it.categoryId })
        assertEquals(Money.ZERO, rows.last().spent)
        assertEquals(
            now.totals().spent.paise - comparison.spent.paise,
            rows.sumOf { it.spent.paise - comparison.spentOn(it.categoryId).paise },
        )
        assertEquals(now.spendingByCategory(), now.spendingByCategory().withEarlier(null))
    }
}
