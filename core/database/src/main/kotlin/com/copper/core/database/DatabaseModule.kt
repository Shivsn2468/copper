package com.copper.core.database

import android.content.Context
import com.copper.core.security.AesGcmKeyWrapper
import com.copper.core.security.AndroidKeystore
import com.copper.core.security.DatabasePassphrase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    private const val KEY_FILE = "copper_db_key.bin"

    /** Opened on first use. Call from a background thread: it reads the Keystore and disk. */
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): CopperDatabase {
        val passphrase = DatabasePassphrase(
            // noBackupFilesDir is never copied by Android backup or device transfer.
            file = File(context.noBackupFilesDir, KEY_FILE),
            wrapper = AesGcmKeyWrapper(AndroidKeystore::databaseWrappingKey),
            databaseExists = { context.getDatabasePath(CopperDatabase.FILE_NAME).exists() },
        )
        return CopperDatabase.openEncrypted(context, passphrase.get())
    }
}
