package com.copper.feature.insights

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes

/**
 * Spending by category for any month or year: no tab of its own. Home's "Where it went" opens it
 * while it is switched on. It only reads what is already saved.
 */
object InsightsFeature : FeatureEntry {
    override val id = FeatureIds.INSIGHTS
    override val title = R.string.insights_title
    override val description = R.string.insights_feature_description
    override val icon = Icons.Rounded.BarChart
    override val startRoute: String? = null
    override val canSwitchOff = true

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(SharedRoutes.SPENDING) { SpendingRoute(navigator) }
    }
}
