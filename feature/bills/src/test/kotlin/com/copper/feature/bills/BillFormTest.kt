package com.copper.feature.bills

import com.copper.core.model.Bill
import com.copper.core.model.Money
import com.copper.core.model.Repeats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BillFormTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val form = BillForm(name = " Rent ", amount = "10,000", day = "31", month = 12)

    @Test
    fun `a full form becomes a bill`() {
        val bill = form.toBill(0, today)!!
        assertEquals("Rent", bill.name)
        assertEquals(Money(10_000_00), bill.amount)
        assertEquals(31, bill.dueDay)
        assertEquals(form.copy(name = "Rent", amount = "10000"), BillForm.of(bill))
    }

    @Test
    fun `a name, an amount and a real day are needed`() {
        assertNull(form.copy(name = " ").toBill(0, today))
        listOf("", "0", "abc", "-5").forEach { assertNull(it, form.copy(amount = it).toBill(0, today)) }
        listOf("", "0", "32").forEach { assertNull(it, form.copy(day = it).toBill(0, today)) }
    }

    @Test
    fun `only a changing amount may be left empty, and it still can't be nonsense`() {
        assertNull(form.copy(amount = "", amountChanges = true).toBill(0, today)!!.amount)
        assertNull(form.copy(amount = "abc", amountChanges = true).toBill(0, today))
    }

    private fun bill(day: Int, repeats: Repeats = Repeats.MONTHLY, from: YearMonth = YearMonth.of(2026, 12)) =
        Bill(1, "Test", Money(100), repeats = repeats, from = from, dueDay = day)

    @Test
    fun `a new bill starts at its next due date`() {
        assertEquals(YearMonth.of(2027, 1), firstMonth(bill(5), 5, null, today))
        assertEquals(YearMonth.of(2026, 12), firstMonth(bill(31), 5, null, today))
        assertEquals(YearMonth.of(2027, 5), firstMonth(bill(5, Repeats.YEARLY), 5, null, today))
        assertEquals(YearMonth.of(2026, 12), firstMonth(bill(25, Repeats.YEARLY), 12, null, today))
        assertEquals(YearMonth.of(2027, 12), firstMonth(bill(24, Repeats.YEARLY), 12, null, today))
    }

    @Test
    fun `changing the day keeps the months a bill has, changing how it repeats starts again`() {
        val earlier = bill(5, from = YearMonth.of(2026, 9))
        assertEquals(earlier.from, firstMonth(bill(20), 1, earlier, today))
        assertEquals(YearMonth.of(2027, 3), firstMonth(bill(20, Repeats.YEARLY), 3, earlier, today))
        val yearly = bill(5, Repeats.YEARLY, YearMonth.of(2026, 3))
        assertEquals(yearly.from, firstMonth(bill(9, Repeats.YEARLY), 3, yearly, today))
        assertEquals(YearMonth.of(2027, 4), firstMonth(bill(9, Repeats.YEARLY), 4, yearly, today))
        assertEquals(YearMonth.of(2027, 1), firstMonth(bill(9), 3, yearly, today))
    }
}
