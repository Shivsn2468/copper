package com.copper.feature.lending

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import com.copper.core.feature.AppLinks
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The reminder to settle up, as an Android notification. It gives no name and no amount (the owner's
 * choice, D-106): the person it is about may be looking at the phone too.
 */
@Singleton
internal class LendingNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : SettleReminder {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override suspend fun isOn(): Boolean =
        FeatureIds.LENDING !in settings.switchedOffFeatures.first() &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            manager.areNotificationsEnabled()

    override fun send() {
        // Creating a channel that exists already does nothing, and keeps what you chose for it.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.lending_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.lending_channel_description) },
        )
        manager.notify(
            TAG,
            ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_lending_reminder)
                .setContentTitle(context.getString(R.string.lending_notification))
                .setContentText(context.getString(R.string.lending_notification_tap))
                .setContentIntent(openLending())
                .setAutoCancel(true)
                .build(),
        )
    }

    override fun cancel() = manager.cancel(TAG, ID)

    private fun openLending(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST,
        AppLinks.openScreenIntent(context, SharedRoutes.LENDING),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val CHANNEL = "lending_reminders"
        const val TAG = "lending"
        const val ID = 1
        const val REQUEST = 9
    }
}
