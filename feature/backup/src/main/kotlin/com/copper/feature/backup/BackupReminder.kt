package com.copper.feature.backup

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import com.copper.core.database.LedgerRepository
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.feature.AppLinks
import com.copper.core.feature.SharedRoutes
import com.copper.core.settings.BackupTimes
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether to remind today: the last backup is a month old, or there is none, and the last reminder is a
 * month old too. It looks at whether the day has come, so a phone that was off is reminded later.
 */
internal fun isBackupDue(times: BackupTimes, today: LocalDate, zone: ZoneId): Boolean =
    listOfNotNull(times.madeAt, times.remindedAt).all { millis ->
        !Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().plusMonths(1).isAfter(today)
    }

/** The monthly reminder, given by Copper's one daily job. */
@Singleton
internal class BackupReminder(
    private val context: Context,
    private val settings: SettingsRepository,
    private val ledger: LedgerRepository,
    private val clock: () -> Clock,
) {
    @Inject
    constructor(@ApplicationContext context: Context, settings: SettingsRepository, ledger: LedgerRepository) :
        this(context, settings, ledger, Clock::systemDefaultZone)

    private val manager = context.getSystemService(NotificationManager::class.java)

    /** An empty Copper has nothing to back up, and without notifications nothing can be shown. */
    suspend fun isNeeded(): Boolean = canNotify() &&
        ledger.transactionsBetween(Instant.EPOCH, Instant.ofEpochMilli(Long.MAX_VALUE)).isNotEmpty()

    fun canNotify(): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED && manager.areNotificationsEnabled()

    suspend fun check() {
        val now = clock()
        val times = settings.backupTimes.first()
        if (!isNeeded() || !isBackupDue(times, LocalDate.now(now), now.zone)) return
        send(times.madeAt?.let { Instant.ofEpochMilli(it).atZone(now.zone).toLocalDate() })
        settings.setBackupRemindedAt(now.millis())
    }

    fun clear() = manager.cancel(TAG, 0)

    private fun send(last: LocalDate?) {
        // Creating a channel that exists already does nothing, and keeps what you chose for it.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.backup_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.backup_channel_description) },
        )
        val text = last?.let { context.getString(R.string.backup_notification_last, DAY.format(it)) }
            ?: context.getString(R.string.backup_notification_never)
        manager.notify(
            TAG, 0,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_backup_reminder)
                .setContentTitle(context.getString(R.string.backup_notification_title))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(
                    PendingIntent.getActivity(
                        context, REQUEST, AppLinks.openScreenIntent(context, SharedRoutes.BACKUP),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .setAutoCancel(true)
                .build(),
        )
    }

    private companion object {
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", IndianEnglish)
        const val CHANNEL = "backup_reminders"
        const val TAG = "backup"
        const val REQUEST = 10
    }
}
