package com.copper.feature.statements

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UploadFile
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.FeatureLink

/**
 * Adding payments from a bank statement: no tab of its own, Settings opens its screen. It needs no
 * permission: you pick the file on Android's own screen.
 */
object StatementsFeature : FeatureEntry {
    private const val ROUTE = "statements"

    override val id = FeatureIds.STATEMENTS
    override val title = R.string.statements_title
    override val description = R.string.statements_feature_description
    override val icon = Icons.Rounded.UploadFile
    override val startRoute: String? = null
    override val canSwitchOff = true
    override val settingsLinks = listOf(FeatureLink(R.string.statements_link, ROUTE))

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(ROUTE) { StatementsRoute(navigator) }
    }
}
