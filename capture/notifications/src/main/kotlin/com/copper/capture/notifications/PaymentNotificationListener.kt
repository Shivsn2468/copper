package com.copper.capture.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Android calls this when any app posts a notification, but only while you have given Copper
 * notification access and the feature is switched on. Android runs it; Copper keeps nothing
 * running, sets no timers and holds no wakelock.
 *
 * Its first check is the app's package name: notifications from any app but the six payment apps
 * are dropped before their words are even read. Nothing from them is stored or logged.
 */
class PaymentNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || UpiApp.fromPackage(sbn.packageName) == null) return
        val extras = sbn.notification?.extras ?: return
        val notification = PaymentNotifications.accept(
            packageName = sbn.packageName,
            title = extras.getCharSequence(Notification.EXTRA_TITLE),
            text = extras.getCharSequence(Notification.EXTRA_TEXT),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            postedAt = sbn.postTime,
        ) ?: return
        onPaymentNotification(notification)
    }

    /**
     * Phase 4 task 1 stops here: the listener is in place but saves nothing yet. Task 2 adds the
     * parsers that read the amount, payee and UPI reference from [notification].
     */
    @Suppress("UNUSED_PARAMETER")
    private fun onPaymentNotification(notification: PaymentNotification) {}
}
