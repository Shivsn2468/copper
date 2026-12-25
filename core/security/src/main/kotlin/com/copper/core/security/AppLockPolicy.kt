package com.copper.core.security

enum class LockState {
    /** Settings not read yet: show nothing, so no data flashes up before a lock. */
    LOADING,

    LOCKED,
    UNLOCKED,
}

/**
 * Decides when Copper is locked. Plain logic with no Android in it, so every rule is tested.
 *
 * - With the lock off, the app is always unlocked.
 * - With it on, a fresh start is locked, and so is a return after at least the chosen delay
 *   in the background.
 * - Time spent in the phone's own PIN screen during a check does not count as background.
 * - Switching the lock on from Settings does not lock you out there and then.
 *
 * [clock] must not jump when the phone's time is changed (on Android, elapsedRealtime).
 */
class AppLockPolicy(private val clock: () -> Long) {
    var state: LockState = LockState.LOADING
        private set

    private var enabled = false
    private var delayMillis = 0L
    private var backgroundSince: Long? = null
    private var checking = false

    fun settingsChanged(enabled: Boolean, delayMillis: Long) {
        val firstRead = state == LockState.LOADING
        this.enabled = enabled
        this.delayMillis = delayMillis
        state = when {
            !enabled -> LockState.UNLOCKED
            firstRead -> LockState.LOCKED
            else -> state
        }
    }

    fun movedToBackground() {
        if (!checking) backgroundSince = clock()
    }

    fun movedToForeground() {
        val since = backgroundSince ?: return
        backgroundSince = null
        if (enabled && state == LockState.UNLOCKED && clock() - since >= delayMillis) {
            state = LockState.LOCKED
        }
    }

    fun checkStarted() {
        checking = true
    }

    fun checkFinished(succeeded: Boolean) {
        checking = false
        if (succeeded && state == LockState.LOCKED) state = LockState.UNLOCKED
    }
}
