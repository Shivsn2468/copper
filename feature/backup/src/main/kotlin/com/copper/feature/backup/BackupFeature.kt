package com.copper.feature.backup

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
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
 * A backup file locked with a password, and restoring one: no tab of its own, Settings and the monthly
 * reminder open its screen. It needs no permission: you pick the file on Android's own screen.
 */
object BackupFeature : FeatureEntry {
    override val id = FeatureIds.BACKUP
    override val title = R.string.backup_title
    override val description = R.string.backup_feature_description
    override val icon = Icons.Rounded.Save
    override val startRoute: String? = null
    override val canSwitchOff = true
    override val settingsLinks = listOf(FeatureLink(R.string.backup_title, SharedRoutes.BACKUP))

    override fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {
        graph.composable(SharedRoutes.BACKUP) { BackupRoute(navigator) }
    }

    override suspend fun onSwitched(context: Context, on: Boolean) {
        val dependencies = dependencies(context)
        if (!on) dependencies.backupReminder().clear()
        dependencies.backupDailyChecks().refresh()
    }

    override suspend fun needsDailyCheck(context: Context): Boolean = dependencies(context).backupReminder().isNeeded()

    override suspend fun onDailyCheck(context: Context) = dependencies(context).backupReminder().check()

    private fun dependencies(context: Context) =
        EntryPointAccessors.fromApplication(context.applicationContext, BackupDependencies::class.java)
}

/** The feature is a plain object, not made by Hilt, so it asks for what it needs here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface BackupDependencies {
    fun backupReminder(): BackupReminder

    fun backupDailyChecks(): DailyChecks
}
