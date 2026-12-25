package com.copper.capture.notifications

import com.copper.core.model.Money

/**
 * Reads the Jupiter app's "money received" notification. The wording comes from the sample in
 * `samples/notifications.txt`; anything else (offers, rewards, other wordings) is ignored, so nothing
 * is ever guessed. It doesn't say who sent the money.
 */
object JupiterReader {
    private const val TITLE = "Money Credited"

    // You've just received ₹2.0 in your account
    private val RECEIVED = Regex("""You['’]ve just received ₹ ?([\d,]+(?:\.\d{1,2})?) in your account\.?""")

    /** The amount that arrived, or null if this notification isn't about money received. */
    fun moneyReceived(notification: PaymentNotification): Money? {
        if (!notification.title.startsWith(TITLE)) return null
        return RECEIVED.matchEntire(notification.text)?.let { Money.parse(it.groupValues[1]) }
    }
}
