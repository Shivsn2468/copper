package com.copper.capture.sms

import com.copper.capture.sms.Expect.debit
import com.copper.capture.sms.SkipReason.OTP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Senders, OTPs and messages no parser knows. The texts here are made up, not real samples. */
class SmsReaderTest {

    @Test
    fun `knows a bank by the middle of the sender name`() {
        assertEquals(Bank.KOTAK, BankSenders.bankOf("AX-KOTAKB"))
        assertEquals(Bank.KOTAK, BankSenders.bankOf("VM-KOTAKB-S"))
        assertEquals(Bank.KOTAK, BankSenders.bankOf("jd-kotakb-t"))
        assertEquals(Bank.JUPITER, BankSenders.bankOf("AD-FEDBNK"))
        assertEquals(Bank.JUPITER, BankSenders.bankOf("JX-FEDBNK-T"))
    }

    @Test
    fun `ignores OTP senders, Kotak alerts and everyone else`() {
        assertNull(BankSenders.bankOf("JM-FEDOTP-S"))
        assertNull(BankSenders.bankOf("JD-KOTAKD-S"))
        assertNull(BankSenders.bankOf("AX-SWIGGY"))
        assertNull(BankSenders.bankOf("+919876543210"))
        assertNull(BankSenders.bankOf("KOTAKB"))
        assertNull(SmsReader.read("AX-SWIGGY", "Sent Rs.10.00 from Kotak Bank A/c X1111 to X on 01-01-26. UPI Ref 123456789012."))
    }

    @Test
    fun `an OTP is always skipped, even when it mentions money`() {
        val otp = "123456 is the OTP for your transaction of Rs.500.00 at AMAZON. Do not share it with anyone - Kotak Bank"
        assertEquals(SmsReading.Skipped(OTP), SmsReader.read("AX-KOTAKB", otp)?.reading)
        assertEquals(SmsReading.Skipped(OTP), SmsReader.read("AD-FEDBNK", "Your one time password is 4321 for Rs 99 -Federal Bank")?.reading)
    }

    @Test
    fun `money that no parser knows is unrecognised`() {
        val text = "Rs.250.00 has been deducted from your Kotak Bank a/c X1111 towards a new kind of charge"
        assertEquals(SmsReading.Unrecognised, SmsReader.read("AX-KOTAKB", text)?.reading)
        val credit = "Your a/c X1111 is credited with Rs 1,000.00 by PERSON A -Federal Bank"
        assertEquals(SmsReading.Unrecognised, SmsReader.read("AD-FEDBNK", credit)?.reading)
    }

    @Test
    fun `line breaks and extra spaces don't matter`() {
        val text = "Sent Rs.1,250.50 from Kotak Bank\nA/c X1111  to PERSON A on 01-01-26.\nUPI Ref 123456789012."
        assertEquals(debit("1250.50", PaymentMethod.UPI, "PERSON A", upi = "123456789012"),
            SmsReader.read("AX-KOTAKB", text)?.reading)
    }
}
