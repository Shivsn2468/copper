package com.copper.core.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** Kotak money out matched with Jupiter money in. */
class OwnTransfersTest {

    private val noon = Instant.parse("2026-12-21T06:30:00Z")
    private val kinds = DefaultCategory.entries.associate { it.id to it.kind }

    private fun out(id: Long, minutes: Long = 0, payee: String? = "Someone", paise: Long = 500_00) = Transaction(
        id = id, amount = Money(paise), direction = Direction.DEBIT, accountId = DefaultAccount.KOTAK.id, categoryId = null,
        occurredAt = noon.plusSeconds(minutes * 60), merchant = payee, source = TransactionSource.SMS, upiReference = "412345678901",
    )

    private fun into(id: Long, minutes: Long = 0, paise: Long = 500_00) = Transaction(
        id = id, amount = Money(paise), direction = Direction.CREDIT, accountId = DefaultAccount.JUPITER.id, categoryId = null,
        occurredAt = noon.plusSeconds(minutes * 60), source = TransactionSource.NOTIFICATION,
    )

    private fun match(vararg all: Transaction, new: Set<Long> = all.map { it.id }.toSet(), rules: List<Rule> = emptyList()) =
        OwnTransfers.match(all.toList(), new, rules, kinds)

    private fun rule(target: Long) =
        Rule(type = RuleType.MERCHANT, categoryId = target, origin = RuleOrigin.LEARNED, pattern = "someone")

    @Test
    fun `the same amount within five minutes is one transfer, whichever came first`() {
        assertEquals(setOf(1L, 2L), match(out(1), into(2, minutes = 5)))
        assertEquals(setOf(1L, 2L), match(into(1), out(2, minutes = 5)))
        assertEquals(setOf(1L, 2L), match(out(1), into(2), new = setOf(2)))
    }

    @Test
    fun `another amount or a longer gap is not`() {
        assertEquals(emptySet<Long>(), match(out(1), into(2, paise = 500_01)))
        assertEquals(emptySet<Long>(), match(out(1), into(2, minutes = 6)))
    }

    @Test
    fun `a payment to a shop or payee Copper can sort is spending`() {
        assertEquals(emptySet<Long>(), match(out(1, payee = "SWIGGY"), into(2)))
        assertEquals(emptySet<Long>(), match(out(1), into(2), rules = listOf(rule(DefaultCategory.FOOD.id))))
        assertEquals(emptySet<Long>(), match(out(1).copy(categoryId = DefaultCategory.FOOD.id), into(2)))
        assertEquals(emptySet<Long>(), match(out(1).copy(isIgnored = true), into(2)))
    }

    @Test
    fun `a payee marked as your own account still gets its other half`() {
        val own = listOf(rule(Rule.OWN_TRANSFER))
        assertEquals(setOf(1L, 2L), match(out(1), into(2), rules = own))
        assertEquals(setOf(1L, 2L), match(out(1).copy(isTransfer = true, upiReference = null), into(2), new = setOf(2), rules = own))
        assertEquals("marked by hand", setOf(1L, 2L), match(out(1).copy(isTransfer = true), into(2), new = setOf(2)))
    }

    @Test
    fun `a payment marked with a person is never your own transfer`() {
        assertEquals(emptySet<Long>(), match(out(1).copy(loan = Loan(Money(500_00), "Asha")), into(2)))
        assertEquals(emptySet<Long>(), match(out(1), into(2).copy(loan = Loan(Money(500_00), "Asha"))))
    }

    @Test
    fun `an ATM withdrawal is never the other half`() {
        assertEquals(emptySet<Long>(), match(out(1).copy(isTransfer = true, upiReference = null), into(2)))
    }

    @Test
    fun `each payment has only one other half, the nearest in time`() {
        assertEquals(setOf(2L, 3L), match(out(1), out(2, minutes = 3), into(3, minutes = 4)))
        assertEquals("the first credit already has it", emptySet<Long>(),
            match(out(1).copy(isTransfer = true), into(2).copy(isTransfer = true), into(3, minutes = 3), new = setOf(3)))
    }

    @Test
    fun `entries that were already there are not matched again, so undoing sticks`() {
        assertEquals(emptySet<Long>(), match(out(1), into(2), into(3, minutes = 60), new = setOf(3)))
        assertEquals("a credit you gave a category", emptySet<Long>(),
            match(out(1), into(2).copy(categoryId = DefaultCategory.SALARY.id), new = setOf(1)))
    }

    @Test
    fun `only Kotak to Jupiter, and only credits read from the notification`() {
        assertEquals(emptySet<Long>(), match(out(1).copy(accountId = DefaultAccount.JUPITER.id), into(2)))
        assertEquals(emptySet<Long>(), match(out(1), into(2).copy(accountId = DefaultAccount.KOTAK.id)))
        assertEquals(emptySet<Long>(), match(out(1), into(2).copy(source = TransactionSource.MANUAL)))
    }
}
