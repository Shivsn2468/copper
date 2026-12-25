package com.copper.core.security

import com.copper.core.model.BackupException
import com.copper.core.model.BackupProblem
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** How much work one password guess costs. Written in each file, so a later change keeps old files readable. */
data class Argon2Cost(val memoryKib: Int, val passes: Int, val lanes: Int) {
    companion object {
        /** The option RFC 9106 recommends where memory is limited, as on a phone: 64 MiB, 3 passes, 4 lanes. */
        val DEFAULT = Argon2Cost(memoryKib = 64 * 1024, passes = 3, lanes = 4)
    }
}

/**
 * Locks a backup with a password: Argon2id turns the password into a key, AES-256-GCM encrypts with it.
 *
 * The file is: a readable start (mark, format, Argon2 cost, salt, nonce), the encrypted data, and a
 * SHA-256 checksum of everything before it. The checksum needs no password. It only tells a damaged
 * file from a wrong password; what protects against tampering is GCM, which covers the start as well.
 */
class BackupCipher(
    private val cost: Argon2Cost = Argon2Cost.DEFAULT,
    private val random: SecureRandom = SecureRandom(),
) {
    /** Slow on purpose, and needs [Argon2Cost.memoryKib] of memory. Call it from a background thread. */
    fun lock(plain: ByteArray, password: String): ByteArray {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val start = ByteBuffer.allocate(START_BYTES)
            .put(MARK).put(FORMAT)
            .putInt(cost.memoryKib).putInt(cost.passes).putInt(cost.lanes)
            .put(salt).put(nonce)
            .array()
        val locked = start + cipher(Cipher.ENCRYPT_MODE, password, salt, cost, nonce, start).doFinal(plain)
        return locked + sha256(locked)
    }

    /** Looks at what can be seen without the password. Throws [BackupException] if this can't be restored. */
    fun check(file: ByteArray) {
        if (file.size < MARK.size || !file.copyOf(MARK.size).contentEquals(MARK)) throw BackupException(BackupProblem.NOT_A_BACKUP)
        if (file.size < START_BYTES + TAG_BYTES + CHECKSUM_BYTES) throw BackupException(BackupProblem.DAMAGED)
        val end = file.size - CHECKSUM_BYTES
        if (!MessageDigest.isEqual(sha256(file.copyOf(end)), file.copyOfRange(end, file.size))) {
            throw BackupException(BackupProblem.DAMAGED)
        }
        if (file[MARK.size] > FORMAT) throw BackupException(BackupProblem.NEWER)
        if (file[MARK.size] < FORMAT || !costOf(file).isSensible()) throw BackupException(BackupProblem.DAMAGED)
    }

    /** Slow, like [lock]. Returns the data only if every byte is as it was written. */
    fun unlock(file: ByteArray, password: String): ByteArray {
        check(file)
        val start = file.copyOf(START_BYTES)
        val nonceAt = START_BYTES - NONCE_BYTES
        val salt = file.copyOfRange(nonceAt - SALT_BYTES, nonceAt)
        val nonce = file.copyOfRange(nonceAt, START_BYTES)
        try {
            return cipher(Cipher.DECRYPT_MODE, password, salt, costOf(file), nonce, start)
                .doFinal(file, START_BYTES, file.size - START_BYTES - CHECKSUM_BYTES)
        } catch (e: AEADBadTagException) {
            throw BackupException(BackupProblem.WRONG_PASSWORD, e)
        }
    }

    private fun costOf(file: ByteArray): Argon2Cost =
        ByteBuffer.wrap(file, MARK.size + 1, 12).let { Argon2Cost(it.getInt(), it.getInt(), it.getInt()) }

    /** A file must not be able to ask for more memory or time than a phone has. */
    private fun Argon2Cost.isSensible() = memoryKib in 8..256 * 1024 && passes in 1..10 && lanes in 1..8

    private fun cipher(mode: Int, password: String, salt: ByteArray, cost: Argon2Cost, nonce: ByteArray, start: ByteArray): Cipher {
        val key = key(password, salt, cost)
        try {
            return Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, nonce))
                updateAAD(start)
            }
        } finally {
            key.fill(0)
        }
    }

    private fun key(password: String, salt: ByteArray, cost: Argon2Cost): ByteArray {
        // The same letters can be stored in two ways ("é"); this makes them one, whatever the keyboard.
        val bytes = Normalizer.normalize(password, Normalizer.Form.NFC).toByteArray()
        val generator = Argon2BytesGenerator()
        generator.init(
            Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(cost.memoryKib)
                .withIterations(cost.passes)
                .withParallelism(cost.lanes)
                .withSalt(salt)
                .build(),
        )
        return ByteArray(KEY_BYTES).also {
            generator.generateBytes(bytes, it)
            bytes.fill(0)
        }
    }

    private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private companion object {
        val MARK = "COPPERBK".toByteArray(Charsets.US_ASCII)
        const val FORMAT: Byte = 1
        const val SALT_BYTES = 16
        const val NONCE_BYTES = 12
        const val TAG_BYTES = 16
        const val KEY_BYTES = 32
        const val CHECKSUM_BYTES = 32
        const val START_BYTES = 8 + 1 + 12 + SALT_BYTES + NONCE_BYTES
    }
}
