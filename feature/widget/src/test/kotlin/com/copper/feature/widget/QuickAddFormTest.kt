package com.copper.feature.widget

import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.TransactionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class QuickAddFormTest {
    private val now = Instant.parse("2026-12-21T04:05:42.500Z") // 09:35:42 IST
    private val categories = DefaultCategory.entries.map { it.toCategory() }
    private val cash = DefaultAccount.CASH.id

    @Test
    fun `a button's entry is cash spending in its category, now to the minute, from the widget`() {
        val form = QuickAddForm(categoryId = DefaultCategory.FOOD.id).withAmountText("50")!!
        val saved = form.toTransaction(cash, now)!!
        assertEquals(Money(5_000), saved.amount)
        assertEquals(Direction.DEBIT, saved.direction)
        assertEquals(cash, saved.accountId)
        assertEquals(DefaultCategory.FOOD.id, saved.categoryId)
        assertEquals(Instant.parse("2026-12-21T04:05:00Z"), saved.occurredAt)
        assertEquals(TransactionSource.WIDGET, saved.source)
        assertNull(saved.note)
        assertNull(saved.merchant)
    }

    @Test
    fun `an empty, zero or too large amount cannot be saved`() {
        listOf("", "0", "0.00", ".", "100000001").forEach { text ->
            assertNull(text, QuickAddForm().withAmountText(text)!!.toTransaction(cash, now))
        }
        assertEquals(Money.MAX_ENTRY, QuickAddForm().withAmountText("100000000")!!.toTransaction(cash, now)!!.amount)
    }

    @Test
    fun `only digits, commas and one point can be typed`() {
        val form = QuickAddForm().withAmountText("1,250.5")!!
        assertEquals(Money(1_25_050), form.amount)
        assertNull(form.withAmountText("12a"))
        assertNull(form.withAmountText("1.2.3"))
        assertNull(form.withAmountText("-5"))
        assertNull(form.withAmountText("12345678901234567"))
    }

    @Test
    fun `the plus button can save money received with a note, trimmed`() {
        val form = QuickAddForm()
            .withDirection(Direction.CREDIT, categories)
            .withCategory(DefaultCategory.OTHER_INCOME.id)
            .withNote("  From Ravi ")
            .withAmountText("200")!!
        val saved = form.toTransaction(cash, now)!!
        assertEquals(Direction.CREDIT, saved.direction)
        assertEquals(DefaultCategory.OTHER_INCOME.id, saved.categoryId)
        assertEquals("From Ravi", saved.note)
    }

    @Test
    fun `no category is fine, and tapping the chosen one again clears it`() {
        val picked = QuickAddForm().withCategory(DefaultCategory.GROCERIES.id)
        assertEquals(DefaultCategory.GROCERIES.id, picked.categoryId)
        val cleared = picked.withCategory(DefaultCategory.GROCERIES.id)
        assertNull(cleared.categoryId)
        assertNull(cleared.withAmountText("75")!!.toTransaction(cash, now)!!.categoryId)
    }

    @Test
    fun `switching to received drops a spending category and offers only income ones`() {
        val form = QuickAddForm(categoryId = DefaultCategory.FOOD.id).withDirection(Direction.CREDIT, categories)
        assertNull(form.categoryId)
        assertEquals(DefaultCategory.entries.filter { it.id >= 101 }.map { it.id }, form.choices(categories).map { it.id })
        val back = QuickAddForm(categoryId = DefaultCategory.FOOD.id).withDirection(Direction.DEBIT, categories)
        assertEquals(DefaultCategory.FOOD.id, back.categoryId)
    }

    @Test
    fun `archived categories are not offered`() {
        val withArchived = categories.map { if (it.id == DefaultCategory.FUEL.id) it.copy(archived = true) else it }
        val offered = QuickAddForm().choices(withArchived).map { it.id }
        assertEquals(false, DefaultCategory.FUEL.id in offered)
        assertEquals(true, DefaultCategory.FOOD.id in offered)
    }

    @Test
    fun `a note is kept to 200 characters`() {
        assertEquals(QuickAddForm.NOTE_LIMIT, QuickAddForm().withNote("x".repeat(300)).note.length)
    }

    @Test
    fun `an ATM withdrawal is cash coming in as a transfer, with no category`() {
        val form = QuickAddForm(categoryId = DefaultCategory.FOOD.id).withAtm().withAmountText("2000")!!
        assertNull(form.categoryId)
        assertEquals(emptyList<Long>(), form.choices(categories).map { it.id })
        val saved = form.toTransaction(cash, now, atmNote = "ATM withdrawal")!!
        assertEquals(Money(2_000_00), saved.amount)
        assertEquals(Direction.CREDIT, saved.direction)
        assertEquals(cash, saved.accountId)
        assertEquals(true, saved.isTransfer)
        assertEquals(false, saved.countsInTotals)
        assertNull(saved.categoryId)
        assertEquals("ATM withdrawal", saved.note)
        assertEquals(TransactionSource.WIDGET, saved.source)
    }

    @Test
    fun `an ATM withdrawal keeps your own note`() {
        val form = QuickAddForm().withAtm().withNote(" Kotak, MG Road ").withAmountText("500")!!
        assertEquals("Kotak, MG Road", form.toTransaction(cash, now, atmNote = "ATM withdrawal")!!.note)
    }

    @Test
    fun `leaving ATM for spent or received is an ordinary entry again`() {
        val form = QuickAddForm().withAtm().withDirection(Direction.DEBIT, categories).withAmountText("80")!!
        assertEquals(false, form.atm)
        val saved = form.toTransaction(cash, now, atmNote = "ATM withdrawal")!!
        assertEquals(Direction.DEBIT, saved.direction)
        assertEquals(false, saved.isTransfer)
        assertNull(saved.note)
    }

    @Test
    fun `a counted amount may be zero, but not empty or nonsense`() {
        assertEquals(Money.ZERO, QuickAddForm().withAmountText("0")!!.counted)
        assertEquals(Money.ZERO, QuickAddForm().withAmountText("0.00")!!.counted)
        assertEquals(Money(1_250_00), QuickAddForm().withAmountText("1,250")!!.counted)
        assertNull(QuickAddForm().counted)
        assertNull(QuickAddForm().withAmountText(".")!!.counted)
        assertNull(QuickAddForm().withAmountText("100000001")!!.counted)
    }
}
