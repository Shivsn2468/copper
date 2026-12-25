package com.copper.feature.search

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes

/**
 * Finds saved payments by name, note, category, amount, date and account: no tab of its own.
 * Transactions shows a magnifying glass while it is switched on. It only reads what is saved.
 */
object SearchFeature : FeatureEntry {
    override val id = FeatureIds.SEARCH
    override val title = R.string.search_title
    override val description = R.string.search_feature_description
    override val icon = Icons.Rounded.Search
    override val startRoute: String? = null
    override val canSwitchOff = true

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(SharedRoutes.SEARCH) { SearchRoute(navigator) }
    }
}
