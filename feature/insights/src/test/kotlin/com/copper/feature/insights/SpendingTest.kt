package com.copper.feature.insights

import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.spendingByCategory
import com.copper.core.model.totals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Adding up a month or a year by category. */
class SpendingTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val december = YearMonth.of(2026, 12)

    private fun payment(
        rupees: Long,
        at: String,
        category: DefaultCategory? = DefaultCategory.FOOD,
        direction: Direction = Direction.DEBIT,
        transfer: Boolean = false,
    ) = Transaction(
        amount = Money(rupees * 100),
        direction = direction,
        accountId = DefaultAccount.KOTAK.id,
        categoryId = category?.id,
        occurredAt = Instant.parse(at),
        isTransfer = transfer,
    )

    @Test
    fun `a month runs from the 1st to the last day, a year from January to December`() {
        val month = SpendingPeriod.Month(december)
        assertEquals(LocalDate.of(2026, 12, 1), month.first)
        assertEquals(LocalDate.of(2027, 1, 1), month.endExclusive)
        val year = SpendingPeriod.Year(2026)
        assertEquals(LocalDate.of(2026, 1, 1), year.first)
        assertEquals(LocalDate.of(2027, 1, 1), year.endExclusive)
    }

    @Test
    fun `you can go back freely but not past the present`() {
        assertFalse(SpendingPeriod.Month(december).hasNext(december))
        assertTrue(SpendingPeriod.Month(december).previous().hasNext(december))
        assertFalse(SpendingPeriod.Year(2026).hasNext(december))
        assertTrue(SpendingPeriod.Year(2025).hasNext(december))
        assertEquals(SpendingPeriod.Month(YearMonth.of(2025, 12)), SpendingPeriod.Month(YearMonth.of(2026, 1)).previous())
    }

    @Test
    fun `switching between month and year stays in the same year`() {
        assertEquals(SpendingPeriod.Year(2026), SpendingPeriod.Month(YearMonth.of(2026, 3)).toYear())
        assertEquals(SpendingPeriod.Month(YearMonth.of(2025, 12)), SpendingPeriod.Year(2025).toMonth(december))
        val june = YearMonth.of(2026, 6)
        assertEquals(SpendingPeriod.Month(june), SpendingPeriod.Year(2026).toMonth(june))
    }

    @Test
    fun `three months are whole months, this one and the two before, also across a new year`() {
        val period = SpendingPeriod.ThreeMonths(december)
        assertEquals(LocalDate.of(2026, 10, 1), period.first)
        assertEquals(LocalDate.of(2027, 1, 1), period.endExclusive)
        assertEquals(SpendingPeriod.ThreeMonths(YearMonth.of(2026, 9)), period.previous())
        val winter = SpendingPeriod.ThreeMonths(YearMonth.of(2027, 1))
        assertEquals(LocalDate.of(2026, 11, 1), winter.first)
        assertEquals(SpendingPeriod.Year(2027), winter.toYear())
        assertEquals(SpendingPeriod.Month(YearMonth.of(2027, 1)), winter.toMonth(YearMonth.of(2027, 1)))
    }

    @Test
    fun `going forward by three months stops at this month`() {
        val now = SpendingPeriod.ThreeMonths(december)
        assertFalse(now.hasNext(december))
        assertEquals(now, now.nextUpTo(december))
        assertEquals(now, SpendingPeriod.ThreeMonths(YearMonth.of(2026, 9)).nextUpTo(december))
        assertEquals(now, SpendingPeriod.ThreeMonths(YearMonth.of(2026, 10)).nextUpTo(december))
        assertEquals(SpendingPeriod.Month(december), SpendingPeriod.Month(YearMonth.of(2026, 11)).nextUpTo(december))
    }

    @Test
    fun `three months list each month, empty ones included`() {
        val items = listOf(payment(100, "2026-10-05T06:30:00Z"), payment(300, "2026-12-05T06:30:00Z"))
        val months = listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11), december)
        assertEquals(listOf(100L, 0L, 300L), items.spentIn(months, ist).map { it.spent.paise / 100 })
    }

    @Test
    fun `each month of the year is added up by the date in India, empty ones included`() {
        val items = listOf(
            payment(100, "2026-01-31T18:29:59Z"), // 31 Jan, 23:59:59
            payment(200, "2026-01-31T18:30:00Z"), // 1 Feb, 00:00
            payment(50, "2026-04-10T06:30:00Z", direction = Direction.CREDIT, category = DefaultCategory.REFUND),
            payment(500, "2026-04-10T06:30:00Z", category = null, transfer = true),
        )
        val months = items.spentByMonth(2026, YearMonth.of(2026, 4), ist)
        assertEquals((1..4).map { YearMonth.of(2026, it) }, months.map { it.month })
        assertEquals(listOf(100L, 200L, 0L, 0L), months.map { it.spent.paise / 100 })
        assertEquals(12, items.spentByMonth(2025, december, ist).size)
    }

    @Test
    fun `the months, and the categories, each add up to the year's total`() {
        val items = listOf(
            payment(100, "2026-01-05T06:30:00Z"),
            payment(250, "2026-03-05T06:30:00Z", DefaultCategory.GROCERIES),
            payment(40, "2026-12-05T06:30:00Z", category = null),
            payment(999, "2026-12-06T06:30:00Z", category = null, transfer = true),
        )
        val total = items.totals().spent
        assertEquals(Money(390_00), total)
        assertEquals(total.paise, items.spentByMonth(2026, december, ist).sumOf { it.spent.paise })
        assertEquals(total.paise, items.spendingByCategory().sumOf { it.spent.paise })
    }

    @Test
    fun `tapping a category lists only what was spent in it, and unsorted leaves transfers out`() {
        val food = payment(100, "2026-01-05T06:30:00Z")
        val unsorted = payment(40, "2026-12-05T06:30:00Z", category = null)
        val transfer = payment(999, "2026-12-06T06:30:00Z", category = null, transfer = true)
        val received = payment(70, "2026-12-06T06:30:00Z", category = null, direction = Direction.CREDIT)
        val items = listOf(food, unsorted, transfer, received)
        assertEquals(listOf(food), items.spentOn(ChosenCategory(DefaultCategory.FOOD.id)))
        assertEquals(listOf(unsorted), items.spentOn(ChosenCategory(null)))
    }

    @Test
    fun `shares are whole percentages`() {
        assertEquals(33, percentOf(Money(100), Money(300)))
        assertEquals(67, percentOf(Money(200), Money(300)))
        assertEquals(0, percentOf(Money(1), Money(1_000_00)))
        assertEquals(0, percentOf(Money.ZERO, Money.ZERO))
    }
}
