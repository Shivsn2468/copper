package com.copper.feature.lending

import com.copper.core.model.DebtEntry
import com.copper.core.model.DebtKind
import com.copper.core.model.Direction
import com.copper.core.model.Loan
import com.copper.core.model.LoanPart
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MarkFormTest {
    private val asha = 1L
    private val ravi = 2L
    private val at = Instant.parse("2027-01-05T06:00:00Z")

    private fun rupees(amount: Long) = Money(amount * 100)

    private fun out(amount: Long) = MarkForm(rupees(amount), Direction.DEBIT)

    private fun into(amount: Long) = MarkForm(rupees(amount), Direction.CREDIT)

    private fun entry(amount: Long, direction: Direction = Direction.DEBIT, kind: DebtKind = DebtKind.PAYMENT, person: Long = asha, payment: Long? = null, id: Long = 1) =
        DebtEntry(id, person, kind, rupees(amount), direction, at, payment)

    @Test
    fun `one person gets all of it, and splitting leaves half with you`() {
        val lent = out(500).toggle(asha, emptyList())
        assertEquals(listOf(LoanPart(asha, rupees(500))), lent.parts(emptyMap()))
        assertEquals(Money.ZERO, lent.left)
        val split = lent.withMe(true)
        assertEquals(listOf(LoanPart(asha, rupees(250))), split.parts(emptyMap()))
        assertEquals(rupees(250), split.left)
    }

    @Test
    fun `a bill for four leaves you a quarter`() {
        val split = out(1_200).toggle(1, emptyList()).toggle(2, emptyList()).toggle(3, emptyList())
        assertTrue(split.withMe)
        assertEquals(listOf(rupees(300), rupees(300), rupees(300)), split.parts(emptyMap())!!.map { it.amount })
        assertEquals(rupees(300), split.left)
        // Taking someone out shares it out again.
        assertEquals(rupees(400), split.toggle(3, emptyList()).left)
    }

    @Test
    fun `without you in it, odd paise go to the first and nothing is left over`() {
        val all = out(100).toggle(1, emptyList()).toggle(2, emptyList()).toggle(3, emptyList()).withMe(false)
        assertEquals(listOf(Money(33_34), Money(33_33), Money(33_33)), all.parts(emptyMap())!!.map { it.amount })
        assertEquals(Money.ZERO, all.left)
    }

    @Test
    fun `parts can be typed, but not more than the payment or nothing at all`() {
        val split = out(1_000).toggle(asha, emptyList()).toggle(ravi, emptyList())
        assertEquals(rupees(300), split.type(asha, "400").type(ravi, "300").left)
        val tooMuch = split.type(asha, "800").type(ravi, "300")
        assertTrue(tooMuch.tooMuch)
        assertNull(tooMuch.parts(emptyMap()))
        assertFalse(split.type(asha, "").isValid)
        assertFalse(split.type(asha, "0").isValid)
        assertFalse(out(1_000).isValid)
    }

    @Test
    fun `money in is from one person and covers what they owe first`() {
        val owing = listOf(entry(500))
        val back = into(700).toggle(asha, owing)
        assertEquals(rupees(500), back.partOf(asha))
        assertEquals(rupees(200), back.left)
        assertEquals(Money.ZERO, back.balanceAfter(asha, owing))
        assertEquals(rupees(-200), back.type(asha, "700").balanceAfter(asha, owing))
        assertEquals(listOf(ravi), back.toggle(ravi, emptyList()).chosen)
        assertEquals("they owed nothing, so you borrowed it", rupees(700), back.toggle(ravi, emptyList()).partOf(ravi))
    }

    @Test
    fun `paying for your share is kept apart, unless you say it isn't spending`() {
        val histories = mapOf(asha to listOf(entry(300, Direction.CREDIT, DebtKind.THEY_PAID)))
        val pay = out(500).toggle(asha, histories.getValue(asha))
        assertEquals(rupees(300), pay.shareIn(histories))
        assertEquals(listOf(LoanPart(asha, rupees(300), isSpending = true), LoanPart(asha, rupees(200))), pay.parts(histories))
        assertEquals(listOf(LoanPart(asha, rupees(500))), pay.copy(countShare = false).parts(histories))
    }

    @Test
    fun `an earlier mark comes back as it was`() {
        val payment = Transaction(7, rupees(1_200), Direction.DEBIT, 1, null, at)
        val marks = listOf(entry(400, person = ravi, payment = 7, id = 5), entry(300, payment = 7, id = 6))
        val form = MarkForm.of(payment, marks)
        assertEquals(listOf(ravi, asha), form.chosen)
        assertTrue(form.withMe)
        assertEquals(rupees(500), form.left)
        assertFalse(MarkForm.of(payment, listOf(entry(1_200, payment = 7))).withMe)
    }

    @Test
    fun `payments to pick start with the one that settles it, then theirs, and leave out what can't be`() {
        fun payment(id: Long, amount: Long, direction: Direction = Direction.CREDIT, payee: String? = null) =
            Transaction(id, rupees(amount), direction, 1, null, at.plusSeconds(id), payee)
        val all = listOf(
            payment(9, 90, payee = "Test Shop"),
            payment(8, 80, payee = "ASHA TEST"),
            payment(7, 500),
            payment(6, 60).copy(loan = Loan(rupees(60), "Ravi")),
            payment(5, 50).copy(isTransfer = true),
            payment(4, 40, payee = "Linked Name").copy(isTransfer = true),
            payment(3, 500, Direction.DEBIT),
        )
        assertEquals(listOf(7L, 8L, 4L, 9L, 3L), paymentsToPick(all, asha, "Asha", rupees(500), mapOf("linked name" to asha)).map { it.id })
    }
}
