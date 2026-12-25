package com.copper.capture.notifications

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SpecialAccess

/**
 * Payment notifications: no tab of its own. Its switch in Settings opens Android's "Notification
 * access" page for Copper, and shows as on only while that access is granted. Switching it off
 * in Copper turns the listener off, so Android stops passing it notifications at all.
 */
object PaymentNotificationsFeature : FeatureEntry {
    override val id = FeatureIds.PAYMENT_NOTIFICATIONS
    override val title = R.string.notifications_feature_title
    override val description = R.string.notifications_feature_description
    override val icon = Icons.Rounded.Notifications
    override val startRoute: String? = null
    override val canSwitchOff = true
    override val specialAccess: SpecialAccess = NotificationAccess

    override suspend fun onSwitched(context: Context, on: Boolean) {
        val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        context.packageManager.setComponentEnabledSetting(listener(context), state, PackageManager.DONT_KILL_APP)
        if (on && NotificationAccess.isGranted(context)) {
            // Asks Android to connect again now rather than whenever it next looks.
            NotificationListenerService.requestRebind(listener(context))
        }
    }
}

/** Android's "Notification access" for Copper's listener. */
private object NotificationAccess : SpecialAccess {
    override fun isGranted(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener(context))

    /** The page with just Copper's switch. */
    override fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener(context).flattenToString())

    /** The list of every app with notification access. */
    override fun fallbackIntent(context: Context): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
}

private fun listener(context: Context) = ComponentName(context, PaymentNotificationListener::class.java)
