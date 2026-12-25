package com.copper.core.security

import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts small secrets with AES-256-GCM. On the phone the key lives in the Android
 * Keystore ([AndroidKeystore]) and never leaves it; tests pass a software key.
 *
 * Output: 1-byte IV length, the IV, then ciphertext with its 16-byte tag. GCM makes any
 * change to the stored bytes fail on [unwrap] instead of giving wrong data.
 */
class AesGcmKeyWrapper(private val key: () -> SecretKey) {

    fun wrap(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // The provider picks a fresh random IV; the Keystore refuses one chosen by the caller.
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val sealed = cipher.doFinal(plain)
        return ByteBuffer.allocate(1 + iv.size + sealed.size)
            .put(iv.size.toByte())
            .put(iv)
            .put(sealed)
            .array()
    }

    fun unwrap(wrapped: ByteArray): ByteArray {
        val buffer = ByteBuffer.wrap(wrapped)
        val ivLength = buffer.get().toInt()
        require(ivLength in 12..16 && buffer.remaining() > ivLength + TAG_BYTES) { "Not a wrapped key" }
        val iv = ByteArray(ivLength).also(buffer::get)
        val sealed = ByteArray(buffer.remaining()).also(buffer::get)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BYTES * 8, iv))
        return cipher.doFinal(sealed)
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BYTES = 16
    }
}
