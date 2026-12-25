package com.copper.feature.transactions

import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Loan
import com.copper.core.model.Money
import com.copper.core.model.Rule
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class TransactionFormTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val now = Instant.parse("2026-12-21T04:05:42.500Z") // 09:35:42 IST
    private val categories = DefaultCategory.entries.map { it.toCategory() }

    @Test
    fun `a new entry starts as cash spending, now, to the minute`() {
        val form = TransactionForm.new(now, ist)
        assertEquals(Direction.DEBIT, form.direction)
        assertEquals(DefaultAccount.CASH.id, form.accountId)
        assertEquals(LocalDate.of(2026, 12, 21), form.date)
        assertEquals(LocalTime.of(9, 35), form.time)
        assertTrue(form.isNew)
        assertNull(form.toTransaction(ist))
    }

    @Test
    fun `money that is all lent needs no category, your share of a split bill does`() {
        val saved = TransactionForm.new(now, ist).copy(amountText = "1200").toTransaction(ist)!!.copy(id = 5)
        assertTrue(TransactionForm.from(saved, ist).needsCategory)
        val lent = TransactionForm.from(saved.copy(loan = Loan(saved.amount, "Asha")), ist)
        assertEquals(false, lent.needsCategory)
        assertEquals("the mark is kept through an edit", "Asha", lent.copy(note = "Books").toTransaction(ist)?.loan?.people)
        assertTrue(TransactionForm.from(saved.copy(loan = Loan(Money(900_00), "Asha")), ist).needsCategory)
    }

    @Test
    fun `a new entry from a widget button starts with its account and category picked`() {
        val form = TransactionForm.new(now, ist, DefaultAccount.CASH.id, DefaultCategory.GROCERIES.id)
        assertEquals(DefaultAccount.CASH.id, form.accountId)
        assertEquals(DefaultCategory.GROCERIES.id, form.categoryId)
        assertEquals(Direction.DEBIT, form.direction)
        assertTrue(form.isNew)
    }

    @Test
    fun `More in the quick-add sheet hands over the amount, received and note`() {
        val form = TransactionForm.new(
            now, ist, DefaultAccount.CASH.id, DefaultCategory.SALARY.id,
            amount = Money(12_350), direction = Direction.CREDIT, note = "From Ravi",
        )
        assertEquals("123.50", form.amountText)
        assertEquals(Direction.CREDIT, form.direction)
        assertEquals(DefaultCategory.SALARY.id, form.categoryId)
        assertEquals("From Ravi", form.note)
        assertEquals(Money(12_350), form.toTransaction(ist)?.amount)
    }

    @Test
    fun `saving builds a manual transaction in local time with blank text left out`() {
        val form = TransactionForm.new(now, ist).copy(
            amountText = "1,250.5",
            categoryId = DefaultCategory.GROCERIES.id,
            merchant = "  Ramesh Kirana ",
            note = "   ",
        )
        val saved = form.toTransaction(ist)!!
        assertEquals(Money(1_250_50), saved.amount)
        assertEquals(Instant.parse("2026-12-21T04:05:00Z"), saved.occurredAt)
        assertEquals("Ramesh Kirana", saved.merchant)
        assertNull(saved.note)
        assertEquals(TransactionSource.MANUAL, saved.source)
        assertEquals(0L, saved.id)
    }

    @Test
    fun `editing keeps the id, the source and fields the screen doesn't show`() {
        val original = Transaction(
            id = 42,
            amount = Money(899_00),
            direction = Direction.DEBIT,
            accountId = DefaultAccount.KOTAK.id,
            categoryId = DefaultCategory.SHOPPING.id,
            occurredAt = Instant.parse("2026-12-10T12:34:56.789Z"),
            merchant = "Flipkart",
            source = TransactionSource.SMS,
            upiReference = "412345678901",
            isTransfer = false,
            isIgnored = true,
        )
        val form = TransactionForm.from(original, ist)
        assertEquals("899", form.amountText)
        assertEquals(original, form.toTransaction(ist))

        val edited = form.copy(note = "Gift for Asha").toTransaction(ist)!!
        assertEquals(original.copy(note = "Gift for Asha"), edited)
    }

    @Test
    fun `switching to received drops a spending category, switching back keeps a matching one`() {
        val form = TransactionForm.new(now, ist).copy(categoryId = DefaultCategory.FOOD.id)
        val received = form.withDirection(Direction.CREDIT, categories)
        assertEquals(Direction.CREDIT, received.direction)
        assertNull(received.categoryId)

        val salary = received.copy(categoryId = DefaultCategory.SALARY.id)
        assertEquals(DefaultCategory.SALARY.id, salary.withDirection(Direction.CREDIT, categories).categoryId)
    }

    @Test
    fun `a bad amount cannot be saved`() {
        listOf("", "0", "12.345", "abc").forEach {
            assertNull(TransactionForm.new(now, ist).copy(amountText = it).toTransaction(ist))
        }
    }

    private fun bankPayment(category: DefaultCategory? = null) = Transaction(
        id = 7,
        amount = Money(250_00),
        direction = Direction.DEBIT,
        accountId = DefaultAccount.KOTAK.id,
        categoryId = category?.id,
        occurredAt = now,
        merchant = "Ramesh Kirana",
        source = TransactionSource.SMS,
    )

    @Test
    fun `moving an entry to another category offers to move all of that payee's`() {
        val form = TransactionForm.from(bankPayment(DefaultCategory.FOOD), ist).copy(categoryId = DefaultCategory.GROCERIES.id)
        assertEquals(
            NewPlace("Ramesh Kirana", DefaultCategory.GROCERIES.id, DefaultCategory.FOOD.id, Direction.DEBIT),
            form.newPlace(form.toTransaction(ist)!!),
        )
    }

    @Test
    fun `nothing is offered for the same category, no category, no name or a new entry`() {
        val same = TransactionForm.from(bankPayment(DefaultCategory.FOOD), ist).copy(note = "Lunch")
        assertNull(same.newPlace(same.toTransaction(ist)!!))
        val cleared = same.copy(categoryId = null)
        assertNull(cleared.newPlace(cleared.toTransaction(ist)!!))
        val nameless = same.copy(merchant = " ", categoryId = DefaultCategory.GROCERIES.id)
        assertNull(nameless.newPlace(nameless.toTransaction(ist)!!))
        val new = TransactionForm.new(now, ist).copy(amountText = "10", merchant = "Tea", categoryId = DefaultCategory.FOOD.id)
        assertNull(new.newPlace(new.toTransaction(ist)!!))
    }

    @Test
    fun `money between your own accounts is saved with no category`() {
        val form = TransactionForm.from(bankPayment(DefaultCategory.FOOD), ist).copy(isTransfer = true)
        val saved = form.toTransaction(ist)!!
        assertTrue(saved.isTransfer)
        assertNull(saved.categoryId)
        assertEquals(Rule.OWN_TRANSFER, form.newPlace(saved)?.target)
    }
}
