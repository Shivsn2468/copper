package com.copper.feature.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.copper.core.database.LedgerRepository
import com.copper.core.designsystem.style
import com.copper.core.feature.AppLinks
import com.copper.core.model.Category
import com.copper.core.model.Money
import com.copper.core.model.balanceOf
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/** What the widget draws. */
internal sealed interface WidgetUi {
    /** Switched off in Settings. */
    data object Off : WidgetUi

    /** [inHand] is the cash you should have left, from every cash entry ever. */
    data class On(val summary: CashSummary, val inHand: Money) : WidgetUi
}

/**
 * The home-screen widget. It has no timer (`updatePeriodMillis` is 0): Android draws it when
 * it is placed or the phone restarts, the ledger redraws it after each save or delete
 * ([WidgetModule]), and [MidnightRefresh] redraws it once a day so "today" starts again at ₹0.
 */
internal class CashWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = EntryPointAccessors.fromApplication(context, WidgetDependencies::class.java)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val content = widgetContent(deps.ledger(), deps.settings(), today, zone)
        val first = content.first()
        if (first is WidgetUi.On) MidnightRefresh.schedule(context, today, zone) else MidnightRefresh.cancel(context)

        provideContent {
            // While Glance keeps this widget live (about 45 seconds after a redraw), a save shows
            // up through the ledger directly; after that, the ledger's listener starts a new redraw.
            val ui by content.collectAsState(first)
            GlanceTheme { CashWidgetContent(ui) }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun widgetContent(
        ledger: LedgerRepository,
        settings: SettingsRepository,
        today: LocalDate,
        zone: ZoneId,
    ): Flow<WidgetUi> =
        settings.switchedOffFeatures
            .map { CashWidgetFeature.id in it }
            .distinctUntilChanged()
            // Switched off: the ledger isn't even opened.
            .flatMapLatest { off ->
                if (off) {
                    flowOf(WidgetUi.Off)
                } else {
                    ledger.observeAccounts()
                        .map(CashSummaries::cashAccountId)
                        .distinctUntilChanged()
                        .flatMapLatest { cashAccountId ->
                            combine(
                                ledger.observeTransactionsBetween(CashSummaries.lookbackStart(today, zone), CashSummaries.endOfDay(today, zone)),
                                ledger.observeCategories(),
                                ledger.observeAccountTransactions(cashAccountId),
                            ) { transactions, categories, cashEntries ->
                                WidgetUi.On(
                                    summary = CashSummaries.summarise(transactions, categories, today, zone, cashAccountId),
                                    inHand = cashEntries.balanceOf(cashAccountId),
                                )
                            }
                        }
                }
            }
}

@Composable
private fun CashWidgetContent(ui: WidgetUi) {
    val context = LocalContext.current
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .padding(16.dp),
    ) {
        when (ui) {
            WidgetUi.Off -> SwitchedOff()
            is WidgetUi.On -> {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight().clickable(actionStartActivity(AppLinks.openAppIntent(context)))) {
                        Text(
                            text = context.getString(R.string.widget_cash_today),
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                        )
                        Text(
                            text = ui.summary.spentToday.format(),
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 28.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                    InHand(ui.inHand)
                    Spacer(GlanceModifier.width(12.dp))
                    AddButton()
                }
                ui.summary.chips.chunked(2).forEach { row ->
                    Spacer(GlanceModifier.height(8.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        row.forEachIndexed { index, category ->
                            if (index > 0) Spacer(GlanceModifier.width(8.dp))
                            Chip(category, GlanceModifier.defaultWeight())
                        }
                        // An odd last button keeps half the width rather than stretching.
                        if (row.size == 1) {
                            Spacer(GlanceModifier.width(8.dp))
                            Spacer(GlanceModifier.defaultWeight())
                        }
                    }
                }
            }
        }
    }
}

/** One category button: opens the quick-add sheet for a cash entry in this category. */
@Composable
private fun Chip(category: Category, modifier: GlanceModifier) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .height(40.dp)
            .background(GlanceTheme.colors.secondaryContainer)
            .cornerRadius(20.dp)
            .clickable(actionStartActivity(QuickAddActivity.intent(context, category.id))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = categoryLabel(context, category),
            style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
            modifier = GlanceModifier.padding(horizontal = 12.dp),
        )
    }
}

/** Cash you should have left; tapping it opens the sheet where you type what you really have. */
@Composable
private fun InHand(inHand: Money) {
    val context = LocalContext.current
    Column(
        modifier = GlanceModifier
            .cornerRadius(12.dp)
            .clickable(actionStartActivity(QuickAddActivity.countIntent(context)))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = context.getString(R.string.widget_in_hand),
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
        )
        Text(
            text = inHand.format(),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

/** The "+" button: the quick-add sheet with every category, spent or received, and a note. */
@Composable
private fun AddButton() {
    val context = LocalContext.current
    val label = context.getString(R.string.widget_add)
    Box(
        modifier = GlanceModifier
            .size(48.dp)
            .background(GlanceTheme.colors.primary)
            .cornerRadius(24.dp)
            .semantics { contentDescription = label }
            .clickable(actionStartActivity(QuickAddActivity.intent(context, null))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+",
            style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 26.sp, fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun SwitchedOff() {
    val context = LocalContext.current
    Column(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(AppLinks.openAppIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = context.getString(R.string.widget_off_title),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium),
        )
        Text(
            text = context.getString(R.string.widget_off_body),
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
        )
    }
}

private fun categoryLabel(context: Context, category: Category): String =
    category.default?.let { context.getString(it.style.label) } ?: category.customName.orEmpty()
