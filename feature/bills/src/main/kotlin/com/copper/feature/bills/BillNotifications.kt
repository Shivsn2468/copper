package com.copper.feature.bills

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.feature.AppLinks
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shows reminders as Android notifications. They give the bill's name and date (the owner's choice,
 * D-101) but never an amount, because a notification can be read without passing Copper's app lock.
 */
@Singleton
internal class BillNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : ReminderSender {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override suspend fun isOn(): Boolean =
        FeatureIds.BILLS !in settings.switchedOffFeatures.first() &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            manager.areNotificationsEnabled()

    override fun send(reminder: Reminder, today: LocalDate) {
        // Creating a channel that exists already does nothing, and keeps what you chose for it.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.bills_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.bills_channel_description) },
        )
        val notification = builder()
            .setContentTitle(title(reminder, today))
            .setContentText(context.getString(R.string.bills_reminder_tap))
            .setContentIntent(openBills())
            .setAutoCancel(true)
            // With "hide sensitive content" on, a locked phone shows only the plain version.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(builder().setContentTitle(context.getString(R.string.bills_reminder_public)).build())
            .build()
        manager.notify(TAG, reminder.bill.id.toInt(), notification)
    }

    override fun cancel(billId: Long) = manager.cancel(TAG, billId.toInt())

    /** Takes away reminders still showing, when you switch bills off. */
    fun clear() {
        manager.activeNotifications.filter { it.tag == TAG }.forEach { manager.cancel(it.tag, it.id) }
    }

    private fun title(reminder: Reminder, today: LocalDate): String {
        val name = reminder.bill.name
        val date = DAY.format(reminder.due)
        return when {
            reminder.due.isBefore(today) -> context.getString(R.string.bills_reminder_was, name, date)
            reminder.due == today -> context.getString(R.string.bills_reminder_today, name)
            reminder.due == today.plusDays(1) -> context.getString(R.string.bills_reminder_tomorrow, name)
            else -> context.getString(R.string.bills_reminder_on, name, date)
        }
    }

    private fun builder() = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_bill_reminder)

    private fun openBills(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST,
        AppLinks.openScreenIntent(context, SharedRoutes.BILLS),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", IndianEnglish)
        const val CHANNEL = "bill_reminders"
        const val TAG = "bill"
        const val REQUEST = 8
    }
}
