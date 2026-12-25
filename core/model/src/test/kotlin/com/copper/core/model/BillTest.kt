package com.copper.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BillTest {
    private fun day(text: String) = LocalDate.parse(text)
    private fun month(text: String) = YearMonth.parse(text)

    private fun bill(dueDay: Int, from: String = "2027-01", repeats: Repeats = Repeats.MONTHLY) =
        Bill(id = 1, name = "Test bill", amount = Money(100_00), repeats = repeats, from = month(from), dueDay = dueDay)

    @Test
    fun `the 31st moves to the last day of a short month and comes back`() {
        val bill = bill(31)
        assertEquals(
            listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31").map(::day),
            generateSequence(bill.from, bill::monthAfter).take(5).map(bill::dueIn).toList(),
        )
        assertEquals(day("2028-02-29"), bill.dueIn(month("2028-02")))
    }

    @Test
    fun `a yearly bill on 29 February is due on the 28th in ordinary years`() {
        val bill = bill(29, from = "2028-02", repeats = Repeats.YEARLY)
        assertEquals(day("2028-02-29"), bill.dueIn(bill.from))
        assertEquals(day("2029-02-28"), bill.dueIn(bill.monthAfter(bill.from)))
    }

    @Test
    fun `every day belongs to exactly one due date, ten days early at most`() {
        val bill = bill(5)
        assertEquals(month("2027-01"), bill.monthFor(day("2026-12-01"))) // before the first: the first
        assertEquals(month("2027-01"), bill.monthFor(day("2027-01-25")))
        assertEquals(month("2027-02"), bill.monthFor(day("2027-01-26")))
        assertEquals(month("2027-02"), bill.monthFor(day("2027-02-20")))
        listOf(1, 15, 28, 29, 30, 31).map { bill(it) }.forEach { each ->
            var last = each.from
            generateSequence(day("2027-01-01")) { it.plusDays(1) }.take(800).forEach { date ->
                val now = each.monthFor(date)
                assertTrue(now == last || now == each.monthAfter(last))
                last = now
            }
        }
    }

    @Test
    fun `a yearly bill waits a year for its next date`() {
        val bill = bill(10, from = "2027-03", repeats = Repeats.YEARLY)
        assertEquals(month("2027-03"), bill.monthFor(day("2028-02-28")))
        assertEquals(month("2028-03"), bill.monthFor(day("2028-02-29")))
    }

    @Test
    fun `a new bill starts at the next time its day comes round`() {
        assertEquals(month("2026-12"), Bill.firstMonth(day("2026-12-25"), 25))
        assertEquals(month("2027-01"), Bill.firstMonth(day("2026-12-25"), 24))
        assertEquals(month("2027-02"), Bill.firstMonth(day("2027-02-28"), 31))
    }

    @Test
    fun `once paid, the next date is the one after`() {
        val bill = bill(5)
        val today = day("2027-01-04")
        val open = bill.status(emptyList(), today)
        assertFalse(open.isPaid)
        assertEquals(day("2027-01-05"), open.nextDue)
        val others = BillMonth(2, month("2027-01"), paidOn = today)
        assertFalse(bill.status(listOf(others), today).isPaid)
        val paid = bill.status(listOf(others, BillMonth(1, month("2027-01"), paidOn = today)), today)
        assertTrue(paid.isPaid)
        assertEquals(day("2027-02-05"), paid.nextDue)
        // Being reminded isn't being paid.
        assertFalse(bill.status(listOf(BillMonth(1, month("2027-01"), reminded = true)), today).isPaid)
    }

    @Test
    fun `only a changing bill may have no amount`() {
        assertThrows(IllegalArgumentException::class.java) { bill(5).copy(amount = null) }
        assertEquals(null, bill(5).copy(amount = null, amountChanges = true).amount)
    }
}
