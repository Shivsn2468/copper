package com.copper.feature.budgets

import android.Manifest
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Savings
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.copper.core.database.LedgerListener
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.FeatureLink
import com.copper.core.feature.SharedRoutes
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * Monthly limits with alerts at 80% and 100%: no tab of its own. Home and Settings open its screen.
 * Switched off, nothing is checked and no alert is shown; your limits are kept.
 */
object BudgetsFeature : FeatureEntry {
    override val id = FeatureIds.BUDGETS
    override val title = R.string.budgets_title
    override val description = R.string.budgets_feature_description
    override val icon = Icons.Rounded.Savings
    override val startRoute: String? = null
    override val canSwitchOff = true
    override val requiredPermissions = listOf(Manifest.permission.POST_NOTIFICATIONS)
    override val settingsLinks = listOf(FeatureLink(R.string.budgets_title, SharedRoutes.BUDGETS))

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(SharedRoutes.BUDGETS) { BudgetsRoute(navigator) }
    }

    override suspend fun onSwitched(context: Context, on: Boolean) {
        val dependencies = EntryPointAccessors.fromApplication(context.applicationContext, BudgetDependencies::class.java)
        if (on) dependencies.keeper().startQuietly() else dependencies.notifications().clear()
    }
}

/** The feature is a plain object, not made by Hilt, so it asks for what it needs here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface BudgetDependencies {
    fun keeper(): BudgetKeeper

    fun notifications(): BudgetNotifications
}

@Module
@InstallIn(SingletonComponent::class)
internal object BudgetsModule {
    /** After every save or delete, see whether a budget reached a threshold. */
    @Provides
    @IntoSet
    fun checkBudgetsOnChange(keeper: BudgetKeeper): LedgerListener = LedgerListener { keeper.ledgerChanged() }
}
