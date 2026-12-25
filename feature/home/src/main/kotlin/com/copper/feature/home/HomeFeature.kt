package com.copper.feature.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry

object HomeFeature : FeatureEntry {
    override val id = "home"
    override val title = R.string.home_title
    override val icon = Icons.Rounded.Home
    override val startRoute = "home"

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(startRoute) { HomeRoute(navigator) }
    }
}
