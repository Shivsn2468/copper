package com.copper.feature.transactions

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.SharedRoutes

object TransactionsFeature : FeatureEntry {
    override val id = "transactions"
    override val title = R.string.transactions_title
    override val icon = Icons.AutoMirrored.Rounded.ReceiptLong
    override val startRoute = SharedRoutes.TRANSACTIONS

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(startRoute) { TransactionsRoute(navigator) }
        graph.composable(
            route = SharedRoutes.TRANSACTION_EDITOR,
            arguments = listOf(
                navArgument(SharedRoutes.TRANSACTION_ID_ARG) {
                    type = NavType.LongType
                    defaultValue = SharedRoutes.NEW_TRANSACTION_ID
                },
                navArgument(SharedRoutes.ACCOUNT_ID_ARG) {
                    type = NavType.LongType
                    defaultValue = SharedRoutes.NONE
                },
                navArgument(SharedRoutes.CATEGORY_ID_ARG) {
                    type = NavType.LongType
                    defaultValue = SharedRoutes.NONE
                },
                navArgument(SharedRoutes.AMOUNT_ARG) {
                    type = NavType.LongType
                    defaultValue = SharedRoutes.NONE
                },
                navArgument(SharedRoutes.RECEIVED_ARG) {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument(SharedRoutes.NOTE_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { EditorRoute(navigator) }
    }
}
