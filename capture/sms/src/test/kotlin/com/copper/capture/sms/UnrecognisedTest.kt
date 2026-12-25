package com.copper.capture.sms

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** Which bank SMS the "Unrecognised messages" screen lists. The texts are made up. */
class UnrecognisedTest {

    private val t = Instant.parse("2026-12-21T06:30:00Z")

    private fun sms(body: String, minutesLater: Long, sender: String = "JD-KOTAKB-S") =
        IncomingSms(sender, body, t.plusSeconds(minutesLater * 60))

    @Test
    fun `lists only bank SMS that mention money but no wording fits, newest first`() {
        val payment = sms("Sent Rs.10.00 from Kotak Bank A/c X1111 to PERSON A on 08-06-26. UPI Ref 123456789012.", 0)
        val otp = sms("123456 is the OTP for Rs.500.00 at AMAZON. Do not share it - Kotak Bank", 1)
        val offer = sms("Get a Kotak credit card with lifetime free benefits! Apply now", 2)
        val kotakOdd = sms("Rs.250.00 has been deducted from your Kotak Bank a/c X1111 towards a new charge", 3)
        val jupiterCredit = sms("Your a/c X1111 is credited with Rs 1,000.00 by PERSON A -Federal Bank", 4, sender = "AD-FEDBNK-S")
        val stranger = sms("Rs.99 debited from your wallet", 5, sender = "AX-PAYTMB")

        val listed = Unrecognised.among(listOf(payment, otp, offer, kotakOdd, jupiterCredit, stranger))

        assertEquals(listOf(jupiterCredit, kotakOdd), listed)
    }

    @Test
    fun `nothing to list when every message was read`() {
        val payment = sms("Sent Rs.10.00 from Kotak Bank A/c X1111 to PERSON A on 08-06-26. UPI Ref 123456789012.", 0)
        assertEquals(emptyList<IncomingSms>(), Unrecognised.among(listOf(payment)))
    }

    @Test
    fun `looks back 60 days`() {
        assertEquals(Instant.parse("2026-10-22T06:30:00Z"), Unrecognised.since(t))
    }
}
