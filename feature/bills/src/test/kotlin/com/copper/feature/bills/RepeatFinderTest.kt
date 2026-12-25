package com.copper.feature.bills

import com.copper.core.model.Bill
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Repeats
import com.copper.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** Every name, amount and date here is made up. */
class RepeatFinderTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private var ids = 0L

    private fun paid(date: String, rupees: Long, payee: String? = "Test Music", category: DefaultCategory? = null) = Transaction(
        id = ++ids,
        amount = Money(rupees * 100),
        direction = Direction.DEBIT,
        accountId = 1,
        categoryId = category?.id,
        occurredAt = LocalDate.parse(date).atTime(LocalTime.NOON).atZone(ist).toInstant(),
        merchant = payee,
    )

    private fun find(all: List<Transaction>, today: String = "2026-12-20", bills: List<Bill> = emptyList(), dismissed: Set<String> = emptySet()) =
        RepeatFinder.find(all, bills, dismissed, LocalDate.parse(today), ist)

    @Test
    fun `two payments a month apart are enough`() {
        val found = find(listOf(paid("2026-11-05", 100), paid("2026-12-05", 110, "TEST  music"))).single()
        assertEquals("test music", found.key)
        assertEquals("TEST  music", found.name)
        assertEquals(Money(110_00), found.amount)
        assertEquals(Repeats.MONTHLY, found.repeats)
        assertEquals(5, found.dueDay)
        assertEquals(2, found.payments)
    }

    @Test
    fun `the gap must be 26 to 35 days`() {
        fun gap(days: Long) = find(listOf(paid(LocalDate.parse("2026-12-15").minusDays(days).toString(), 100), paid("2026-12-15", 100))).size
        assertEquals(listOf(0, 1, 1, 0), listOf(25L, 26L, 35L, 36L).map(::gap))
    }

    @Test
    fun `the amount must be within 20 percent`() {
        fun amounts(one: Long, two: Long) = find(listOf(paid("2026-11-05", one), paid("2026-12-05", two))).size
        assertEquals(1, amounts(100, 120))
        assertEquals(0, amounts(100, 150))
        assertEquals(0, amounts(150, 100))
    }

    @Test
    fun `a yearly payment is found, and one that is neither isn't`() {
        val found = find(listOf(paid("2025-12-10", 1_499), paid("2026-12-12", 1_499))).single()
        assertEquals(Repeats.YEARLY, found.repeats)
        assertTrue(find(listOf(paid("2026-06-10", 1_499), paid("2026-12-12", 1_499))).isEmpty())
    }

    @Test
    fun `a weekly shop isn't suggested, even when some visits are a month apart`() {
        val start = LocalDate.parse("2026-08-01")
        assertTrue(find((0L..19L).map { paid(start.plusWeeks(it).toString(), 250, "Test Shop") }).isEmpty())
        assertTrue(find((0L..19L).map { paid(start.plusWeeks(it).toString(), 200 + it * 7 % 90, "Test Shop") }).isEmpty())
    }

    @Test
    fun `everyday categories need three payments`() {
        val two = listOf("2026-11-05", "2026-12-05").map { paid(it, 300, "Test Cafe", DefaultCategory.FOOD) }
        assertTrue(find(two).isEmpty())
        assertEquals(3, find(listOf(paid("2026-10-05", 300, "Test Cafe", DefaultCategory.FOOD)) + two).single().payments)
    }

    @Test
    fun `a subscription inside a busy name is found by its exact amount, after three`() {
        val shopping = listOf("2026-09-11" to 820L, "2026-10-02" to 1_340L, "2026-10-27" to 260L, "2026-12-09" to 415L)
            .map { (date, rupees) -> paid(date, rupees, "Test Store") }
        val two = listOf("2026-11-14", "2026-12-14").map { paid(it, 149, "Test Store") }
        assertTrue(find(shopping + two).isEmpty())
        val found = find(shopping + paid("2026-10-14", 149, "Test Store") + two).single()
        assertEquals(Money(149_00), found.amount)
        assertEquals(3, found.payments)
    }

    @Test
    fun `two subscriptions under one name are two suggestions`() {
        val all = listOf("2026-10", "2026-11", "2026-12").flatMap { listOf(paid("$it-03", 130, "Test Play"), paid("$it-17", 650, "Test Play")) }
        assertEquals(listOf(650_00L to 17, 130_00L to 3), find(all).map { it.amount.paise to it.dueDay })
    }

    @Test
    fun `a repeat that stopped isn't suggested`() {
        val all = listOf(paid("2026-08-05", 100), paid("2026-09-05", 100), paid("2026-10-05", 100))
        assertEquals(1, find(all, today = "2026-11-19").size)
        assertTrue(find(all, today = "2026-11-20").isEmpty())
    }

    @Test
    fun `own transfers, ignored entries, money received and nameless payments are left out`() {
        val dates = listOf("2026-11-05", "2026-12-05")
        assertTrue(find(dates.map { paid(it, 100).copy(isTransfer = true) }).isEmpty())
        assertTrue(find(dates.map { paid(it, 100).copy(isIgnored = true) }).isEmpty())
        assertTrue(find(dates.map { paid(it, 100).copy(direction = Direction.CREDIT) }).isEmpty())
        assertTrue(find(dates.map { paid(it, 100, payee = null) }).isEmpty())
    }

    @Test
    fun `a dismissed name stays away, and so does one that is already a bill`() {
        val all = listOf(paid("2026-11-05", 100), paid("2026-12-05", 100))
        assertTrue(find(all, dismissed = setOf("test music")).isEmpty())
        val bill = Bill(1, "Music", Money(105_00), from = YearMonth.of(2026, 12), dueDay = 5, payee = "Test Music")
        assertTrue(find(all, bills = listOf(bill)).isEmpty())
        assertEquals(1, find(all, bills = listOf(bill.copy(amount = Money(500_00)))).size)
        assertTrue(find(all, bills = listOf(bill.copy(amount = null, amountChanges = true))).isEmpty())
    }

    @Test
    fun `month ends point to the longest day`() {
        assertEquals(31, find(listOf(paid("2026-10-31", 100), paid("2026-11-30", 100)), today = "2026-12-05").single().dueDay)
        assertEquals(30, find(listOf(paid("2026-10-30", 100), paid("2026-11-30", 100)), today = "2026-12-05").single().dueDay)
    }
}
