package com.copper.capture.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.copper.core.database.LedgerRepository
import com.copper.core.feature.FeatureIds
import com.copper.core.model.Transaction
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves bank payments from SMS: as each one arrives, and by reading the inbox when you switch the
 * feature on or open Copper. Runs only on those events, never on a timer. Message text is read,
 * never stored or logged.
 */
@Singleton
class SmsCapture @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val ledger: LedgerRepository,
    private val settings: SettingsRepository,
) {
    /** Outlives a screen or a receiver call, so an import isn't cut off halfway. */
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One save at a time, so the receiver and an import can't add the same payment twice. */
    private val saving = Mutex()

    /** New SMS handed over by [SmsReceiver]. Ignored while the switch is off. */
    suspend fun onReceived(messages: List<IncomingSms>) {
        if (FeatureIds.BANK_SMS in settings.switchedOffFeatures.first()) return
        // The mark isn't moved here: an SMS missed earlier (say, during a restart) must still be
        // picked up by the next catch-up, which reads the inbox from the mark.
        save(messages)
    }

    /**
     * Reads bank SMS from the inbox since the last one read (with a little overlap), or from the 1st
     * of this month the first time. Doubles are left out, so overlap is harmless.
     */
    suspend fun catchUp() {
        if (context.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return
        if (FeatureIds.BANK_SMS in settings.switchedOffFeatures.first()) return
        val zone = ZoneId.systemDefault()
        val since = settings.smsReadUpTo.first()?.let { Instant.ofEpochMilli(it).minus(OVERLAP) }
            ?: LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant()
        val messages = SmsInbox.bankMessagesSince(context, since)
        save(messages)
        messages.maxOfOrNull { it.receivedAt }?.let { settings.setSmsReadUpTo(it.toEpochMilli()) }
    }

    /** Starts [catchUp] without waiting for it. Problems are swallowed: the next opening tries again. */
    fun catchUpInBackground(): Job = scope.launch {
        try {
            catchUp()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing is shown or logged (a log could hold message details); the next catch-up retries.
        }
    }

    private suspend fun save(messages: List<IncomingSms>) = saving.withLock {
        val fromBanks = messages.filter { BankSenders.bankOf(it.sender) != null }
        if (fromBanks.isEmpty()) return@withLock
        val earliest = fromBanks.minOf { it.receivedAt }
        val latest = fromBanks.maxOf { it.receivedAt }
        // A day either side covers "the same payment" and "an ATM withdrawal added by hand that day".
        val existing = ledger.transactionsBetween(earliest.minus(Duration.ofDays(1)), latest.plus(Duration.ofDays(1)))
        addAndSort(SmsEntries.newEntries(fromBanks, existing, ZoneId.systemDefault()))
    }

    /** How many payments from [period] aren't in Copper yet. Adds nothing. */
    suspend fun countOlder(period: OlderPayments.Period): Int = saving.withLock { olderEntries(period).size }

    /**
     * Adds the payments from [period] that aren't in Copper yet and returns how many. Leaving the
     * screen doesn't stop it. The catch-up mark stays where it is: these are all from before it.
     */
    suspend fun addOlder(period: OlderPayments.Period): Int =
        scope.async { saving.withLock { addAndSort(olderEntries(period)) } }.await()

    private suspend fun olderEntries(period: OlderPayments.Period): List<Transaction> = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val start = period.first.atStartOfDay(zone).toInstant()
        val end = period.last.plusDays(1).atStartOfDay(zone).toInstant()
        val existing = ledger.transactionsBetween(start.minus(Duration.ofDays(1)), end.plus(Duration.ofDays(1)))
        OlderPayments.newEntries(SmsInbox.bankMessagesSince(context, start), existing, period, zone)
    }

    private suspend fun addAndSort(entries: List<Transaction>): Int {
        val added = ledger.addAll(entries)
        if (added > 0 && FeatureIds.SORTING !in settings.switchedOffFeatures.first()) ledger.sortUnsorted()
        return added
    }

    private companion object {
        /** Messages can reach the inbox slightly out of order; re-reading 10 minutes costs nothing. */
        val OVERLAP: Duration = Duration.ofMinutes(10)
    }
}
