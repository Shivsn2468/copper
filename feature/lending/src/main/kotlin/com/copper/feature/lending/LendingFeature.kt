package com.copper.feature.lending

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Handshake
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.DailyChecks
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.FeatureLink
import com.copper.core.feature.SharedRoutes
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Lending, borrowing and split bills: no tab of its own. Home, Settings and the add/edit screen open
 * its screens. Switched off, everything is kept, and what you marked stays out of spending.
 */
object LendingFeature : FeatureEntry {
    internal const val PERSON_ARG = "id"
    private const val PERSON = "lending/person?$PERSON_ARG={$PERSON_ARG}"

    internal fun person(personId: Long) = "lending/person?$PERSON_ARG=$personId"

    override val id = FeatureIds.LENDING
    override val title = R.string.lending_title
    override val description = R.string.lending_feature_description
    override val icon = Icons.Rounded.Handshake
    override val startRoute: String? = null
    override val canSwitchOff = true
    override val settingsLinks = listOf(FeatureLink(R.string.lending_title, SharedRoutes.LENDING))

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        fun id(name: String) = navArgument(name) {
            type = NavType.LongType
            defaultValue = SharedRoutes.NONE
        }
        graph.composable(SharedRoutes.LENDING) { PeopleRoute(navigator) }
        graph.composable(PERSON, arguments = listOf(id(PERSON_ARG))) { PersonRoute(navigator) }
        graph.composable(
            SharedRoutes.LENDING_MARK,
            arguments = listOf(id(SharedRoutes.LENDING_PAYMENT_ARG), id(SharedRoutes.LENDING_PERSON_ARG)),
        ) { MarkRoute(navigator) }
    }

    override suspend fun onSwitched(context: Context, on: Boolean) {
        val dependencies = dependencies(context)
        if (!on) dependencies.lendingNotifications().cancel()
        dependencies.lendingDailyChecks().refresh()
    }

    override suspend fun needsDailyCheck(context: Context): Boolean = dependencies(context).lendingKeeper().isWaiting()

    override suspend fun onDailyCheck(context: Context) = dependencies(context).lendingKeeper().checkReminders()

    private fun dependencies(context: Context) =
        EntryPointAccessors.fromApplication(context.applicationContext, LendingDependencies::class.java)
}

/** The feature is a plain object, not made by Hilt, so it asks for what it needs here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface LendingDependencies {
    fun lendingKeeper(): LendingKeeper

    fun lendingNotifications(): LendingNotifications

    fun lendingDailyChecks(): DailyChecks
}
