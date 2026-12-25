package com.copper.capture.notifications

import com.copper.core.model.Otp

/**
 * The words of one notification from a payment app, held only while it is being read. Never
 * stored or logged.
 */
class PaymentNotification(
    val app: UpiApp,
    val title: String,
    val text: String,
    /** When the app posted it, in milliseconds since 1970. */
    val postedAt: Long,
)

/** Decides which notifications Copper looks at. Plain Kotlin, so it is tested without a phone. */
object PaymentNotifications {

    /**
     * The notification's words, or null if Copper must ignore it: it isn't from one of the six
     * payment apps, it has no words, or anything in it looks like a one-time password.
     * [bigText] is the longer text some apps show when the notification is expanded; it is
     * preferred over [text] when present.
     */
    fun accept(packageName: String?, title: CharSequence?, text: CharSequence?, bigText: CharSequence?, postedAt: Long): PaymentNotification? {
        val app = UpiApp.fromPackage(packageName) ?: return null
        val heading = title?.toString()?.trim().orEmpty()
        val body = (bigText?.toString()?.trim()?.ifEmpty { null } ?: text?.toString()?.trim()).orEmpty()
        if (heading.isEmpty() && body.isEmpty()) return null
        // Checks every piece, including the short text when the long one was used.
        if (listOfNotNull(title, text, bigText).any { Otp.looksLikeOtp(it.toString()) }) return null
        return PaymentNotification(app, heading, body, postedAt)
    }
}
