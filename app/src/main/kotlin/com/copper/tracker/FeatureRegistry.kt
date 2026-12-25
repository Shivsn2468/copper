package com.copper.tracker

import com.copper.capture.notifications.PaymentNotificationsFeature
import com.copper.capture.sms.BankSmsFeature
import com.copper.core.feature.DailyChecks
import com.copper.core.feature.FeatureCatalog
import com.copper.core.feature.FeatureEntry
import com.copper.feature.backup.BackupFeature
import com.copper.feature.bills.BillsFeature
import com.copper.feature.budgets.BudgetsFeature
import com.copper.feature.home.HomeFeature
import com.copper.feature.insights.InsightsFeature
import com.copper.feature.lending.LendingFeature
import com.copper.feature.search.SearchFeature
import com.copper.feature.settings.SettingsFeature
import com.copper.feature.sorting.SortingFeature
import com.copper.feature.statements.StatementsFeature
import com.copper.feature.transactions.TransactionsFeature
import com.copper.feature.widget.CashWidgetFeature
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Every feature in the app. Those with a tab appear in the navigation bar in this order; the
 * first one is the start screen.
 */
val featureRegistry: List<FeatureEntry> = listOf(
    HomeFeature,
    TransactionsFeature,
    SettingsFeature,
    CashWidgetFeature,
    BankSmsFeature,
    PaymentNotificationsFeature,
    SortingFeature,
    InsightsFeature,
    BudgetsFeature,
    BillsFeature,
    LendingFeature,
    SearchFeature,
    BackupFeature,
    StatementsFeature,
)

/** Lets Settings list the features it can switch off, without depending on them. */
@Module
@InstallIn(SingletonComponent::class)
object FeatureCatalogModule {
    @Provides
    @Singleton
    fun featureCatalog(): FeatureCatalog = FeatureCatalog(featureRegistry)

    /** Lets a feature start or stop the daily job, without knowing how it runs. */
    @Provides
    fun dailyChecks(schedule: DailyCheckSchedule): DailyChecks = schedule
}
