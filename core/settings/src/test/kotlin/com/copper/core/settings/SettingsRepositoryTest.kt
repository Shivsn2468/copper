package com.copper.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.store(file: File = File(folder.root, "test.preferences_pb")) =
        PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })

    @Test
    fun `the app lock starts off with a one-minute delay`() = runTest {
        assertEquals(AppLockSettings(enabled = false, delay = LockDelay.MINUTE_1), SettingsRepository(store()).appLock.first())
    }

    @Test
    fun `changes are saved and read back`() = runTest {
        val settings = SettingsRepository(store())
        settings.setAppLockEnabled(true)
        settings.setLockDelay(LockDelay.MINUTES_5)
        assertEquals(AppLockSettings(enabled = true, delay = LockDelay.MINUTES_5), settings.appLock.first())
        settings.setAppLockEnabled(false)
        assertEquals(AppLockSettings(enabled = false, delay = LockDelay.MINUTES_5), settings.appLock.first())
    }

    @Test
    fun `an unknown delay falls back to one minute`() = runTest {
        val store = store()
        store.edit { it[stringPreferencesKey("app_lock_delay")] = "HOURS_2" }
        assertEquals(LockDelay.MINUTE_1, SettingsRepository(store).appLock.first().delay)
    }

    @Test
    fun `every feature starts on and can be switched off and on again`() = runTest {
        val file = File(folder.root, "features.preferences_pb")
        val settings = SettingsRepository(store(file))
        assertEquals(emptySet<String>(), settings.switchedOffFeatures.first())
        settings.setFeatureOn("cash_widget", false)
        settings.setFeatureOn("insights", false)
        assertEquals(setOf("cash_widget", "insights"), settings.switchedOffFeatures.first())
        settings.setFeatureOn("cash_widget", true)
        assertEquals(setOf("insights"), settings.switchedOffFeatures.first())
    }
}
