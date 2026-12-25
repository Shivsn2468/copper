package com.copper.core.security

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.SecureRandom

/**
 * The random passphrase that SQLCipher encrypts the database with. It is stored only in
 * wrapped (encrypted) form in [file], which should sit in `noBackupFilesDir`.
 *
 * If the database exists but its key file does not, this refuses to make a new key: that
 * would leave the existing data unreadable while looking like a fresh, empty app.
 */
class DatabasePassphrase(
    private val file: File,
    private val wrapper: AesGcmKeyWrapper,
    private val databaseExists: () -> Boolean,
    private val random: SecureRandom = SecureRandom(),
) {

    /** Returns a new copy each time; the caller may wipe it after use. */
    @Synchronized
    fun get(): ByteArray {
        if (file.exists()) return wrapper.unwrap(file.readBytes())
        if (databaseExists()) throw DatabaseKeyLostException(file)

        val passphrase = ByteArray(PASSPHRASE_BYTES).also(random::nextBytes)
        writeAtomically(wrapper.wrap(passphrase))
        return passphrase
    }

    private fun writeAtomically(bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        FileOutputStream(temp).use {
            it.write(bytes)
            it.fd.sync()
        }
        if (!temp.renameTo(file)) {
            temp.delete()
            throw IOException("Could not save the database key")
        }
    }

    private companion object {
        const val PASSPHRASE_BYTES = 32
    }
}

/** The database exists but the key that opens it is gone. Nothing is deleted. */
class DatabaseKeyLostException(keyFile: File) :
    IllegalStateException("The database exists but its key file ${keyFile.name} is missing")
