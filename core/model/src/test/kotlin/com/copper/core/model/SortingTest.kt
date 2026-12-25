package com.copper.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class SortingTest {
    private val kinds = DefaultCategory.entries.associate { it.id to it.kind }

    private fun payment(
        payee: String?,
        rupees: Long = 100,
        direction: Direction = Direction.DEBIT,
        id: Long = 0,
        category: DefaultCategory? = null,
        isTransfer: Boolean = false,
        at: String = "2026-12-20T10:00:00Z",
    ) = Transaction(
        id = id,
        amount = Money(rupees * 100),
        direction = direction,
        accountId = DefaultAccount.KOTAK.id,
        categoryId = category?.id,
        occurredAt = Instant.parse(at),
        merchant = payee,
        source = TransactionSource.SMS,
        isTransfer = isTransfer,
    )

    private fun rule(payee: String, target: Long, origin: RuleOrigin = RuleOrigin.LEARNED, id: Long = 1) =
        Rule(id = id, type = RuleType.MERCHANT, categoryId = target, origin = origin, pattern = payee)

    private fun shop(name: String) = KnownShops.categoryOf(Sorting.payeeKey(name)!!)

    @Test
    fun `payments are grouped by payee whatever the spelling, largest total first`() {
        val groups = Sorting.groups(
            listOf(
                payment("RAMESH KIRANA", 100, id = 1, at = "2026-12-01T10:00:00Z"),
                payment("Ramesh  Kirana ", 150, id = 2, at = "2026-12-05T10:00:00Z"),
                payment("Tea Stall", 20, id = 3),
            ),
        )
        assertEquals(listOf("Ramesh  Kirana", "Tea Stall"), groups.map { it.payee })
        assertEquals(listOf(2L, 1L), groups.first().transactions.map { it.id })
        assertEquals(Money(250_00), groups.first().total)
    }

    @Test
    fun `money out and money in from one person are separate groups`() {
        val groups = Sorting.groups(listOf(payment("Asha", 500), payment("Asha", 200, Direction.CREDIT)))
        assertEquals(listOf(Direction.DEBIT, Direction.CREDIT), groups.map { it.direction })
    }

    @Test
    fun `payments without a payee stand alone, and sorted ones and transfers are left out`() {
        val groups = Sorting.groups(
            listOf(
                payment(null, 10, id = 1),
                payment(" ", 20, id = 2),
                payment("Swiggy", category = DefaultCategory.FOOD, id = 3),
                payment("Me", isTransfer = true, id = 4),
            ),
        )
        assertEquals(2, groups.size)
        assertEquals(listOf(null, null), groups.map { it.payee })
    }

    @Test
    fun `your choice for a payee wins over the known shops`() {
        val swiggy = payment("SWIGGY")
        assertEquals(DefaultCategory.FOOD.id, Sorting.choose(swiggy, emptyList(), kinds))
        assertEquals(
            DefaultCategory.GIFTS.id,
            Sorting.choose(swiggy, listOf(rule("swiggy", DefaultCategory.GIFTS.id)), kinds),
        )
    }

    @Test
    fun `a spending choice never applies to money received`() {
        val rules = listOf(rule("asha", DefaultCategory.RENT.id))
        assertEquals(DefaultCategory.RENT.id, Sorting.choose(payment("Asha"), rules, kinds))
        assertNull(Sorting.choose(payment("Asha", direction = Direction.CREDIT), rules, kinds))
        // A refund from a shop isn't food either.
        assertNull(Sorting.choose(payment("Swiggy", direction = Direction.CREDIT), emptyList(), kinds))
    }

    @Test
    fun `your own account applies both ways`() {
        val rules = listOf(rule("my name", Rule.OWN_TRANSFER))
        assertEquals(Rule.OWN_TRANSFER, Sorting.choose(payment("My Name"), rules, kinds))
        assertEquals(Rule.OWN_TRANSFER, Sorting.choose(payment("MY NAME", direction = Direction.CREDIT), rules, kinds))
    }

    @Test
    fun `already sorted payments, unknown payees and switched-off rules are left alone`() {
        assertNull(Sorting.choose(payment("Swiggy", category = DefaultCategory.GIFTS), emptyList(), kinds))
        assertNull(Sorting.choose(payment("Ramesh Kirana"), emptyList(), kinds))
        assertNull(Sorting.choose(payment(null), emptyList(), kinds))
        assertNull(Sorting.choose(payment("Asha"), listOf(rule("asha", DefaultCategory.RENT.id).copy(enabled = false)), kinds))
    }

    @Test
    fun `a new choice replaces the old one of the same kind only`() {
        val spending = rule("asha", DefaultCategory.RENT.id, id = 1)
        val income = rule("asha", DefaultCategory.OTHER_INCOME.id, id = 2)
        val other = rule("ravi", DefaultCategory.FOOD.id, id = 3)
        val rules = listOf(spending, income, other)
        assertEquals(listOf(spending), Sorting.replacedBy(DefaultCategory.GIFTS.id, "ASHA", rules, kinds))
        assertEquals(listOf(spending, income), Sorting.replacedBy(Rule.OWN_TRANSFER, "Asha", rules, kinds))
        val own = rule("asha", Rule.OWN_TRANSFER, id = 4)
        assertEquals(listOf(own), Sorting.replacedBy(DefaultCategory.GIFTS.id, "Asha", listOf(own), kinds))
    }

    @Test
    fun `known shops are found in the short names banks use`() {
        assertEquals(DefaultCategory.SHOPPING, shop("AMAZONIN"))
        assertEquals(DefaultCategory.GROCERIES, shop("ZEPTO MARK"))
        assertEquals(DefaultCategory.GROCERIES, shop("Swiggy Instamart"))
        assertEquals(DefaultCategory.FOOD, shop("Swiggy Ltd"))
        assertEquals(DefaultCategory.BILLS, shop("Bharat Con"))
        assertEquals(DefaultCategory.TRAVEL, shop("IRCTC CF"))
        assertEquals(DefaultCategory.RECHARGE, shop("Reliance Jio"))
        assertEquals(DefaultCategory.GROCERIES, shop("JioMart"))
        assertEquals(DefaultCategory.ENTERTAINMENT, shop("Amazon Prime"))
        assertEquals(DefaultCategory.FOOD, shop("zomato-order@ptybl"))
    }

    @Test
    fun `ordinary names aren't mistaken for shops`() {
        assertNull(shop("Olavakkode Stores"))
        assertNull(shop("Viola D"))
        assertNull(shop("Airtel Payments Bank"))
        assertNull(shop("ramesh@airtel"))
        assertNull(shop("Ramesh Kirana"))
    }
}
