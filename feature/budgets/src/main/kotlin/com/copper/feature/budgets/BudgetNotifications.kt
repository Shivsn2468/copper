package com.copper.feature.budgets

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import com.copper.core.database.LedgerRepository
import com.copper.core.designsystem.style
import com.copper.core.feature.AppLinks
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Budget
import com.copper.core.model.BudgetAlert
import com.copper.core.model.Category
import com.copper.core.settings.SettingsRepository
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shows budget alerts as Android notifications. They name the budget and the threshold but never an
 * amount, because a notification can be read without passing Copper's app lock.
 */
@Singleton
internal class BudgetNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val ledger: Lazy<LedgerRepository>,
) : AlertSender {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override suspend fun canSend(): Boolean =
        FeatureIds.BUDGETS !in settings.switchedOffFeatures.first() &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            manager.areNotificationsEnabled()

    override suspend fun send(alerts: List<BudgetAlert>) {
        val categories = ledger.get().observeCategories().first().associateBy { it.id }
        // Creating a channel that exists already does nothing, and keeps what you chose for it.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.budgets_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.budgets_channel_description) },
        )
        val lines = alerts.map { line(it, categories[it.categoryId]) }
        val single = alerts.singleOrNull()
        val builder = builder()
            .setContentTitle(if (single != null) lines.first() else context.getString(R.string.budgets_alert_several, alerts.size))
            .setContentText(if (single != null) context.getString(R.string.budgets_alert_tap) else lines.joinToString(", "))
            .setContentIntent(openBudgets())
            .setAutoCancel(true)
            // With "hide sensitive content" on, a locked phone shows only the plain version.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(builder().setContentTitle(context.getString(R.string.budgets_alert_public)).build())
        if (single == null) builder.setStyle(Notification.InboxStyle().also { style -> lines.forEach(style::addLine) })
        // A budget's 100% alert takes the place of its 80% one.
        manager.notify(TAG, single?.categoryId?.toInt() ?: SEVERAL, builder.build())
    }

    /** Takes away alerts still showing, when you switch budgets off. */
    fun clear() {
        manager.activeNotifications.filter { it.tag == TAG }.forEach { manager.cancel(it.tag, it.id) }
    }

    private fun builder() = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_budget_alert)

    private fun line(alert: BudgetAlert, category: Category?): String = context.getString(
        if (alert.percent >= 100) R.string.budgets_alert_full else R.string.budgets_alert_nearly,
        name(alert.categoryId, category),
    )

    private fun name(categoryId: Long, category: Category?): String {
        if (categoryId == Budget.OVERALL) return context.getString(R.string.budgets_overall)
        return category?.default?.let { context.getString(it.style.label) } ?: category?.customName.orEmpty()
    }

    private fun openBudgets(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST,
        AppLinks.openScreenIntent(context, SharedRoutes.BUDGETS),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val CHANNEL = "budget_alerts"
        const val TAG = "budget"
        const val SEVERAL = -1
        const val REQUEST = 7
    }
}
