package com.copper.capture.sms

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** Which entries bank SMS add to the ledger, and how doubles are kept out. Texts follow the samples' wording. */
class SmsEntriesTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val noon = Instant.parse("2026-12-21T06:30:00Z") // 12:00 in India

    private fun kotakUpi(amount: String, ref: String, to: String = "PERSON A") =
        "Sent Rs.$amount from Kotak Bank A/c X1111 to $to on 08-06-26. UPI Ref $ref. Not done by you? Tap https://kotak.bank.in/KBANKT/Fraud"

    private fun sms(body: String, at: Instant = noon, sender: String = "JD-KOTAKB-S") = IncomingSms(sender, body, at)

    private fun entries(vararg messages: IncomingSms, existing: List<Transaction> = emptyList()) =
        SmsEntries.newEntries(messages.toList(), existing, zone)

    @Test
    fun `a UPI payment becomes one entry on the bank's account, timed when the SMS arrived`() {
        val added = entries(sms(kotakUpi("427.00", "123456789012")))
        assertEquals(
            listOf(
                Transaction(
                    amount = Money(427_00),
                    direction = Direction.DEBIT,
                    accountId = DefaultAccount.KOTAK.id,
                    categoryId = null,
                    occurredAt = noon,
                    merchant = "PERSON A",
                    source = TransactionSource.SMS,
                    upiReference = "123456789012",
                ),
            ),
            added,
        )
    }

    @Test
    fun `OTPs, failed payments, unknown wording and other senders add nothing`() {
        val added = entries(
            sms("123456 is the OTP for Rs.500.00 at AMAZON. Do not share it - Kotak Bank"),
            sms("Txn at SPOTIFY SI via Kotak Bank Debit Card XX4444 on 22/08/2025 failed due to insufficient Balance"),
            sms("Rs.250.00 has been deducted from your Kotak Bank a/c X1111 towards a new charge"),
            sms(kotakUpi("10.00", "123456789012"), sender = "AX-SWIGGY"),
            sms(kotakUpi("10.00", "123456789012"), sender = "JM-FEDOTP-S"),
        )
        assertTrue(added.isEmpty())
    }

    @Test
    fun `the same SMS seen twice is saved once`() {
        val once = sms(kotakUpi("427.00", "123456789012"))
        assertEquals(1, entries(once, once).size)
    }

    @Test
    fun `a payment already in the ledger is not added again`() {
        val saved = entries(sms(kotakUpi("427.00", "123456789012"))).single().copy(id = 7)
        assertTrue(entries(sms(kotakUpi("427.00", "123456789012")), existing = listOf(saved)).isEmpty())
    }

    @Test
    fun `two payments of the same amount with different UPI numbers are both kept`() {
        val added = entries(
            sms(kotakUpi("10.00", "111111111111")),
            sms(kotakUpi("10.00", "222222222222"), at = noon.plusSeconds(20)),
        )
        assertEquals(2, added.size)
    }

    @Test
    fun `without a UPI number, the same amount within two minutes is the same payment`() {
        val card = "You've spent Rs.74.00 thru Kotak Bank Debit Card XX4444 at SPOTIFY on 13/02/2025 Avl bal 12,345.67"
        assertEquals(1, entries(sms(card), sms(card, at = noon.plusSeconds(90))).size)
        assertEquals(2, entries(sms(card), sms(card, at = noon.plusSeconds(600))).size)
    }

    @Test
    fun `an entry you added by hand moments before the SMS is not doubled`() {
        val byHand = Transaction(
            id = 3, amount = Money(427_00), direction = Direction.DEBIT, accountId = DefaultAccount.KOTAK.id,
            categoryId = 1, occurredAt = noon.minusSeconds(60),
        )
        assertTrue(entries(sms(kotakUpi("427.00", "123456789012")), existing = listOf(byHand)).isEmpty())
    }

    @Test
    fun `an ATM withdrawal takes money out of the bank and puts it in Cash, both as transfers`() {
        val atm = sms(
            "Rs 2500 withdrawn@ ICICI BA on 18AUG25 20:09 Bal Rs 12,345.67 Ref 123456789012. Not you? Call 1800 -Federal Bank",
            sender = "AD-FEDBNK-S",
        )
        val added = entries(atm)
        assertEquals(2, added.size)
        val (bank, cash) = added
        assertEquals(DefaultAccount.JUPITER.id, bank.accountId)
        assertEquals(Direction.DEBIT, bank.direction)
        assertEquals("ICICI BA", bank.merchant)
        assertEquals(DefaultAccount.CASH.id, cash.accountId)
        assertEquals(Direction.CREDIT, cash.direction)
        listOf(bank, cash).forEach {
            assertEquals(Money(2_500_00), it.amount)
            assertTrue(it.isTransfer)
            assertEquals(null, it.categoryId)
            assertEquals(SmsEntries.ATM_NOTE, it.note)
            assertEquals(TransactionSource.SMS, it.source)
        }
    }

    @Test
    fun `an ATM withdrawal already added from the widget that day only adds the bank side`() {
        val fromWidget = Transaction(
            id = 9, amount = Money(2_500_00), direction = Direction.CREDIT, accountId = DefaultAccount.CASH.id,
            categoryId = null, occurredAt = noon.minusSeconds(3 * 60 * 60), note = SmsEntries.ATM_NOTE,
            source = TransactionSource.WIDGET, isTransfer = true,
        )
        val atm = sms("Dear Customer,Rs.2500 debited from your A/c XX1111 via HDFC BANK L ATM on 13AUG2023 18:41:17.", sender = "VM-FEDBNK")
        val added = entries(atm, existing = listOf(fromWidget))
        assertEquals(listOf(DefaultAccount.JUPITER.id), added.map { it.accountId })
    }

    @Test
    fun `a reversal is money in, noted as a reversal, without the original payment's UPI number`() {
        val reversal = sms("Rs.22.00 is credited to Kotak Bank a/c no. 1111 on 23-08-24 as a reversal of debit transaction (UPI Ref no 123456789012).")
        val entry = entries(reversal).single()
        assertEquals(Direction.CREDIT, entry.direction)
        assertEquals(SmsEntries.REVERSAL_NOTE, entry.note)
        assertEquals(null, entry.upiReference)
        assertEquals(false, entry.isTransfer)
    }

    @Test
    fun `an SMS for money the Jupiter app already told Copper about adds nothing`() {
        fun credit(source: TransactionSource, at: Instant) = Transaction(
            amount = Money(500_00), direction = Direction.CREDIT, accountId = DefaultAccount.JUPITER.id,
            categoryId = null, occurredAt = at, source = source,
        )
        val notified = listOf(credit(TransactionSource.NOTIFICATION, noon).copy(id = 4, isTransfer = true))
        val bySms = credit(TransactionSource.SMS, noon.plusSeconds(8 * 60)).copy(upiReference = "123456789012")
        assertTrue(SmsEntries.alreadySaved(bySms, notified, zone))
        assertEquals(false, SmsEntries.alreadySaved(bySms.copy(occurredAt = noon.plusSeconds(11 * 60)), notified, zone))
    }

    @Test
    fun `an SMS for a payment already added from a statement adds nothing`() {
        fun fromStatement(ref: String?, at: Instant) = Transaction(
            amount = Money(427_00), direction = Direction.DEBIT, accountId = DefaultAccount.KOTAK.id, categoryId = null,
            occurredAt = at, source = TransactionSource.STATEMENT_IMPORT, upiReference = ref,
        )
        val message = sms(kotakUpi("427.00", "900000000003"))
        assertEquals(0, entries(message, existing = listOf(fromStatement("900000000003", noon.minusSeconds(3600)))).size)
        assertEquals(0, entries(message, existing = listOf(fromStatement(null, noon.minusSeconds(540)))).size)
        assertEquals(1, entries(message, existing = listOf(fromStatement(null, noon.minusSeconds(660)))).size)
    }
}
