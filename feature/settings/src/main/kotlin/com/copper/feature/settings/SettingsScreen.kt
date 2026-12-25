package com.copper.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.CopperTheme
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.FeatureLink
import com.copper.core.feature.SpecialAccess
import com.copper.core.feature.hasAccess
import com.copper.core.security.DeviceCheckAvailability
import com.copper.core.security.DeviceCheckResult
import com.copper.core.security.deviceCheckAvailability
import com.copper.core.security.rememberDeviceCheck
import com.copper.core.settings.AppLockSettings
import com.copper.core.settings.LockDelay

@Composable
internal fun SettingsRoute(navigator: AppNavigator, viewModel: SettingsViewModel = hiltViewModel()) {
    val appLock by viewModel.appLock.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    val checkTitle = stringResource(R.string.settings_lock_check_title)
    val noScreenLock = stringResource(R.string.settings_lock_no_screen_lock)
    val unavailable = stringResource(R.string.settings_lock_unavailable)

    // Switching the lock on first proves that the check works, so you cannot lock yourself out.
    val check = rememberDeviceCheck(viewModel.lockController) { result ->
        when (result) {
            DeviceCheckResult.Succeeded -> {
                message = null
                viewModel.setLockEnabled(true)
            }
            is DeviceCheckResult.Failed -> message = result.message.ifBlank { null }
        }
    }

    val featuresOff by viewModel.switchedOffFeatures.collectAsStateWithLifecycle()

    // Features that need an Android permission (Bank SMS) or special access (payment notifications)
    // show as off until it is granted. Checked again whenever Settings comes back, in case it was
    // changed in Android's settings.
    var missing by remember { mutableStateOf(withoutAccess(context, viewModel.switchableFeatures)) }
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        missing = withoutAccess(context, viewModel.switchableFeatures)
        resumed++
        onPauseOrDispose { }
    }

    // Counts after links such as "Unrecognised messages (2)", for switched-on features, fresh on each visit.
    var linkCounts by remember { mutableStateOf(emptyMap<String, Int>()) }
    LaunchedEffect(resumed, featuresOff, missing) {
        linkCounts = viewModel.switchableFeatures
            .filter { it.id !in featuresOff && it.id !in missing }
            .flatMap { it.settingsLinks }
            .mapNotNull { link -> link.count?.let { count -> link.route to count(context.applicationContext) } }
            .toMap()
    }
    // Once its permissions are granted: a feature that also needs special access is switched on
    // first (so Android lists it), then Android's page opens; the switch shows on after you allow it there.
    fun switchOnWithAccess(feature: FeatureEntry) {
        val access = feature.specialAccess
        if (access == null || access.isGranted(context)) {
            viewModel.setFeatureOn(feature, true)
        } else {
            viewModel.setFeatureOn(feature, true) { openSpecialAccess(context, access) }
        }
    }

    var asking by remember { mutableStateOf<FeatureEntry?>(null) }
    var refused by remember { mutableStateOf(emptySet<String>()) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val feature = asking ?: return@rememberLauncherForActivityResult
        asking = null
        missing = withoutAccess(context, viewModel.switchableFeatures)
        if (!hasPermissions(context, feature)) {
            refused = refused + feature.id
        } else {
            refused = refused - feature.id
            switchOnWithAccess(feature)
        }
    }

    SettingsScreen(
        appLock = appLock,
        message = message,
        features = viewModel.switchableFeatures,
        featuresOff = featuresOff + missing,
        refused = refused,
        linkCounts = linkCounts,
        onLinkClicked = { navigator.open(it.route) },
        onOpenAndroidSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        },
        onFeatureToggled = { feature, on ->
            if (on && feature.id in missing) {
                if (hasPermissions(context, feature)) {
                    switchOnWithAccess(feature)
                } else {
                    asking = feature
                    askPermission.launch(feature.requiredPermissions.toTypedArray())
                }
            } else {
                viewModel.setFeatureOn(feature, on)
            }
        },
        onLockToggled = { turnOn ->
            if (!turnOn) {
                message = null
                viewModel.setLockEnabled(false)
            } else {
                when (deviceCheckAvailability(context)) {
                    DeviceCheckAvailability.AVAILABLE -> check(checkTitle)
                    DeviceCheckAvailability.NO_SCREEN_LOCK -> message = noScreenLock
                    DeviceCheckAvailability.UNAVAILABLE -> message = unavailable
                }
            }
        },
        onDelayChosen = viewModel::setLockDelay,
    )
}

@Composable
internal fun SettingsScreen(
    appLock: AppLockSettings?,
    message: String?,
    onLockToggled: (Boolean) -> Unit,
    onDelayChosen: (LockDelay) -> Unit,
    modifier: Modifier = Modifier,
    features: List<FeatureEntry> = emptyList(),
    featuresOff: Set<String> = emptySet(),
    refused: Set<String> = emptySet(),
    linkCounts: Map<String, Int> = emptyMap(),
    onLinkClicked: (FeatureLink) -> Unit = {},
    onOpenAndroidSettings: () -> Unit = {},
    onFeatureToggled: (FeatureEntry, Boolean) -> Unit = { _, _ -> },
) {
    var choosingDelay by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        )
        SectionTitle(R.string.settings_section_security)

        // Nothing to show until the saved settings are read; avoids a switch that jumps.
        if (appLock == null) return@Column

        ListItem(
            supportingContent = { Text(stringResource(R.string.settings_lock_summary)) },
            trailingContent = { Switch(checked = appLock.enabled, onCheckedChange = null) },
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .toggleable(value = appLock.enabled, role = Role.Switch, onValueChange = onLockToggled),
        ) {
            Text(stringResource(R.string.settings_lock_title))
        }
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        if (appLock.enabled) {
            ListItem(
                supportingContent = { Text(stringResource(appLock.delay.label)) },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .selectable(selected = false, role = Role.Button, onClick = { choosingDelay = true }),
            ) {
                Text(stringResource(R.string.settings_lock_delay_title))
            }
        }

        if (features.isNotEmpty()) {
            SectionTitle(R.string.settings_section_features)
            features.forEach { feature ->
                val on = feature.id !in featuresOff
                ListItem(
                    supportingContent = feature.description?.let { { Text(stringResource(it)) } },
                    trailingContent = { Switch(checked = on, onCheckedChange = null) },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .toggleable(value = on, role = Role.Switch, onValueChange = { onFeatureToggled(feature, it) }),
                ) {
                    Text(stringResource(feature.title))
                }
                if (on) {
                    feature.settingsLinks.forEach { link ->
                        val title = stringResource(link.title)
                        ListItem(
                            headlineContent = { Text(linkCounts[link.route]?.let { "$title ($it)" } ?: title) },
                            trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null) },
                            modifier = Modifier
                                .padding(start = 24.dp, end = 8.dp)
                                .clickable(role = Role.Button, onClick = { onLinkClicked(link) }),
                        )
                    }
                }
                if (feature.id in refused) {
                    // Android won't ask again after "Don't allow" twice, so point to its own settings.
                    Text(
                        text = stringResource(R.string.settings_permission_refused),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    TextButton(onClick = onOpenAndroidSettings, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(stringResource(R.string.settings_open_android_settings))
                    }
                }
            }
        }
    }

    if (choosingDelay && appLock != null) {
        DelayDialog(
            current = appLock.delay,
            onChosen = {
                onDelayChosen(it)
                choosingDelay = false
            },
            onDismiss = { choosingDelay = false },
        )
    }
}

/** Ids of the features whose Android permissions or special access aren't all granted. */
private fun withoutAccess(context: Context, features: List<FeatureEntry>): Set<String> =
    features.filterNot { it.hasAccess(context) }.map { it.id }.toSet()

private fun hasPermissions(context: Context, feature: FeatureEntry): Boolean =
    feature.requiredPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

/** Opens Android's page for [access], or its more general page if this phone has no such page. */
private fun openSpecialAccess(context: Context, access: SpecialAccess) {
    try {
        context.startActivity(access.settingsIntent(context))
    } catch (e: ActivityNotFoundException) {
        access.fallbackIntent(context)?.let { fallback ->
            try {
                context.startActivity(fallback)
            } catch (e: ActivityNotFoundException) {
                // Nothing to open; the switch stays off.
            }
        }
    }
}

@Composable
private fun SectionTitle(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

@Composable
private fun DelayDialog(current: LockDelay, onChosen: (LockDelay) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_lock_delay_title)) },
        text = {
            Column(Modifier.selectableGroup()) {
                LockDelay.entries.forEach { delay ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = delay == current, role = Role.RadioButton, onClick = { onChosen(delay) })
                            .padding(vertical = 12.dp),
                    ) {
                        RadioButton(selected = delay == current, onClick = null)
                        Text(stringResource(delay.label), modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

@get:StringRes
private val LockDelay.label: Int
    get() = when (this) {
        LockDelay.IMMEDIATELY -> R.string.settings_lock_delay_immediately
        LockDelay.SECONDS_30 -> R.string.settings_lock_delay_30_seconds
        LockDelay.MINUTE_1 -> R.string.settings_lock_delay_1_minute
        LockDelay.MINUTES_5 -> R.string.settings_lock_delay_5_minutes
        LockDelay.MINUTES_15 -> R.string.settings_lock_delay_15_minutes
    }

@Preview
@Composable
private fun SettingsOff() = CopperTheme(darkTheme = false) {
    Surface { SettingsScreen(AppLockSettings(), null, {}, {}) }
}

@Preview
@Composable
private fun SettingsOnDark() = CopperTheme(darkTheme = true) {
    Surface { SettingsScreen(AppLockSettings(enabled = true), null, {}, {}) }
}
