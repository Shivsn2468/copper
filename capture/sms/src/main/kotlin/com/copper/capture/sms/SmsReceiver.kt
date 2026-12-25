package com.copper.capture.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Android calls this the moment an SMS arrives (only with the SMS permission granted). Messages from
 * anyone but the two banks are dropped at once; bank ones are saved in the background.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        // A long SMS arrives in parts; join them per sender.
        val incoming = parts.groupBy { it.originatingAddress.orEmpty() }
            .filterKeys { BankSenders.bankOf(it) != null }
            .map { (sender, pieces) ->
                IncomingSms(
                    sender = sender,
                    body = pieces.joinToString("") { it.messageBody.orEmpty() },
                    receivedAt = SmsInbox.sentAt(dateSent = pieces.first().timestampMillis, date = System.currentTimeMillis()),
                )
            }
        if (incoming.isEmpty()) return

        val capture = EntryPointAccessors.fromApplication(context, SmsDependencies::class.java).smsCapture()
        // Android allows about 10 seconds; saving takes well under one.
        val pending = goAsync()
        capture.scope.launch {
            try {
                capture.onReceived(incoming)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not saved this time; opening Copper catches up from the inbox.
            } finally {
                pending.finish()
            }
        }
    }
}

/** The receiver and the feature are made by Android, not Hilt, so they ask for what they need here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SmsDependencies {
    fun smsCapture(): SmsCapture
}
