package com.copper.capture.notifications

import com.copper.core.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The one wording Copper knows, and wordings it must leave alone. All made up except for the sample's shape. */
class JupiterReaderTest {

    private fun read(text: String, title: String = "Money Credited 🎉") =
        JupiterReader.moneyReceived(PaymentNotification(title, text, 0))

    @Test
    fun `reads the amount however it is written`() {
        assertEquals(Money(2_00), read("You've just received ₹2.0 in your account"))
        assertEquals(Money(1_25_000_50), read("You've just received ₹1,25,000.50 in your account"))
        assertEquals(Money(500_00), read("You’ve just received ₹ 500 in your account."))
    }

    @Test
    fun `any other wording is ignored`() {
        assertNull(read("You've just received ₹500 cashback in your account"))
        assertNull(read("You could have just received ₹500 in your account"))
        assertNull(read("You've just received ₹500 in your account? Claim it now"))
        assertNull(read("You've just received ₹0 in your account"))
        assertNull(read("You've just sent ₹500 from your account"))
        assertNull(read("You've just received ₹500 in your account", title = "Rewards are here"))
    }
}
