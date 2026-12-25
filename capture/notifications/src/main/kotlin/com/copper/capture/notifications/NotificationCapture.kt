package com.copper.capture.notifications

import com.copper.core.database.LedgerRepository
import com.copper.core.feature.FeatureIds
import com.copper.core.settings.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves money received in Jupiter the moment its notification appears. The ledger then checks whether
 * it is the other half of a Kotak payment (your own transfer). The words are read, never stored.
 */
@Singleton
class NotificationCapture @Inject constructor(
    private val ledger: LedgerRepository,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One at a time, so a notification posted twice in a row can't be saved twice. */
    private val saving = Mutex()

    fun saveInBackground(notification: PaymentNotification) {
        scope.launch {
            try {
                save(notification)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nothing is shown or logged: a log could hold payment details.
            }
        }
    }

    private suspend fun save(notification: PaymentNotification) = saving.withLock {
        if (JupiterReader.moneyReceived(notification) == null) return@withLock
        if (FeatureIds.PAYMENT_NOTIFICATIONS in settings.switchedOffFeatures.first()) return@withLock
        val at = Instant.ofEpochMilli(notification.paidAt)
        val existing = ledger.transactionsBetween(at.minus(AROUND), at.plus(AROUND))
        NotificationEntries.newEntry(notification, existing)?.let { ledger.addAll(listOf(it)) }
    }

    private companion object {
        /** Wider than any "same money" window in [com.copper.core.model.Doubles]. */
        val AROUND: Duration = Duration.ofHours(1)
    }
}

/** The listener is made by Android, not Hilt, so it asks for what it needs here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationDependencies {
    fun notificationCapture(): NotificationCapture
}
