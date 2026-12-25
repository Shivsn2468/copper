package com.copper.feature.widget

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Widgets
import androidx.glance.appwidget.updateAll
import com.copper.core.database.LedgerListener
import com.copper.core.database.LedgerRepository
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The cash widget: no tab of its own, and you can switch it off in Settings. */
object CashWidgetFeature : FeatureEntry {
    override val id = FeatureIds.CASH_WIDGET
    override val title = R.string.widget_feature_title
    override val description = R.string.widget_feature_description
    override val icon = Icons.Rounded.Widgets
    override val startRoute: String? = null
    override val canSwitchOff = true

    /** Redraw at once, so the widget shows "switched off" or today's cash straight away. */
    override suspend fun onSwitched(context: Context, on: Boolean) = CashWidget().updateAll(context)
}

/** The widget is created by Android, not Hilt, so it asks for what it needs here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDependencies {
    fun ledger(): LedgerRepository

    fun settings(): SettingsRepository
}

@Module
@InstallIn(SingletonComponent::class)
object WidgetModule {
    /** After every save or delete, redraw the widget. With no widget on the home screen this does nothing. */
    @Provides
    @IntoSet
    fun refreshWidgetOnChange(@ApplicationContext context: Context): LedgerListener =
        LedgerListener { CashWidget().updateAll(context) }
}
