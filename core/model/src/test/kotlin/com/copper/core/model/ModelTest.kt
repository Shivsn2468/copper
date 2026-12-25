package com.copper.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class ModelTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val now = Instant.parse("2026-12-21T06:30:00Z")

    private fun txn(
        paise: Long,
        direction: Direction = Direction.DEBIT,
        transfer: Boolean = false,
        ignored: Boolean = false,
    ) = Transaction(
        amount = Money(paise),
        direction = direction,
        accountId = DefaultAccount.CASH.id,
        categoryId = DefaultCategory.FOOD.id,
        occurredAt = now,
        isTransfer = transfer,
        isIgnored = ignored,
    )

    @Test
    fun `defaults match the plan, plus Family and friends both ways`() {
        assertEquals(listOf("kotak", "jupiter", "cash"), DefaultAccount.entries.map { it.key })
        assertEquals(19, DefaultCategory.entries.count { it.kind == CategoryKind.SPENDING })
        assertEquals(6, DefaultCategory.entries.count { it.kind == CategoryKind.INCOME })
    }

    @Test
    fun `default ids are unique and stay below the custom range`() {
        val ids = DefaultCategory.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it in 1 until DefaultCategory.FIRST_CUSTOM_ID })
        assertEquals(DefaultCategory.SALARY, DefaultCategory.byId(101))
        assertNull(DefaultCategory.byId(999))
        assertEquals(3, DefaultAccount.entries.map { it.id }.toSet().size)
    }

    @Test
    fun `a category is either default or custom`() {
        assertEquals(DefaultCategory.RENT, DefaultCategory.RENT.toCategory().default)
        Category(id = 1_000, kind = CategoryKind.SPENDING, customName = "Pets")
        assertThrows(IllegalArgumentException::class.java) { Category(id = 1_001, kind = CategoryKind.SPENDING) }
        assertThrows(IllegalArgumentException::class.java) {
            Category(id = 1, kind = CategoryKind.INCOME, default = DefaultCategory.FOOD)
        }
    }

    @Test
    fun `transactions reject zero amounts and malformed UPI references`() {
        assertThrows(IllegalArgumentException::class.java) { txn(0) }
        assertThrows(IllegalArgumentException::class.java) { txn(-100) }
        assertThrows(IllegalArgumentException::class.java) { txn(100).copy(upiReference = "12345") }
        txn(100).copy(upiReference = "412345678901")
    }

    @Test
    fun `totals leave out transfers and ignored entries`() {
        val totals = listOf(
            txn(250_00),
            txn(49_50),
            txn(50_000_00, Direction.CREDIT),
            txn(10_000_00, transfer = true),
            txn(999_00, ignored = true),
            txn(5_00, Direction.CREDIT, ignored = true),
        ).totals()
        assertEquals(Money(299_50), totals.spent)
        assertEquals(Money(50_000_00), totals.received)
        assertEquals(Totals(Money.ZERO, Money.ZERO), emptyList<Transaction>().totals())
    }

    @Test
    fun `a month runs from the 1st to the last day in local time`() {
        val dec = MonthRange.of(YearMonth.of(2026, 12), ist)
        assertEquals(Instant.parse("2026-11-30T18:30:00Z"), dec.start)
        assertEquals(Instant.parse("2026-12-31T18:30:00Z"), dec.endExclusive)
        assertTrue(Instant.parse("2026-11-30T18:30:00Z") in dec) // 1 Dec, 00:00 IST
        assertTrue(Instant.parse("2026-12-31T18:29:59Z") in dec) // 31 Dec, 23:59:59 IST
        assertFalse(Instant.parse("2026-12-31T18:30:00Z") in dec) // 1 Jan, 00:00 IST
        assertEquals(dec, MonthRange.containing(now, ist))
    }

    @Test
    fun `february in a leap year has 29 days`() {
        val feb = MonthRange.of(YearMonth.of(2028, 2), ist)
        assertTrue(Instant.parse("2028-02-29T12:00:00Z") in feb)
        assertFalse(Instant.parse("2028-03-01T12:00:00Z") in feb)
    }

    @Test
    fun `rules need the fields their type uses`() {
        val food = DefaultCategory.FOOD.id
        Rule(type = RuleType.MERCHANT, categoryId = food, origin = RuleOrigin.USER, pattern = "Swiggy")
        assertThrows(IllegalArgumentException::class.java) {
            Rule(type = RuleType.KEYWORD, categoryId = food, origin = RuleOrigin.USER, pattern = " ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            Rule(type = RuleType.AMOUNT_RANGE, categoryId = food, origin = RuleOrigin.USER)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Rule(
                type = RuleType.AMOUNT_RANGE, categoryId = food, origin = RuleOrigin.USER,
                minAmount = Money(500), maxAmount = Money(100),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            Rule(type = RuleType.ACCOUNT, categoryId = food, origin = RuleOrigin.USER)
        }
        assertEquals(listOf(RuleOrigin.USER, RuleOrigin.LEARNED, RuleOrigin.BUILT_IN), RuleOrigin.entries)
    }

    @Test
    fun `people need a name`() {
        assertThrows(IllegalArgumentException::class.java) { Person(name = "") }
        assertEquals("Ramesh", Person(name = "Ramesh").name)
    }
}
