package com.copper.feature.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Android talks to the widget through this receiver (named in the manifest). */
class CashWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CashWidget()

    /** The last Copper widget was removed from the home screen: nothing left to refresh. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        MidnightRefresh.cancel(context)
    }
}

/**
 * One alarm, just after midnight, so "Cash today" starts again at ₹0. It is not a wake-up
 * alarm: a sleeping phone is not woken for it, and it fires the next time the phone is in use.
 * Each redraw sets it again for the next midnight; a restart clears it, and Android redraws
 * the widget after a restart anyway.
 */
internal object MidnightRefresh {
    fun schedule(context: Context, today: LocalDate, zone: ZoneId) {
        val at = CashSummaries.endOfDay(today, zone).toEpochMilli() + 1_000
        alarms(context).set(AlarmManager.RTC, at, pendingIntent(context))
    }

    fun cancel(context: Context) = alarms(context).cancel(pendingIntent(context))

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun pendingIntent(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, MidnightReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Receives the midnight alarm and redraws every Copper widget. */
class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                CashWidget().updateAll(context)
            } finally {
                done.finish()
            }
        }
    }
}
