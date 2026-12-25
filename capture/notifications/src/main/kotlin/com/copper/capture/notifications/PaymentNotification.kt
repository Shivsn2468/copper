package com.copper.capture.notifications

import com.copper.core.model.Otp

/**
 * The only app whose notifications Copper reads, by its exact Android package name (D-093). Money
 * received in Jupiter sends no bank SMS, so this is the only record of it.
 */
const val JUPITER_PACKAGE = "money.jupiter"

/** The words of one Jupiter notification, held only while it is being read. Never stored or logged. */
class PaymentNotification(
    val title: String,
    val text: String,
    /** When the money moved, as near as the notification tells, in milliseconds since 1970. */
    val paidAt: Long,
)

/** Decides which notifications Copper looks at. Plain Kotlin, so it is tested without a phone. */
object PaymentNotifications {

    /**
     * The notification's words, or null if Copper must ignore it: it isn't from the Jupiter app, it
     * has no words, or anything in it looks like a one-time password. [bigText] is the longer text
     * some apps show when the notification is expanded; it is preferred over [text] when present.
     */
    fun accept(packageName: String?, title: CharSequence?, text: CharSequence?, bigText: CharSequence?, paidAt: Long): PaymentNotification? {
        if (packageName != JUPITER_PACKAGE) return null
        val heading = title?.toString()?.trim().orEmpty()
        val body = (bigText?.toString()?.trim()?.ifEmpty { null } ?: text?.toString()?.trim()).orEmpty()
        if (heading.isEmpty() && body.isEmpty()) return null
        // Checks every piece, including the short text when the long one was used.
        if (listOfNotNull(title, text, bigText).any { Otp.looksLikeOtp(it.toString()) }) return null
        return PaymentNotification(heading, body, paidAt)
    }
}

/**
 * The time to save. [appTime] is the notification's own time, which stays put when the app posts it
 * again; it is used unless it is missing, in the future or over a day old. Otherwise [shownAt], when
 * Android showed it.
 */
internal fun paidAt(appTime: Long, shownAt: Long): Long =
    if (appTime in (shownAt - DAY_MILLIS)..shownAt) appTime else shownAt

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
