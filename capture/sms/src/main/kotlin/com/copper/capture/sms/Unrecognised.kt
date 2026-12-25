package com.copper.capture.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

/**
 * Bank SMS that mention money moving but match no known wording (task 5). They are read from the
 * inbox each time and never stored: Copper keeps no message text (D-067).
 */
object Unrecognised {
    /** How far back the list looks. */
    val WINDOW: Duration = Duration.ofDays(60)

    fun since(now: Instant): Instant = now.minus(WINDOW)

    /** The ones no reader understood, newest first. OTPs and other senders never appear. */
    fun among(messages: List<IncomingSms>): List<IncomingSms> =
        messages
            .filter { SmsReader.read(it.sender, it.body)?.reading == SmsReading.Unrecognised }
            .sortedByDescending { it.receivedAt }

    /** Reads them from the inbox; empty without SMS permission. */
    suspend fun load(context: Context, window: Duration = WINDOW): List<IncomingSms> = withContext(Dispatchers.IO) {
        if (context.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return@withContext emptyList()
        }
        among(SmsInbox.bankMessagesSince(context, Instant.now().minus(window)))
    }
}
