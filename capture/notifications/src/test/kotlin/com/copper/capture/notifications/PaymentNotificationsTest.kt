package com.copper.capture.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Which notifications Copper looks at. The texts here are made up, not real samples. */
class PaymentNotificationsTest {

    private val paid = "Paid ₹120 to Ramesh Kirana"

    @Test
    fun `knows exactly the six payment apps by package name`() {
        assertEquals(UpiApp.PHONEPE, UpiApp.fromPackage("com.phonepe.app"))
        assertEquals(UpiApp.GOOGLE_PAY, UpiApp.fromPackage("com.google.android.apps.nbu.paisa.user"))
        assertEquals(UpiApp.PAYTM, UpiApp.fromPackage("net.one97.paytm"))
        assertEquals(UpiApp.AMAZON_PAY, UpiApp.fromPackage("in.amazon.mShop.android.shopping"))
        assertEquals(UpiApp.BHIM, UpiApp.fromPackage("in.org.npci.upiapp"))
        assertEquals(UpiApp.MOBIKWIK, UpiApp.fromPackage("com.mobikwik_new"))
        assertEquals(6, UpiApp.entries.size)
    }

    @Test
    fun `every other app is ignored, including look-alikes and bank apps`() {
        listOf(
            "com.whatsapp",
            "com.google.android.apps.messaging",
            "com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge",
            "money.jupiter",
            "com.amazon.appmanager",
            "com.phonepe.app.debug",
            "com.phonepe",
            "COM.PHONEPE.APP",
            "",
            null,
        ).forEach { packageName ->
            assertNull(packageName, UpiApp.fromPackage(packageName))
            assertNull(packageName, PaymentNotifications.accept(packageName, "Payment successful", paid, null, 0))
        }
    }

    @Test
    fun `a payment app's notification is read with its title and text`() {
        val read = PaymentNotifications.accept("com.google.android.apps.nbu.paisa.user", " Payment successful ", paid, null, 42)
        assertNotNull(read)
        read!!
        assertEquals(UpiApp.GOOGLE_PAY, read.app)
        assertEquals("Payment successful", read.title)
        assertEquals(paid, read.text)
        assertEquals(42L, read.postedAt)
    }

    @Test
    fun `the longer expanded text is preferred when there is one`() {
        val long = "$paid. UPI Ref No. 123456789012"
        assertEquals(long, PaymentNotifications.accept("com.phonepe.app", "Paid", paid, long, 0)?.text)
        assertEquals(paid, PaymentNotifications.accept("com.phonepe.app", "Paid", paid, "  ", 0)?.text)
    }

    @Test
    fun `anything that looks like an OTP is dropped, wherever it appears`() {
        val otp = "123456 is your OTP for a payment of ₹500. Do not share it with anyone."
        assertNull(PaymentNotifications.accept("net.one97.paytm", "Paytm", otp, null, 0))
        assertNull(PaymentNotifications.accept("net.one97.paytm", "Your OTP", paid, null, 0))
        assertNull(PaymentNotifications.accept("net.one97.paytm", "Paytm", paid, otp, 0))
        assertNull(PaymentNotifications.accept("com.mobikwik_new", "Login", "Your verification code is 4321", null, 0))
    }

    @Test
    fun `a notification with no words is ignored`() {
        assertNull(PaymentNotifications.accept("in.org.npci.upiapp", null, null, null, 0))
        assertNull(PaymentNotifications.accept("in.org.npci.upiapp", " ", "", " ", 0))
    }
}
