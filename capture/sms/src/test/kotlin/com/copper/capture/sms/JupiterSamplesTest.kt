package com.copper.capture.sms

import com.copper.capture.sms.Expect.debit
import com.copper.capture.sms.Expect.skipped
import com.copper.capture.sms.PaymentMethod.ATM
import com.copper.capture.sms.PaymentMethod.CARD
import com.copper.capture.sms.PaymentMethod.UPI
import com.copper.capture.sms.SkipReason.FAILED
import com.copper.capture.sms.SkipReason.MANDATE
import com.copper.capture.sms.SkipReason.NOT_MONEY
import org.junit.Test

/** Every masked Jupiter (Federal Bank) sample in `samples/jupiter.txt`, and what Copper should make of it. */
class JupiterSamplesTest {

    private val expected = mapOf(
        "jupiter-01" to debit("209.00", UPI, "PERSON A", upi = "900000000001"),
        "jupiter-02" to debit("1545", CARD, "AMAZONIN", reference = "900000000005"),
        "jupiter-03" to debit("8", CARD, "AMAZON", reference = "900000000006"),
        "jupiter-04" to debit("181.00", UPI, "PERSON D", upi = "900000000007"),
        "jupiter-05" to debit("617.00", UPI, "PERSON F", upi = "900000000010"),
        "jupiter-06" to debit("6344", CARD, "ZEPTO MARK", reference = "900000000013"),
        "jupiter-07" to debit("4762.50", CARD, "Bharat Con", reference = "900000000014"),
        "jupiter-08" to skipped(MANDATE),
        "jupiter-09" to skipped(NOT_MONEY),
        "jupiter-10" to skipped(MANDATE),
        "jupiter-11" to skipped(MANDATE),
        "jupiter-12" to skipped(FAILED),
        "jupiter-13" to skipped(NOT_MONEY),
        "jupiter-14" to debit("888.00", UPI, "PERSON J", upi = "900000000024"),
        "jupiter-15" to skipped(FAILED),
        "jupiter-16" to debit("8524", ATM, "ICICI BA", reference = "900000000025"),
        "jupiter-17" to debit("6942", ATM, "ICICI BA", reference = "900000000026"),
        "jupiter-18" to skipped(FAILED),
        "jupiter-19" to debit("3778", ATM, "ICICI BA", reference = "900000000027"),
        "jupiter-20" to skipped(NOT_MONEY),
        "jupiter-21" to debit("2196", CARD, "FLIPKART PAYMEN"),
        "jupiter-22" to skipped(NOT_MONEY),
        "jupiter-23" to skipped(FAILED),
        "jupiter-24" to skipped(NOT_MONEY),
        "jupiter-25" to debit("941", ATM, "HDFC BANK L"),
    )

    @Test
    fun `every Jupiter sample reads as expected`() {
        Expect.checkAll(Bank.JUPITER, SampleFile.load("jupiter.txt"), expected)
    }
}
