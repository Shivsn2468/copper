package com.copper.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class DatabasePassphraseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val wrapper = AesGcmKeyWrapper { key }

    private fun passphrase(file: File, databaseExists: Boolean = false) =
        DatabasePassphrase(file, wrapper, databaseExists = { databaseExists })

    @Test
    fun `wrapping round-trips and uses a fresh IV each time`() {
        val secret = ByteArray(32) { it.toByte() }
        val a = wrapper.wrap(secret)
        val b = wrapper.wrap(secret)
        assertFalse(a.contentEquals(b))
        assertArrayEquals(secret, wrapper.unwrap(a))
        assertArrayEquals(secret, wrapper.unwrap(b))
    }

    @Test
    fun `a changed byte or a different key is refused`() {
        val wrapped = wrapper.wrap(ByteArray(32) { 7 })
        val tampered = wrapped.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertThrows(AEADBadTagException::class.java) { wrapper.unwrap(tampered) }

        val otherKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        assertThrows(AEADBadTagException::class.java) { AesGcmKeyWrapper { otherKey }.unwrap(wrapped) }
    }

    @Test
    fun `the first call creates a 32-byte passphrase and later calls return the same one`() {
        val file = File(folder.root, "keys/db_key.bin")
        val first = passphrase(file).get()
        assertEquals(32, first.size)
        assertArrayEquals(first, passphrase(file, databaseExists = true).get())
        assertFalse(File(file.path + ".tmp").exists())
    }

    @Test
    fun `the stored file never holds the passphrase in plain form`() {
        val file = File(folder.root, "db_key.bin")
        val plain = passphrase(file).get()
        val stored = file.readBytes()
        assertFalse(stored.toList().windowed(plain.size).any { it == plain.toList() })
    }

    @Test
    fun `a missing key for an existing database is an error, not a new key`() {
        val file = File(folder.root, "db_key.bin")
        assertThrows(DatabaseKeyLostException::class.java) { passphrase(file, databaseExists = true).get() }
        assertFalse(file.exists())
    }
}
