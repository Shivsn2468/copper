package com.copper.capture.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Which notifications Copper looks at. The texts here are made up, not real samples. */
class PaymentNotificationsTest {

    private val received = "You've just received ₹120.0 in your account"

    @Test
    fun `only the Jupiter app is read - not payment apps, the Kotak app or look-alikes`() {
        assertNotNull(PaymentNotifications.accept("money.jupiter", "Money Credited", received, null, 0))
        listOf(
            "com.phonepe.app",
            "com.google.android.apps.nbu.paisa.user",
            "net.one97.paytm",
            "in.amazon.mShop.android.shopping",
            "in.org.npci.upiapp",
            "com.mobikwik_new",
            "com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge",
            "com.whatsapp",
            "money.jupiter.debug",
            "money",
            "MONEY.JUPITER",
            "",
            null,
        ).forEach { assertNull(it, PaymentNotifications.accept(it, "Money Credited", received, null, 0)) }
    }

    @Test
    fun `a notification is read with its title and text`() {
        val read = PaymentNotifications.accept(JUPITER_PACKAGE, " Money Credited ", received, null, 42)!!
        assertEquals("Money Credited", read.title)
        assertEquals(received, read.text)
        assertEquals(42L, read.paidAt)
    }

    @Test
    fun `the longer expanded text is preferred when there is one`() {
        val long = "$received from Ramesh"
        assertEquals(long, PaymentNotifications.accept(JUPITER_PACKAGE, "Paid", received, long, 0)?.text)
        assertEquals(received, PaymentNotifications.accept(JUPITER_PACKAGE, "Paid", received, "  ", 0)?.text)
    }

    @Test
    fun `anything that looks like an OTP is dropped, wherever it appears`() {
        val otp = "123456 is your OTP for a payment of ₹500. Do not share it with anyone."
        assertNull(PaymentNotifications.accept(JUPITER_PACKAGE, "Jupiter", otp, null, 0))
        assertNull(PaymentNotifications.accept(JUPITER_PACKAGE, "Your OTP", received, null, 0))
        assertNull(PaymentNotifications.accept(JUPITER_PACKAGE, "Jupiter", received, otp, 0))
        assertNull(PaymentNotifications.accept(JUPITER_PACKAGE, "Login", "Your verification code is 4321", null, 0))
    }

    @Test
    fun `a notification with no words is ignored`() {
        assertNull(PaymentNotifications.accept(JUPITER_PACKAGE, null, null, null, 0))
        assertNull(PaymentNotifications.accept(JUPITER_PACKAGE, " ", "", " ", 0))
    }
}
