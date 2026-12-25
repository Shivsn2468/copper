package com.copper.capture.sms

import android.content.Context
import android.provider.Telephony
import java.time.Instant

/** Reads bank SMS from the phone's inbox. Only Kotak's and Federal Bank's messages are asked for. */
internal object SmsInbox {

    fun bankMessagesSince(context: Context, since: Instant): List<IncomingSms> {
        val columns = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.DATE_SENT,
        )
        // The phone filters by sender, so nobody else's messages are read (D-059).
        val selection = "${Telephony.Sms.DATE} >= ? AND (${Telephony.Sms.ADDRESS} LIKE ? OR ${Telephony.Sms.ADDRESS} LIKE ?)"
        val args = arrayOf(since.toEpochMilli().toString(), "%-KOTAKB%", "%-FEDBNK%")
        val messages = mutableListOf<IncomingSms>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, columns, selection, args, "${Telephony.Sms.DATE} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val sender = cursor.getString(0) ?: continue
                val body = cursor.getString(1) ?: continue
                messages += IncomingSms(sender, body, sentAt(dateSent = cursor.getLong(3), date = cursor.getLong(2)))
            }
        }
        return messages
    }

    /**
     * When the bank sent it: the same time [SmsReceiver] sees, so one SMS met both ways gets the same
     * time. Falls back to when the phone received it if the network left it out.
     */
    fun sentAt(dateSent: Long, date: Long): Instant = Instant.ofEpochMilli(if (dateSent > 0) dateSent else date)
}
