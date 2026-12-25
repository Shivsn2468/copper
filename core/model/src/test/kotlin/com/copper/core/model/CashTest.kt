package com.copper.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class CashTest {
    private val cash = DefaultAccount.CASH.id
    private val kotak = DefaultAccount.KOTAK.id
    private val at = Instant.parse("2026-12-21T04:05:42.500Z")

    private fun entry(
        rupees: Long,
        direction: Direction = Direction.DEBIT,
        account: Long = cash,
        isTransfer: Boolean = false,
        isIgnored: Boolean = false,
    ) = Transaction(
        amount = Money(rupees * 100),
        direction = direction,
        accountId = account,
        categoryId = null,
        occurredAt = at,
        isTransfer = isTransfer,
        isIgnored = isIgnored,
    )

    @Test
    fun `money in adds and money out takes away`() {
        val entries = listOf(
            entry(2_000, Direction.CREDIT, isTransfer = true), // ATM withdrawal
            entry(50),
            entry(20),
            entry(100, Direction.CREDIT), // cash received
        )
        assertEquals(Money(2_030_00), entries.balanceOf(cash))
    }

    @Test
    fun `transfers count but ignored entries never do`() {
        val entries = listOf(
            entry(500, Direction.CREDIT, isTransfer = true),
            entry(300, Direction.CREDIT, isIgnored = true),
            entry(40, isIgnored = true),
            entry(60, isTransfer = true),
        )
        assertEquals(Money(440_00), entries.balanceOf(cash))
    }

    @Test
    fun `other accounts are left out`() {
        val entries = listOf(entry(1_000, Direction.CREDIT, account = kotak), entry(70, account = kotak), entry(30))
        assertEquals(Money(-30_00), entries.balanceOf(cash))
    }

    @Test
    fun `no entries is zero`() {
        assertEquals(Money.ZERO, emptyList<Transaction>().balanceOf(cash))
    }

    @Test
    fun `counting more cash than expected adds the difference as a transfer`() {
        val count = cashCountEntry(counted = Money(1_250_00), current = Money(1_000_00), cash, at, "Cash count", TransactionSource.WIDGET)!!
        assertEquals(Money(250_00), count.amount)
        assertEquals(Direction.CREDIT, count.direction)
        assertEquals(cash, count.accountId)
        assertEquals(true, count.isTransfer)
        assertEquals(false, count.countsInTotals)
        assertNull(count.categoryId)
        assertEquals("Cash count", count.note)
        assertEquals(TransactionSource.WIDGET, count.source)
        assertEquals(Instant.parse("2026-12-21T04:05:00Z"), count.occurredAt)
    }

    @Test
    fun `counting less cash than expected takes the difference away`() {
        val count = cashCountEntry(counted = Money(300_00), current = Money(450_50), cash, at, null, TransactionSource.MANUAL)!!
        assertEquals(Money(150_50), count.amount)
        assertEquals(Direction.DEBIT, count.direction)
    }

    @Test
    fun `after a count the balance is exactly what you counted`() {
        val before = listOf(entry(2_000, Direction.CREDIT, isTransfer = true), entry(75), entry(30, isIgnored = true))
        listOf(0L, 1L, 1_925_00L, 5_000_00L).forEach { paise ->
            val count = cashCountEntry(Money(paise), before.balanceOf(cash), cash, at, null, TransactionSource.WIDGET)
            assertEquals(Money(paise), (before + listOfNotNull(count)).balanceOf(cash))
        }
    }

    @Test
    fun `a count that already matches adds nothing, and an empty wallet works from a negative balance`() {
        assertNull(cashCountEntry(Money(500_00), Money(500_00), cash, at, null, TransactionSource.WIDGET))
        val fromNegative = cashCountEntry(Money.ZERO, Money(-40_00), cash, at, null, TransactionSource.WIDGET)!!
        assertEquals(Money(40_00), fromNegative.amount)
        assertEquals(Direction.CREDIT, fromNegative.direction)
    }

    @Test
    fun `the cash account is found by its key, whatever its id`() {
        assertEquals(cash, DefaultAccount.entries.map { it.toAccount() }.cashAccountId())
        assertEquals(42L, listOf(Account(42, "cash", "Wallet", AccountKind.CASH)).cashAccountId())
        assertEquals(cash, emptyList<Account>().cashAccountId())
    }

    @Test
    fun `a negative count is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            cashCountEntry(Money(-1), Money.ZERO, cash, at, null, TransactionSource.WIDGET)
        }
    }
}
