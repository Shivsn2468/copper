package com.copper.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The texts here are made up, not real messages. */
class OtpTest {

    @Test
    fun `spots one-time passwords and secret codes`() {
        listOf(
            "123456 is your OTP for Rs.500",
            "Your otp is 4321",
            "Your one time password is 4321",
            "Your one-time passcode is 4321",
            "Use verification code 998877",
            "Code 1234. Do not share it with anyone",
            "Code 1234. Don't share it",
            "Code 1234. Dont share it",
        ).forEach { assertTrue(it, Otp.looksLikeOtp(it)) }
    }

    @Test
    fun `leaves ordinary payment messages alone`() {
        listOf(
            "Paid ₹120 to Ramesh Kirana",
            "Sent Rs.10.00 from Kotak Bank A/c X1111. UPI Ref 123456789012",
            "Hotpot Café: payment received",
        ).forEach { assertFalse(it, Otp.looksLikeOtp(it)) }
    }
}
