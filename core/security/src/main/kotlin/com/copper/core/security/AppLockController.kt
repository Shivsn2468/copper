package com.copper.core.security

import android.os.SystemClock
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Applies [AppLockPolicy] for the whole app. It lives as long as the app's process, so
 * turning the phone sideways never re-locks it. All calls come from the main thread.
 */
@Singleton
class AppLockController @Inject constructor(private val settings: SettingsRepository) {
    private val policy = AppLockPolicy(clock = SystemClock::elapsedRealtime)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(policy.state)

    val state: StateFlow<LockState> = _state.asStateFlow()

    init {
        scope.launch {
            settings.appLock.collect {
                policy.settingsChanged(it.enabled, it.delay.millis)
                publish()
            }
        }
    }

    fun movedToBackground() = update { policy.movedToBackground() }

    fun movedToForeground() = update { policy.movedToForeground() }

    fun checkStarted() = update { policy.checkStarted() }

    fun checkFinished(succeeded: Boolean) = update { policy.checkFinished(succeeded) }

    /** Used when the phone no longer has a screen lock, so Copper cannot check it is you. */
    fun turnOffLock() {
        scope.launch { settings.setAppLockEnabled(false) }
    }

    private inline fun update(change: () -> Unit) {
        change()
        publish()
    }

    private fun publish() {
        _state.value = policy.state
    }
}
