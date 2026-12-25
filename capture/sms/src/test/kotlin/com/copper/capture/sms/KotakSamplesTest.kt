package com.copper.capture.sms

import com.copper.capture.sms.Expect.credit
import com.copper.capture.sms.Expect.debit
import com.copper.capture.sms.Expect.skipped
import com.copper.capture.sms.PaymentMethod.CARD
import com.copper.capture.sms.PaymentMethod.IMPS
import com.copper.capture.sms.PaymentMethod.NEFT
import com.copper.capture.sms.PaymentMethod.OTHER
import com.copper.capture.sms.PaymentMethod.UPI
import com.copper.capture.sms.SkipReason.ADVANCE_NOTICE
import com.copper.capture.sms.SkipReason.FAILED
import com.copper.capture.sms.SkipReason.MANDATE
import com.copper.capture.sms.SkipReason.NOT_MONEY
import org.junit.Test

/** Every masked Kotak sample in `samples/kotak.txt`, and what Copper should make of it. */
class KotakSamplesTest {

    private val expected = mapOf(
        "kotak-01" to debit("427.00", UPI, "PERSON B", upi = "900000000003"),
        "kotak-02" to debit("536.00", UPI, "PERSON C", upi = "900000000004"),
        "kotak-03" to debit("39.00", UPI, "PERSON C", upi = "900000000008"),
        "kotak-04" to credit("508.00", UPI, "PERSON E", upi = "900000000009"),
        "kotak-05" to credit("508.00", UPI, "PERSON G", upi = "900000000011"),
        "kotak-06" to credit("835.00", UPI, "PERSON H", upi = "900000000012"),
        "kotak-07" to skipped(NOT_MONEY),
        "kotak-08" to credit("84180", NEFT, "PERSON I", reference = "AAAAA90000000015"),
        "kotak-09" to skipped(MANDATE),
        "kotak-10" to credit("99016", NEFT, "PERSON I", reference = "AAAAA90000000020"),
        "kotak-11" to skipped(MANDATE),
        "kotak-12" to skipped(NOT_MONEY),
        "kotak-13" to credit("99016", NEFT, "PERSON I", reference = "AAAAA90000000021"),
        "kotak-14" to skipped(NOT_MONEY),
        "kotak-15" to debit("92.00", CARD, "Google Play"),
        "kotak-16" to skipped(NOT_MONEY),
        "kotak-17" to skipped(NOT_MONEY),
        "kotak-18" to skipped(ADVANCE_NOTICE),
        "kotak-19" to credit("9561.00", OTHER, "Direct Benefit Transfer Credit"),
        "kotak-20" to skipped(ADVANCE_NOTICE),
        // A reversal's reference is the original payment's, so it is not used as this entry's UPI reference.
        "kotak-21" to credit("5.00", UPI, reference = "900000000023", reversal = true),
        "kotak-22" to skipped(FAILED),
        "kotak-23" to credit("5.00", IMPS, reference = "900000000028"),
        "kotak-24" to skipped(NOT_MONEY),
        "kotak-25" to debit("74.00", CARD, "SPOTIFY"),
        "kotak-26" to skipped(FAILED),
        "kotak-27" to skipped(FAILED),
        "kotak-28" to skipped(ADVANCE_NOTICE),
        "kotak-29" to credit("22.00", UPI, reference = "900000000030", reversal = true),
        "kotak-30" to credit("22.00", UPI, reference = "900000000031", reversal = true),
        "kotak-31" to debit("74.00", CARD, "Spotify"),
        "kotak-32" to skipped(ADVANCE_NOTICE),
    )

    @Test
    fun `every Kotak sample reads as expected`() {
        Expect.checkAll(Bank.KOTAK, SampleFile.load("kotak.txt"), expected)
    }
}
