package com.copper.feature.bills

import android.Manifest
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.copper.core.database.BillRepository
import com.copper.core.database.LedgerListener
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.DailyChecks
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
 * Subscriptions and bills, with a reminder before each due date: no tab of its own. Home and
 * Settings open its screen. Switched off, nothing is checked or shown; your bills are kept.
 */
object BillsFeature : FeatureEntry {
    internal const val ID_ARG = "id"
    internal const val NEW_BILL = -1L
    private const val EDITOR = "bills/edit?$ID_ARG={$ID_ARG}"

    internal fun editor(billId: Long = NEW_BILL) = "bills/edit?$ID_ARG=$billId"

    override val id = FeatureIds.BILLS
    override val title = R.string.bills_title
    override val description = R.string.bills_feature_description
    override val icon = Icons.Rounded.EventRepeat
    override val startRoute: String? = null
    override val canSwitchOff = true
    override val requiredPermissions = listOf(Manifest.permission.POST_NOTIFICATIONS)
    override val settingsLinks = listOf(FeatureLink(R.string.bills_title, SharedRoutes.BILLS))

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(SharedRoutes.BILLS) { BillsRoute(navigator) }
        graph.composable(
            EDITOR,
            arguments = listOf(
                navArgument(ID_ARG) {
                    type = NavType.LongType
                    defaultValue = NEW_BILL
                },
            ),
        ) { BillEditorRoute(navigator) }
    }

    /** Switched on again, it catches up on what was paid meanwhile. */
    override suspend fun onSwitched(context: Context, on: Boolean) {
        val dependencies = dependencies(context)
        if (on) dependencies.billKeeper().ledgerChanged() else dependencies.billNotifications().clear()
        dependencies.dailyChecks().refresh()
    }

    override suspend fun needsDailyCheck(context: Context): Boolean = dependencies(context).billRepository().records().bills.isNotEmpty()

    override suspend fun onDailyCheck(context: Context) {
        dependencies(context).billKeeper().checkReminders()
    }

    private fun dependencies(context: Context) =
        EntryPointAccessors.fromApplication(context.applicationContext, BillDependencies::class.java)
}

/** The feature is a plain object, not made by Hilt, so it asks for what it needs here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface BillDependencies {
    fun billKeeper(): BillKeeper

    fun billNotifications(): BillNotifications

    fun billRepository(): BillRepository

    fun dailyChecks(): DailyChecks
}

@Module
@InstallIn(SingletonComponent::class)
internal object BillsModule {
    /** After every save or delete, see whether a bill was paid. */
    @Provides
    @IntoSet
    fun checkBillsOnChange(keeper: BillKeeper): LedgerListener = LedgerListener { keeper.ledgerChanged() }
}
