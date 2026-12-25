package com.copper.feature.backup

import android.content.Context
import com.copper.core.database.BackupRepository
import com.copper.core.feature.DailyChecks
import com.copper.core.feature.FeatureCatalog
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.hasAccess
import com.copper.core.security.AesGcmKeyWrapper
import com.copper.core.security.AndroidKeystore
import com.copper.core.security.BackupCipher
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Makes backups, and replaces everything with one. Before a restore it keeps a copy of what is there, so
 * the restore can be undone. Passwords pass through here and are never kept.
 */
@Singleton
internal class BackupKeeper(
    private val context: Context,
    private val database: BackupRepository,
    private val settings: SettingsRepository,
    private val features: FeatureCatalog,
    private val daily: DailyChecks,
    private val cipher: BackupCipher,
    /** For the copy that stays on this phone: a key that never leaves it, so no password is needed. */
    private val phoneKey: AesGcmKeyWrapper,
    private val copyFile: File,
    private val clock: () -> Clock,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        database: BackupRepository,
        settings: SettingsRepository,
        features: FeatureCatalog,
        daily: DailyChecks,
    ) : this(
        context, database, settings, features, daily, BackupCipher(), AesGcmKeyWrapper(AndroidKeystore::databaseWrappingKey),
        // Never copied by Android's own backup or a move to another phone.
        File(context.noBackupFilesDir, "before_restore.bin"), Clock::systemDefaultZone,
    )

    /** Outlives the screen, so leaving it doesn't stop a restore halfway. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val restoring = Mutex()

    suspend fun current(): BackupContents = BackupContents(
        madeAt = Instant.ofEpochMilli(clock().millis()),
        featuresOff = settings.switchedOffFeatures.first(),
        smsReadUpTo = settings.smsReadUpTo.first(),
        database = database.read(),
    )

    /** The bytes of a new backup file, already opened once to be sure that they and the password work. */
    suspend fun make(password: String): ByteArray = withContext(Dispatchers.Default) {
        val contents = current()
        val file = cipher.lock(contents.toBytes(), password)
        check(BackupContents.of(cipher.unlock(file, password)) == contents) { "The new backup doesn't open" }
        file
    }

    suspend fun saved() = settings.setBackedUpAt(clock().millis())

    /** What can be said without the password; throws BackupException for a file that is no use. */
    suspend fun check(file: ByteArray) = withContext(Dispatchers.Default) { cipher.check(file) }

    suspend fun open(file: ByteArray, password: String): BackupContents =
        withContext(Dispatchers.Default) { BackupContents.of(cipher.unlock(file, password)) }

    /** Replaces everything, or changes nothing and throws. */
    suspend fun restore(backup: BackupContents) = scope.async {
        restoring.withLock {
            // Without a copy to go back to, there is no restore. An earlier copy goes only if this one works.
            val newCopy = File(copyFile.path + ".new")
            write(newCopy, phoneKey.wrap(current().toBytes()))
            try {
                database.replaceWith(backup.database)
            } catch (e: Throwable) {
                newCopy.delete()
                throw e
            }
            if (!newCopy.renameTo(copyFile)) throw IOException("Could not keep the copy")
            settings.setBackedUpAt(backup.madeAt.toEpochMilli())
            finish(backup)
        }
    }.await()

    /** When the copy from before the last restore was made, or null when there is nothing to undo. */
    suspend fun undoFrom(): Instant? = withContext(Dispatchers.IO) {
        if (copyFile.exists()) Instant.ofEpochMilli(copyFile.lastModified()) else null
    }

    suspend fun undo() = scope.async {
        restoring.withLock {
            val before = BackupContents.of(phoneKey.unwrap(copyFile.readBytes()))
            database.replaceWith(before.database)
            finish(before)
            copyFile.delete()
            Unit
        }
    }.await()

    /** The settings, and what features show outside the app: the widget, reminders, reading SMS. */
    private suspend fun finish(contents: BackupContents) {
        val offBefore = settings.switchedOffFeatures.first()
        // You are using this feature right now, so it can't come back switched off.
        val off = contents.featuresOff - FeatureIds.BACKUP
        settings.restore(off, contents.smsReadUpTo)
        for (feature in features.features) {
            try {
                if (feature.canSwitchOff && (feature.id in offBefore) != (feature.id in off)) feature.onSwitched(context, feature.id !in off)
                if (feature.id !in off && feature.hasAccess(context)) feature.onAppOpened(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The data is in place; this feature catches up the next time Copper opens.
            }
        }
        daily.refresh()
    }

    private fun write(file: File, bytes: ByteArray) {
        FileOutputStream(file).use {
            it.write(bytes)
            it.fd.sync()
        }
    }
}
