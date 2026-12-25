package com.copper.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** How long Copper may sit in the background before the app lock asks again. */
enum class LockDelay(val millis: Long) {
    IMMEDIATELY(0),
    SECONDS_30(30_000),
    MINUTE_1(60_000),
    MINUTES_5(5 * 60_000),
    MINUTES_15(15 * 60_000),
}

/** The app lock is off until you switch it on (D-020). */
data class AppLockSettings(
    val enabled: Boolean = false,
    val delay: LockDelay = LockDelay.MINUTE_1,
)

/** When the last backup was made and when Copper last reminded you, in epoch milliseconds; null for never. */
data class BackupTimes(val madeAt: Long?, val remindedAt: Long?)

/** Small settings, kept on the phone with DataStore. Never synced or backed up. */
@Singleton
class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {

    val appLock: Flow<AppLockSettings> = store.data
        .map { prefs ->
            AppLockSettings(
                enabled = prefs[LOCK_ENABLED] ?: false,
                // An unknown stored name (e.g. from a future version) falls back to the default.
                delay = prefs[LOCK_DELAY]?.let { name -> LockDelay.entries.firstOrNull { it.name == name } }
                    ?: LockDelay.MINUTE_1,
            )
        }
        .distinctUntilChanged()

    suspend fun setAppLockEnabled(enabled: Boolean) {
        store.edit { it[LOCK_ENABLED] = enabled }
    }

    suspend fun setLockDelay(delay: LockDelay) {
        store.edit { it[LOCK_DELAY] = delay.name }
    }

    /**
     * Ids of the features you switched off in Settings. Every feature starts on, so only the
     * ones you turned off are stored; their data is kept.
     */
    val switchedOffFeatures: Flow<Set<String>> = store.data
        .map { prefs -> prefs[FEATURES_OFF].orEmpty() }
        .distinctUntilChanged()

    suspend fun setFeatureOn(id: String, on: Boolean) {
        store.edit { prefs ->
            val off = prefs[FEATURES_OFF].orEmpty()
            prefs[FEATURES_OFF] = if (on) off - id else off + id
        }
    }

    /**
     * When the newest bank SMS Copper has read was sent (epoch milliseconds), or null before the
     * first import. Catching up starts from here, so old entries you deleted don't come back.
     */
    val smsReadUpTo: Flow<Long?> = store.data
        .map { prefs -> prefs[SMS_READ_UP_TO] }
        .distinctUntilChanged()

    /** Moves the mark forward only; an older time is ignored. */
    suspend fun setSmsReadUpTo(millis: Long) {
        store.edit { prefs ->
            if (millis > (prefs[SMS_READ_UP_TO] ?: Long.MIN_VALUE)) prefs[SMS_READ_UP_TO] = millis
        }
    }

    /**
     * Puts back what a backup kept: the features that were off, and how far bank SMS had been read. The
     * mark may move back here, so messages newer than the backup are read again.
     */
    suspend fun restore(featuresOff: Set<String>, smsReadUpTo: Long?) {
        store.edit { prefs ->
            prefs[FEATURES_OFF] = featuresOff
            if (smsReadUpTo == null) prefs.remove(SMS_READ_UP_TO) else prefs[SMS_READ_UP_TO] = smsReadUpTo
        }
    }

    val backupTimes: Flow<BackupTimes> = store.data
        .map { prefs -> BackupTimes(prefs[BACKED_UP_AT], prefs[BACKUP_REMINDED_AT]) }
        .distinctUntilChanged()

    /** Moves forward only: restoring an old backup doesn't hide a newer one. */
    suspend fun setBackedUpAt(millis: Long) {
        store.edit { prefs -> prefs[BACKED_UP_AT] = maxOf(millis, prefs[BACKED_UP_AT] ?: millis) }
    }

    suspend fun setBackupRemindedAt(millis: Long) {
        store.edit { it[BACKUP_REMINDED_AT] = millis }
    }

    private companion object {
        val BACKED_UP_AT = longPreferencesKey("backed_up_at")
        val BACKUP_REMINDED_AT = longPreferencesKey("backup_reminded_at")
        val SMS_READ_UP_TO = longPreferencesKey("sms_read_up_to")
        val LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val LOCK_DELAY = stringPreferencesKey("app_lock_delay")
        val FEATURES_OFF = stringSetPreferencesKey("features_off")
    }
}
