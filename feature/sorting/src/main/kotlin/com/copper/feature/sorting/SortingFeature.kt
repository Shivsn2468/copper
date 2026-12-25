package com.copper.feature.sorting

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.copper.core.database.LedgerRepository
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.FeatureLink
import com.copper.core.feature.SharedRoutes
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

/**
 * Sorting payments into categories: no tab of its own. Home and Settings open its screen. While it
 * is on, payments sort themselves when an SMS is saved and when you open Copper. Switched off,
 * nothing sorts by itself; what is already sorted, and what you taught it, is kept.
 */
object SortingFeature : FeatureEntry {
    override val id = FeatureIds.SORTING
    override val title = R.string.sorting_feature_title
    override val description = R.string.sorting_feature_description
    override val icon = Icons.Rounded.Category
    override val startRoute: String? = null
    override val canSwitchOff = true

    override val settingsLinks = listOf(
        FeatureLink(R.string.sorting_title, SharedRoutes.SORT_PAYMENTS) { context ->
            ledger(context).observeUnsorted().first().size
        },
    )

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(SharedRoutes.SORT_PAYMENTS) { SortRoute(navigator) }
    }

    override suspend fun onSwitched(context: Context, on: Boolean) {
        if (on) ledger(context).sortUnsorted()
    }

    override suspend fun onAppOpened(context: Context) {
        ledger(context).sortUnsorted()
    }

    private fun ledger(context: Context): LedgerRepository =
        EntryPointAccessors.fromApplication(context.applicationContext, SortingDependencies::class.java).ledger()
}

/** The feature is a plain object, not made by Hilt, so it asks for what it needs here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SortingDependencies {
    fun ledger(): LedgerRepository
}
