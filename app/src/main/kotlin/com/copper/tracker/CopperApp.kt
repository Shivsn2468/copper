package com.copper.tracker

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.SharedRoutes

/**
 * A new entry asked for from outside the app: the widget's quick-add sheet, after you tap
 * "More". It carries what was typed there, so nothing has to be typed twice.
 */
data class NewEntryRequest(
    val accountId: Long,
    val categoryId: Long?,
    val amountPaise: Long? = null,
    val received: Boolean = false,
    val note: String? = null,
)

/**
 * The app shell: a navigation bar and screens, both built from the registered features.
 * [newEntry], when set, opens the add screen once; [onNewEntryOpened] then clears it. [screen] does the
 * same for a screen a notification asked for.
 */
@Composable
fun CopperApp(
    features: List<FeatureEntry>,
    modifier: Modifier = Modifier,
    newEntry: NewEntryRequest? = null,
    onNewEntryOpened: () -> Unit = {},
    screen: String? = null,
    onScreenOpened: () -> Unit = {},
) {
    val navController = rememberNavController()
    val navigator = remember(navController) { ShellNavigator(navController) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // Features without a screen of their own (the widget) get no tab.
    val tabs = remember(features) { features.mapNotNull { f -> f.startRoute?.let { route -> f to route } } }
    // The bar shows on each feature's main screen, and hides on screens such as the editor.
    val onMainScreen = currentRoute == null || tabs.any { (_, route) -> route == currentRoute }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            // A bar with a single destination has nothing to switch to.
            if (tabs.size > 1 && onMainScreen) {
                NavigationBar {
                    tabs.forEach { (feature, route) ->
                        NavigationBarItem(
                            selected = currentRoute == route,
                            onClick = { navController.openTab(route) },
                            icon = { Icon(feature.icon, contentDescription = null) },
                            label = { Text(stringResource(feature.title)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = tabs.first().second,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            features.forEach { it.addScreens(this, navigator) }
        }
        // After NavHost, so its screens are known before the add screen is opened.
        LaunchedEffect(newEntry) {
            if (newEntry != null) {
                // Not single-top: a second tap opens a fresh add screen with the new category.
                navController.navigate(
                    SharedRoutes.newTransaction(
                        accountId = newEntry.accountId,
                        categoryId = newEntry.categoryId,
                        amountPaise = newEntry.amountPaise,
                        received = newEntry.received,
                        note = newEntry.note,
                    ),
                )
                onNewEntryOpened()
            }
        }
        LaunchedEffect(screen) {
            if (screen != null) {
                // A feature that was removed has no screen to open.
                if (navController.graph.findNode(screen) != null) navigator.open(screen)
                onScreenOpened()
            }
        }
    }
}

/** Switches tabs the way Android's own apps do: one copy of each, and each keeps its place. */
private fun NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private class ShellNavigator(private val navController: NavHostController) : AppNavigator {
    override fun openTransactionEditor(transactionId: Long?) {
        navController.navigate(SharedRoutes.transactionEditor(transactionId)) { launchSingleTop = true }
    }

    override fun openTransactions() = navController.openTab(SharedRoutes.TRANSACTIONS)

    override fun open(route: String) {
        navController.navigate(route) { launchSingleTop = true }
    }

    override fun back() {
        navController.popBackStack()
    }
}
