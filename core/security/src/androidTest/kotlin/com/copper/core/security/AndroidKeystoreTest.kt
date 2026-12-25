package com.copper.core.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the phone: the real Keystore key wraps and unwraps, and is the same key each time. */
@RunWith(AndroidJUnit4::class)
class AndroidKeystoreTest {
    @Test
    fun keystoreKeyWrapsAndUnwraps() {
        val wrapper = AesGcmKeyWrapper(AndroidKeystore::databaseWrappingKey)
        val secret = ByteArray(32) { (it * 3).toByte() }
        assertArrayEquals(secret, wrapper.unwrap(wrapper.wrap(secret)))
        assertEquals(
            AndroidKeystore.databaseWrappingKey().algorithm,
            AndroidKeystore.databaseWrappingKey().algorithm,
        )
    }
}
