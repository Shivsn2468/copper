package com.copper.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class DebtsTest {
    private val asha = Person(1, "Asha")
    private val ravi = Person(2, "Ravi")
    private var nextId = 1L

    private fun day(number: Int): Instant = Instant.parse("2027-01-%02dT06:00:00Z".format(number))

    private fun entry(
        rupees: Long,
        direction: Direction = Direction.DEBIT,
        day: Int = 1,
        person: Person = asha,
        kind: DebtKind = DebtKind.PAYMENT,
        isSpending: Boolean = false,
    ) = DebtEntry(nextId++, person.id, kind, Money(rupees * 100), direction, day(day), isSpending = isSpending)

    private fun payment(
        rupees: Long,
        direction: Direction = Direction.CREDIT,
        day: Int = 5,
        payee: String? = null,
        category: DefaultCategory? = null,
        id: Long = nextId++,
    ) = Transaction(id, Money(rupees * 100), direction, 1, category?.id, day(day), payee)

    private fun ask(entries: List<DebtEntry>, payment: Transaction, links: Map<String, Long> = emptyMap(), rejected: Set<Long> = emptySet()) =
        Debts.questions(listOf(asha, ravi), entries, links, rejected, listOf(payment)).map { it.person.name }

    // Totals

    @Test
    fun `money lent is in no total, and of a split bill only your share is`() {
        val lent = payment(500, Direction.DEBIT, category = DefaultCategory.FAMILY).copy(loan = Loan(Money(500_00), "Asha"))
        val dinner = payment(1_200, Direction.DEBIT, category = DefaultCategory.FOOD).copy(loan = Loan(Money(900_00), "Asha, Ravi"))
        val back = payment(300).copy(loan = Loan(Money(300_00), "Asha"))
        val items = listOf(lent, dinner, back)
        assertEquals(Totals(spent = Money(300_00), received = Money.ZERO), items.totals())
        assertEquals(listOf(CategorySpend(DefaultCategory.FOOD.id, Money(300_00))), items.spendingByCategory())
        assertFalse(lent.countsInTotals)
        assertTrue(dinner.countsInTotals)
    }

    @Test
    fun `paying a friend for your share is spending`() {
        val paid = payment(300, Direction.DEBIT, category = DefaultCategory.FOOD).copy(loan = Loan(Money.ZERO, "Asha"))
        assertEquals(Money(300_00), listOf(paid).totals().spent)
    }

    @Test
    fun `cash in hand still changes by the whole amount`() {
        val lent = payment(500, Direction.DEBIT).copy(loan = Loan(Money(500_00), "Asha"))
        assertEquals(Money(-500_00), listOf(lent).balanceOf(1))
    }

    @Test
    fun `money lent needs no sorting, but your share of a bill does, for its own amount`() {
        val lent = payment(500, Direction.DEBIT).copy(loan = Loan(Money(500_00), "Asha"))
        val dinner = payment(1_200, Direction.DEBIT).copy(loan = Loan(Money(900_00), "Asha"))
        assertFalse(Sorting.needsSorting(lent))
        assertEquals(Money(300_00), Sorting.groups(listOf(lent, dinner)).single().total)
    }

    // Balances

    @Test
    fun `a repayment clears the balance and a part of it leaves the rest`() {
        val loan = entry(500)
        assertEquals(Money(500_00), Debts.balance(listOf(loan)))
        assertEquals(Money(300_00), Debts.balance(listOf(loan, entry(200, Direction.CREDIT))))
        assertEquals(Money.ZERO, Debts.balance(listOf(loan, entry(500, Direction.CREDIT))))
        assertEquals(Money(-100_00), Debts.balance(listOf(loan, entry(600, Direction.CREDIT))))
    }

    @Test
    fun `money in covers what they owe, and all of it is borrowed when they owe nothing`() {
        val loan = listOf(entry(500))
        assertEquals(Money(200_00), Debts.suggested(Money(200_00), Direction.CREDIT, loan))
        assertEquals(Money(500_00), Debts.suggested(Money(700_00), Direction.CREDIT, loan))
        assertEquals(Money(700_00), Debts.suggested(Money(700_00), Direction.CREDIT, emptyList()))
        assertEquals(Money(700_00), Debts.suggested(Money(700_00), Direction.DEBIT, loan))
    }

    @Test
    fun `paying back is spending only for your share of what they paid`() {
        val share = entry(300, Direction.CREDIT, kind = DebtKind.THEY_PAID)
        val borrowed = entry(200, Direction.CREDIT)
        assertEquals(Money(300_00), Debts.shareToPay(listOf(share, borrowed)))
        assertEquals(
            listOf(LoanPart(1, Money(300_00), isSpending = true), LoanPart(1, Money(200_00))),
            Debts.parts(1, Money(500_00), Direction.DEBIT, listOf(share, borrowed)),
        )
        assertEquals(listOf(LoanPart(1, Money(100_00))), Debts.parts(1, Money(100_00), Direction.DEBIT, listOf(borrowed)))

        val paid = entry(300, isSpending = true)
        assertEquals(Money.ZERO, Debts.shareToPay(listOf(share, borrowed, paid)))
    }

    @Test
    fun `a share taken off what they owe you is not left to pay`() {
        val entries = listOf(entry(500), entry(300, Direction.CREDIT, kind = DebtKind.THEY_PAID))
        assertEquals(Money(200_00), Debts.balance(entries))
        assertEquals(Money.ZERO, Debts.shareToPay(entries))
    }

    // Splitting

    @Test
    fun `an equal split leaves odd paise with you`() {
        assertEquals(Money(300_00), Debts.equalShare(Money(1_200_00), 3))
        assertEquals(Money(333_33), Debts.equalShare(Money(1_000_00), 2))
    }

    @Test
    fun `changing the payment's amount keeps the split`() {
        val thirds = List(3) { Money(300_00) }
        assertEquals(List(3) { Money(250_00) }, Debts.rescaled(thirds, Money(1_200_00), Money(1_000_00)))
        // All lent stays all lent, even when it doesn't divide.
        val all = listOf(Money(100_00), Money(100_00), Money(100_00))
        assertEquals(Money(100_01), Money(Debts.rescaled(all, Money(300_00), Money(100_01)).sumOf { it.paise }))
        // The largest amount Copper takes doesn't overflow.
        assertEquals(listOf(Money.MAX_ENTRY), Debts.rescaled(listOf(Money.MAX_ENTRY), Money.MAX_ENTRY, Money.MAX_ENTRY))
    }

    // Repayments

    @Test
    fun `a debt is open since the balance last left zero`() {
        assertNull(Debts.openSince(emptyList()))
        val settled = listOf(entry(500, day = 1), entry(500, Direction.CREDIT, day = 3))
        assertNull(Debts.openSince(settled))
        assertEquals(day(8), Debts.openSince(settled + entry(100, day = 8) + entry(50, day = 9)))
        assertEquals(day(4), Debts.openSince(listOf(entry(500, day = 1), entry(700, Direction.CREDIT, day = 4))))
    }

    @Test
    fun `a linked name is asked about for any amount`() {
        val links = mapOf("asha test" to asha.id)
        assertEquals(listOf("Asha"), ask(listOf(entry(500)), payment(200, payee = "ASHA  TEST"), links))
        assertEquals(listOf("Asha"), ask(listOf(entry(500)), payment(700, payee = "Asha Test"), links))
    }

    @Test
    fun `a name that holds the person's name as a whole word is asked about`() {
        assertEquals(listOf("Asha"), ask(listOf(entry(500)), payment(200, payee = "ASHA TEST")))
        assertEquals(listOf("Asha"), ask(listOf(entry(500)), payment(200, payee = "asha.test@upi")))
        assertEquals(emptyList<String>(), ask(listOf(entry(500)), payment(200, payee = "NATASHA TEST")))
        // Linked to someone else: this isn't Asha.
        assertEquals(emptyList<String>(), ask(listOf(entry(500)), payment(200, payee = "ASHA TEST"), mapOf("asha test" to ravi.id)))
    }

    @Test
    fun `money without a name is asked about only for exactly what one person owes`() {
        assertEquals(listOf("Asha"), ask(listOf(entry(500), entry(300, person = ravi)), payment(500)))
        assertEquals(emptyList<String>(), ask(listOf(entry(500)), payment(499)))
        assertEquals(emptyList<String>(), ask(listOf(entry(500), entry(500, person = ravi)), payment(500)))
    }

    @Test
    fun `nothing is asked about older, sorted, transferred, rejected or wrong-way payments`() {
        val loan = listOf(entry(500, day = 4))
        val name = "Asha Test"
        assertEquals(emptyList<String>(), ask(loan, payment(500, day = 3, payee = name)))
        assertEquals(emptyList<String>(), ask(loan, payment(500, payee = name, category = DefaultCategory.SALARY)))
        assertEquals(emptyList<String>(), ask(loan, payment(500, payee = name).copy(isTransfer = true)))
        assertEquals(emptyList<String>(), ask(loan, payment(500, payee = name).copy(isIgnored = true)))
        assertEquals(emptyList<String>(), ask(loan, payment(500, Direction.DEBIT, payee = name)))
        assertEquals(emptyList<String>(), ask(loan, payment(500, payee = name, id = 900), rejected = setOf(900)))
        assertEquals(emptyList<String>(), ask(emptyList(), payment(500, payee = name)))
        assertEquals(listOf("Asha"), ask(loan, payment(500, payee = name, category = DefaultCategory.FAMILY_INCOME)))
    }

    @Test
    fun `when you owe them, a payment to them is asked about, but never one without a name`() {
        val borrowed = listOf(entry(500, Direction.CREDIT))
        assertEquals(listOf("Asha"), ask(borrowed, payment(500, Direction.DEBIT, payee = "Asha Test")))
        assertEquals(emptyList<String>(), ask(borrowed, payment(500, Direction.DEBIT)))
    }
}
