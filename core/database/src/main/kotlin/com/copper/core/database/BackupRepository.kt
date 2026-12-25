package com.copper.core.database

import android.content.Context
import android.database.SQLException
import androidx.room.withTransaction
import com.copper.core.model.BackupException
import com.copper.core.model.BackupProblem
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the whole database for a backup, and replaces it from one. */
@Singleton
class BackupRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: Lazy<CopperDatabase>,
    private val ledger: LedgerRepository,
) {
    /** Everything as it is at one moment. */
    suspend fun read(): DatabaseDump = withContext(Dispatchers.IO) {
        database.get().run { withTransaction { openHelper.writableDatabase.dump(CopperDatabase.VERSION) } }
    }

    /**
     * Replaces everything with [dump], or changes nothing and throws. All of it happens in one step of the
     * database, which either finishes completely or never happened.
     */
    suspend fun replaceWith(dump: DatabaseDump) {
        withContext(Dispatchers.IO) {
            try {
                val current = dump.upgraded(context)
                database.get().run {
                    withTransaction {
                        val db = openHelper.writableDatabase
                        db.replaceWith(current)
                        // A category added to Copper since that backup.
                        seedDefaults(db)
                    }
                }
            } catch (e: SQLException) {
                throw BackupException(BackupProblem.DAMAGED, e)
            }
        }
        ledger.notifyChanged()
    }
}
