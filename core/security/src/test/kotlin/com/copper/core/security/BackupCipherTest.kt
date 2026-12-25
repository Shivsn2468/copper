package com.copper.core.security

import com.copper.core.model.BackupException
import com.copper.core.model.BackupProblem
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.ByteBuffer
import java.security.MessageDigest

class BackupCipherTest {
    // Little work per guess keeps the tests quick; one test uses the real cost.
    private val cipher = BackupCipher(Argon2Cost(memoryKib = 64, passes = 1, lanes = 1))
    private val plain = ByteArray(5_000) { (it % 251).toByte() }
    private val file = cipher.lock(plain, "made-up password")

    private fun problem(block: () -> Unit) = assertThrows(BackupException::class.java, block).problem

    /** Changes the file and makes its checksum right again, as someone tampering would. */
    private fun tampered(change: (ByteArray) -> Unit): ByteArray {
        val body = file.copyOf(file.size - 32).also(change)
        return body + MessageDigest.getInstance("SHA-256").digest(body)
    }

    /** The Argon2id test vector printed in RFC 9106, section 5.3. */
    @Test
    fun `Argon2id gives the result the standard prints`() {
        val generator = Argon2BytesGenerator()
        generator.init(
            Argon2Parameters.Builder(Argon2Parameters.ARGON2_id).withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(32).withIterations(3).withParallelism(4)
                .withSalt(ByteArray(16) { 2 }).withSecret(ByteArray(8) { 3 }).withAdditional(ByteArray(12) { 4 }).build(),
        )
        val tag = ByteArray(32).also { generator.generateBytes(ByteArray(32) { 1 }, it) }
        assertEquals("0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659", tag.joinToString("") { "%02x".format(it) })
    }

    @Test
    fun `the right password gives back exactly what went in, at the real cost too`() {
        assertArrayEquals(plain, cipher.unlock(file, "made-up password"))
        val real = BackupCipher()
        assertArrayEquals(plain, real.unlock(real.lock(plain, "made-up password"), "made-up password"))
    }

    @Test
    fun `a file made with another cost still opens`() {
        assertArrayEquals(plain, BackupCipher(Argon2Cost(128, 2, 2)).unlock(file, "made-up password"))
    }

    @Test
    fun `a wrong password is called that`() {
        listOf("Made-up password", "made-up password ", "").forEach { wrong ->
            assertEquals(BackupProblem.WRONG_PASSWORD, problem { cipher.unlock(file, wrong) })
        }
    }

    @Test
    fun `the same letters typed on another keyboard are the same password`() {
        val locked = cipher.lock(plain, "caf\u00e9 test")
        assertArrayEquals(plain, cipher.unlock(locked, "cafe\u0301 test"))
    }

    @Test
    fun `two backups of the same data look nothing alike`() {
        val other = cipher.lock(plain, "made-up password")
        assertFalse(file.copyOfRange(21, file.size).contentEquals(other.copyOfRange(21, other.size)))
    }

    @Test
    fun `a file cut short anywhere is damaged, not a wrong password`() {
        listOf(8, 30, 60, file.size / 2, file.size - 1).forEach { size ->
            assertEquals("$size bytes", BackupProblem.DAMAGED, problem { cipher.check(file.copyOf(size)) })
        }
        assertEquals(BackupProblem.DAMAGED, problem { cipher.check(file + 0) })
    }

    @Test
    fun `one changed byte anywhere is noticed`() {
        for (at in 8 until file.size step 97) {
            val changed = file.copyOf().also { it[at] = (it[at] + 1).toByte() }
            assertEquals("byte $at", BackupProblem.DAMAGED, problem { cipher.check(changed) })
        }
    }

    @Test
    fun `tampering is noticed even with the checksum put right`() {
        // Inside the salt, the nonce and the encrypted data.
        listOf(22, 40, 100, file.size - 33).forEach { at ->
            val changed = tampered { it[at] = (it[at] + 1).toByte() }
            assertEquals("byte $at", BackupProblem.WRONG_PASSWORD, problem { cipher.unlock(changed, "made-up password") })
        }
    }

    @Test
    fun `other files and newer formats are told apart`() {
        assertEquals(BackupProblem.NOT_A_BACKUP, problem { cipher.check(ByteArray(0)) })
        assertEquals(BackupProblem.NOT_A_BACKUP, problem { cipher.check("Date,Name,Spent".toByteArray()) })
        assertEquals(BackupProblem.NEWER, problem { cipher.check(tampered { it[8] = 2 }) })
    }

    @Test
    fun `a file can't ask for more memory than a phone has`() {
        val greedy = tampered { ByteBuffer.wrap(it, 9, 4).putInt(Int.MAX_VALUE) }
        assertEquals(BackupProblem.DAMAGED, problem { cipher.unlock(greedy, "made-up password") })
    }
}
