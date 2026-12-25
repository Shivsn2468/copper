package com.copper.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Runs on the phone, with real SQLCipher, in a test database separate from the app's. */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "encryption-test.db"
    private val passphrase = ByteArray(32) { (it * 7 + 1).toByte() }

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun dataSurvivesReopeningAndTheFileIsUnreadableWithoutTheKey() = runTest {
        context.deleteDatabase(name)
        val marker = "copper-plaintext-marker"
        CopperDatabase.openEncrypted(context, passphrase.copyOf(), name).let { db ->
            LedgerRepository(dagger.Lazy { db }, emptySet()).save(
                Transaction(
                    amount = Money(12_345_00),
                    direction = Direction.DEBIT,
                    accountId = DefaultAccount.KOTAK.id,
                    categoryId = DefaultCategory.RENT.id,
                    occurredAt = Instant.parse("2026-12-01T05:00:00Z"),
                    note = marker,
                ),
            )
            db.close()
        }

        val bytes = context.getDatabasePath(name).readBytes()
        val header = "SQLite format 3".toByteArray()
        assertFalse("File starts like plain SQLite", bytes.copyOf(header.size).contentEquals(header))
        assertFalse("Note readable on disk", String(bytes, Charsets.ISO_8859_1).contains(marker))

        CopperDatabase.openEncrypted(context, passphrase.copyOf(), name).let { db ->
            val rows = db.transactionDao().observeBetween(0, Long.MAX_VALUE).first()
            assertEquals(marker, rows.single().transaction.note)
            db.close()
        }

        val wrongKey = ByteArray(32) { 9 }
        val failed = runCatching {
            CopperDatabase.openEncrypted(context, wrongKey, name).also { it.openHelper.writableDatabase; it.close() }
        }
        assertTrue("Opened with the wrong key", failed.isFailure)
    }
}
