package com.copper.capture.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.android.EntryPointAccessors

/**
 * Android calls this when any app posts a notification, but only while you have given Copper
 * notification access and the feature is switched on. Android runs it; Copper keeps nothing
 * running, sets no timers and holds no wakelock.
 *
 * Its first check is the app's package name: notifications from any app but Jupiter are dropped
 * before their words are even read. The words are never stored or logged.
 */
class PaymentNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != JUPITER_PACKAGE) return
        val posted = sbn.notification ?: return
        val extras = posted.extras ?: return
        val notification = PaymentNotifications.accept(
            packageName = sbn.packageName,
            title = extras.getCharSequence(Notification.EXTRA_TITLE),
            text = extras.getCharSequence(Notification.EXTRA_TEXT),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            paidAt = paidAt(appTime = posted.`when`, shownAt = sbn.postTime),
        ) ?: return
        EntryPointAccessors.fromApplication(applicationContext, NotificationDependencies::class.java)
            .notificationCapture()
            .saveInBackground(notification)
    }
}
