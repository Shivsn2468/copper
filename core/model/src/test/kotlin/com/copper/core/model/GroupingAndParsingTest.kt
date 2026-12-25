package com.copper.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class GroupingAndParsingTest {
    private val ist = ZoneId.of("Asia/Kolkata")

    private fun txn(
        id: Long,
        paise: Long,
        at: String,
        category: Long? = DefaultCategory.FOOD.id,
        direction: Direction = Direction.DEBIT,
        ignored: Boolean = false,
    ) = Transaction(
        id = id,
        amount = Money(paise),
        direction = direction,
        accountId = DefaultAccount.CASH.id,
        categoryId = category,
        occurredAt = Instant.parse(at),
        isIgnored = ignored,
    )

    @Test
    fun `typed amounts are read the way people write them`() {
        assertEquals(Money(250_00), Money.parse("250"))
        assertEquals(Money(49_50), Money.parse("49.5"))
        assertEquals(Money(49_05), Money.parse("49.05"))
        assertEquals(Money(1_23_456_78), Money.parse("1,23,456.78"))
        assertEquals(Money(99_00), Money.parse("₹ 99"))
        assertEquals(Money(12_00), Money.parse("12."))
        assertEquals(Money(5), Money.parse("0.05"))
    }

    @Test
    fun `anything that is not a sensible amount is refused`() {
        listOf("", "0", "0.00", "-5", "12.345", "abc", "1.2.3", ".5", "12,34x", "99999999999").forEach {
            assertNull("\"$it\" should be refused", Money.parse(it))
        }
        assertEquals(Money.MAX_ENTRY, Money.parse("100000000"))
        assertNull(Money.parse("100000000.01"))
    }

    @Test
    fun `amounts turn back into what you would type`() {
        assertEquals("250", Money(250_00).toInput())
        assertEquals("49.50", Money(49_50).toInput())
        assertEquals("0.05", Money(5).toInput())
        listOf(1L, 99L, 100L, 123_456_78L).forEach { assertEquals(Money(it), Money.parse(Money(it).toInput())) }
    }

    @Test
    fun `days follow Indian time and come newest first`() {
        val groups = listOf(
            txn(1, 100_00, "2026-12-20T18:29:00Z"), // 20 Dec, 23:59 IST
            txn(2, 200_00, "2026-12-20T18:31:00Z"), // 21 Dec, 00:01 IST
            txn(3, 50_00, "2026-12-21T06:00:00Z"), // 21 Dec, 11:30 IST
            txn(4, 900_00, "2026-12-21T07:00:00Z", direction = Direction.CREDIT),
        ).byDay(ist)

        assertEquals(listOf(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 20)), groups.map { it.date })
        assertEquals(listOf(4L, 3L, 2L), groups[0].transactions.map { it.id })
        assertEquals(Money(250_00), groups[0].spent)
        assertEquals(Money(100_00), groups[1].spent)
    }

    @Test
    fun `spending by category is largest first and leaves out credits and ignored entries`() {
        val spend = listOf(
            txn(1, 100_00, "2026-12-01T05:00:00Z", category = DefaultCategory.FOOD.id),
            txn(2, 300_00, "2026-12-02T05:00:00Z", category = DefaultCategory.RENT.id),
            txn(3, 250_00, "2026-12-03T05:00:00Z", category = DefaultCategory.FOOD.id),
            txn(4, 40_00, "2026-12-04T05:00:00Z", category = null),
            txn(5, 9_000_00, "2026-12-05T05:00:00Z", category = DefaultCategory.SALARY.id, direction = Direction.CREDIT),
            txn(6, 500_00, "2026-12-06T05:00:00Z", category = DefaultCategory.SHOPPING.id, ignored = true),
        ).spendingByCategory()

        assertEquals(
            listOf(
                CategorySpend(DefaultCategory.FOOD.id, Money(350_00)),
                CategorySpend(DefaultCategory.RENT.id, Money(300_00)),
                CategorySpend(null, Money(40_00)),
            ),
            spend,
        )
    }
}
