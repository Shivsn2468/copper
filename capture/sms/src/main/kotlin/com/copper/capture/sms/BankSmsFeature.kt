package com.copper.capture.sms

import android.Manifest
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.FeatureLink
import dagger.hilt.android.EntryPointAccessors

/**
 * Bank SMS: no tab of its own. Its switch in Settings asks for SMS permission and shows as off
 * until it is granted. Switching on reads this month's bank SMS; after that each new one is saved
 * as it arrives, and anything missed is picked up when you open Copper. Under the switch,
 * "Add older payments" reads earlier months of the year when you ask, and "Unrecognised messages"
 * lists bank SMS it couldn't read.
 */
object BankSmsFeature : FeatureEntry {
    override val id = FeatureIds.BANK_SMS
    override val title = R.string.sms_feature_title
    override val description = R.string.sms_feature_description
    override val icon = Icons.Rounded.Sms
    override val startRoute: String? = null
    override val canSwitchOff = true
    override val requiredPermissions = listOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)

    private const val OLDER_ROUTE = "bank_sms/older"
    private const val UNRECOGNISED_ROUTE = "bank_sms/unrecognised"

    override val settingsLinks = listOf(
        FeatureLink(R.string.sms_older_title, OLDER_ROUTE),
        FeatureLink(R.string.sms_unrecognised_title, UNRECOGNISED_ROUTE) { context -> Unrecognised.load(context).size },
    )

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(OLDER_ROUTE) {
            val context = LocalContext.current
            OlderPaymentsRoute(capture = remember { capture(context) }, onBack = navigator::back)
        }
        graph.composable(UNRECOGNISED_ROUTE) { UnrecognisedRoute(onBack = navigator::back) }
    }

    override suspend fun onSwitched(context: Context, on: Boolean) {
        if (on) capture(context).catchUpInBackground()
    }

    override suspend fun onAppOpened(context: Context) {
        capture(context).catchUpInBackground()
    }

    private fun capture(context: Context) =
        EntryPointAccessors.fromApplication(context.applicationContext, SmsDependencies::class.java).smsCapture()
}
