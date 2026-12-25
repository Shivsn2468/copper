package com.copper.capture.sms

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Adding payments from earlier in the year. Texts follow the samples' wording. */
class OlderPaymentsTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val year = OlderPayments.period(LocalDate.of(2026, 12, 25))

    private fun upi(at: String, ref: String) = IncomingSms(
        "JD-KOTAKB-S",
        "Sent Rs.100.00 from Kotak Bank A/c X1111 to PERSON A on 08-06-26. UPI Ref $ref. Not done by you? Tap https://kotak.bank.in/KBANKT/Fraud",
        Instant.parse(at),
    )

    @Test
    fun `covers 1 January to the end of last month`() {
        assertEquals(OlderPayments.Period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 30)), year)
    }

    @Test
    fun `in January it covers the whole year before`() {
        assertEquals(
            OlderPayments.Period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
            OlderPayments.period(LocalDate.of(2027, 1, 10)),
        )
    }

    @Test
    fun `only payments inside the period are added, by the date in India`() {
        val messages = listOf(
            upi("2025-12-31T18:29:59Z", "111111111111"), // 31 Dec, 23:59:59
            upi("2025-12-31T18:30:00Z", "222222222222"), // 1 Jan, 00:00
            upi("2026-11-30T18:29:59Z", "333333333333"), // 30 Nov, 23:59:59
            upi("2026-11-30T18:30:00Z", "444444444444"), // 1 Dec, 00:00
        )
        val added = OlderPayments.newEntries(messages, emptyList(), year, zone)
        assertEquals(listOf("222222222222", "333333333333"), added.map { it.upiReference })
    }

    @Test
    fun `adding them a second time adds nothing`() {
        val messages = listOf(upi("2026-03-05T06:30:00Z", "111111111111"), upi("2026-03-05T06:31:00Z", "222222222222"))
        val saved = OlderPayments.newEntries(messages, emptyList(), year, zone).mapIndexed { i, t -> t.copy(id = i + 1L) }
        assertEquals(2, saved.size)
        assertTrue(OlderPayments.newEntries(messages, saved, year, zone).isEmpty())
    }

    @Test
    fun `an old ATM withdrawal leaves cash in hand alone`() {
        val atm = IncomingSms(
            "AD-FEDBNK-S",
            "Rs 2500 withdrawn@ ICICI BA on 18AUG25 20:09 Bal Rs 12,345.67 Ref 123456789012. Not you? Call 1800 -Federal Bank",
            Instant.parse("2026-02-10T06:30:00Z"),
        )
        val entry = OlderPayments.newEntries(listOf(atm), emptyList(), year, zone).single()
        assertEquals(DefaultAccount.JUPITER.id, entry.accountId)
        assertEquals(Direction.DEBIT, entry.direction)
        assertTrue(entry.isTransfer)
    }
}
