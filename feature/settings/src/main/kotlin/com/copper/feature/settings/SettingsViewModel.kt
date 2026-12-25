package com.copper.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.feature.FeatureCatalog
import com.copper.core.feature.FeatureEntry
import com.copper.core.security.AppLockController
import com.copper.core.settings.AppLockSettings
import com.copper.core.settings.LockDelay
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    val lockController: AppLockController,
    catalog: FeatureCatalog,
    @param:ApplicationContext private val appContext: Context,
) : ViewModel() {

    /** Null until the settings file has been read. */
    val appLock: StateFlow<AppLockSettings?> =
        settings.appLock.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The features Settings offers a switch for, in registry order. */
    val switchableFeatures: List<FeatureEntry> = catalog.switchable

    val switchedOffFeatures: StateFlow<Set<String>> =
        settings.switchedOffFeatures.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Remembers the switch, tells the feature, then runs [then] (e.g. opening Android's settings page). */
    fun setFeatureOn(feature: FeatureEntry, on: Boolean, then: () -> Unit = {}) {
        viewModelScope.launch {
            settings.setFeatureOn(feature.id, on)
            feature.onSwitched(appContext, on)
            then()
        }
    }

    fun setLockEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setAppLockEnabled(enabled) }
    }

    fun setLockDelay(delay: LockDelay) {
        viewModelScope.launch { settings.setLockDelay(delay) }
    }
}
