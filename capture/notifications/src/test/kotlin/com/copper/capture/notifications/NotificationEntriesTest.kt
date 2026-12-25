package com.copper.capture.notifications

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** What a notification adds to the ledger, and how doubles are kept out. */
class NotificationEntriesTest {

    private val noon = Instant.parse("2026-12-21T06:30:00Z")

    private fun credited(at: Instant = noon, rupees: Int = 500) =
        PaymentNotification("Money Credited 🎉", "You've just received ₹$rupees.0 in your account", at.toEpochMilli())

    private fun entry(at: Instant = noon, vararg existing: Transaction) =
        NotificationEntries.newEntry(credited(at), existing.toList())

    @Test
    fun `money received becomes one unsorted credit in Jupiter, with no name`() {
        assertEquals(
            Transaction(
                amount = Money(500_00),
                direction = Direction.CREDIT,
                accountId = DefaultAccount.JUPITER.id,
                categoryId = null,
                occurredAt = noon,
                source = TransactionSource.NOTIFICATION,
            ),
            entry(),
        )
    }

    @Test
    fun `the same notification posted again adds nothing`() {
        val saved = entry()!!.copy(id = 1)
        assertNull(entry(noon, saved))
        assertNull(entry(noon.plusSeconds(90), saved))
        assertNull("also once you sorted it", entry(noon, saved.copy(categoryId = 101)))
        assertNull("also once it was matched as a transfer", entry(noon, saved.copy(isTransfer = true)))
    }

    @Test
    fun `later money, another amount, money out or another account is a different payment`() {
        val saved = entry()!!.copy(id = 1)
        assertNotNull(entry(noon.plusSeconds(180), saved))
        assertNotNull(entry(noon, saved.copy(amount = Money(501_00))))
        assertNotNull(entry(noon, saved.copy(direction = Direction.DEBIT)))
        assertNotNull(entry(noon, saved.copy(accountId = DefaultAccount.KOTAK.id)))
    }

    @Test
    fun `a bank SMS for the same money that came first is the record`() {
        val sms = entry()!!.copy(id = 1, source = TransactionSource.SMS, upiReference = "412345678901")
        assertNull(entry(noon.plusSeconds(9 * 60), sms))
        assertNotNull(entry(noon.plusSeconds(11 * 60), sms))
    }

    @Test
    fun `the time is the app's own if it makes sense, else when Android showed it`() {
        val shown = 1_000_000_000_000
        assertEquals(shown - 5_000, paidAt(shown - 5_000, shown))
        assertEquals(shown, paidAt(0, shown))
        assertEquals(shown, paidAt(shown + 1, shown))
        assertEquals(shown, paidAt(shown - 25 * 60 * 60 * 1000L, shown))
    }
}
