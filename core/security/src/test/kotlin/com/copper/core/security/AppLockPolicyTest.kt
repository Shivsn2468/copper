package com.copper.core.security

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockPolicyTest {
    private var now = 1_000_000L
    private val minute = 60_000L
    private val policy = AppLockPolicy(clock = { now })

    private fun background(forMillis: Long) {
        policy.movedToBackground()
        now += forMillis
        policy.movedToForeground()
    }

    @Test
    fun `nothing shows until the settings are read`() {
        assertEquals(LockState.LOADING, policy.state)
    }

    @Test
    fun `with the lock off the app is never locked`() {
        policy.settingsChanged(enabled = false, delayMillis = 0)
        assertEquals(LockState.UNLOCKED, policy.state)
        background(forMillis = 60 * minute)
        assertEquals(LockState.UNLOCKED, policy.state)
    }

    @Test
    fun `with the lock on a fresh start is locked until the check succeeds`() {
        policy.settingsChanged(enabled = true, delayMillis = minute)
        assertEquals(LockState.LOCKED, policy.state)
        policy.checkStarted()
        policy.checkFinished(succeeded = false)
        assertEquals(LockState.LOCKED, policy.state)
        policy.checkStarted()
        policy.checkFinished(succeeded = true)
        assertEquals(LockState.UNLOCKED, policy.state)
    }

    @Test
    fun `a short trip to the background does not lock, a long one does`() {
        policy.settingsChanged(enabled = true, delayMillis = minute)
        policy.checkFinished(succeeded = true)
        background(forMillis = minute - 1)
        assertEquals(LockState.UNLOCKED, policy.state)
        background(forMillis = minute)
        assertEquals(LockState.LOCKED, policy.state)
    }

    @Test
    fun `with no delay any trip to the background locks`() {
        policy.settingsChanged(enabled = true, delayMillis = 0)
        policy.checkFinished(succeeded = true)
        background(forMillis = 0)
        assertEquals(LockState.LOCKED, policy.state)
    }

    @Test
    fun `time in the phone's PIN screen does not count as background`() {
        policy.settingsChanged(enabled = true, delayMillis = 0)
        policy.checkStarted()
        background(forMillis = 30_000) // the PIN screen covers Copper
        policy.checkFinished(succeeded = true)
        assertEquals(LockState.UNLOCKED, policy.state)
        background(forMillis = 1)
        assertEquals(LockState.LOCKED, policy.state)
    }

    @Test
    fun `switching the lock on in Settings does not lock you out at once`() {
        policy.settingsChanged(enabled = false, delayMillis = minute)
        policy.settingsChanged(enabled = true, delayMillis = minute)
        assertEquals(LockState.UNLOCKED, policy.state)
        background(forMillis = minute)
        assertEquals(LockState.LOCKED, policy.state)
    }

    @Test
    fun `switching the lock off unlocks`() {
        policy.settingsChanged(enabled = true, delayMillis = minute)
        policy.settingsChanged(enabled = false, delayMillis = minute)
        assertEquals(LockState.UNLOCKED, policy.state)
    }

    @Test
    fun `returning without having left does nothing`() {
        policy.settingsChanged(enabled = true, delayMillis = 0)
        policy.checkFinished(succeeded = true)
        policy.movedToForeground()
        assertEquals(LockState.UNLOCKED, policy.state)
    }
}
