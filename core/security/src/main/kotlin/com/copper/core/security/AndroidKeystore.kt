package com.copper.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Keys held in the phone's Android Keystore, in secure hardware. They cannot be exported. */
object AndroidKeystore {
    private const val PROVIDER = "AndroidKeyStore"
    private const val DATABASE_KEY_ALIAS = "copper.database.wrap.v1"

    /**
     * The key that wraps the database passphrase, created on first use.
     *
     * It does not need the phone to be unlocked: bank SMS arrive while the phone is locked,
     * and saving them must still work. The app lock guards the screens instead.
     */
    @Synchronized
    fun databaseWrappingKey(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(DATABASE_KEY_ALIAS, null) as SecretKey?)?.let { return it }

        val spec = KeyGenParameterSpec.Builder(
            DATABASE_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
            .apply { init(spec) }
            .generateKey()
    }
}
