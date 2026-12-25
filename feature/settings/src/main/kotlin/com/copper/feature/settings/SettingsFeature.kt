package com.copper.feature.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry

/** Settings is part of the shell's furniture: unlike other features it cannot be switched off. */
object SettingsFeature : FeatureEntry {
    override val id = "settings"
    override val title = R.string.settings_title
    override val icon = Icons.Rounded.Settings
    override val startRoute = "settings"

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(startRoute) { SettingsRoute(navigator) }
    }
}
