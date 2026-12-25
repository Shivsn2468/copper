package com.copper.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.copper.core.model.BackupException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the phone, with real SQLCipher, in test databases separate from the app's own. */
@RunWith(AndroidJUnit4::class)
class EncryptedBackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val names = listOf("backup-old-test.db", "backup-new-test.db")

    private fun open(number: Int) = CopperDatabase.openEncrypted(context, ByteArray(32) { (it * 3 + number).toByte() }, names[number])

    private fun CopperDatabase.backups() = BackupRepository(context, dagger.Lazy { this }, LedgerRepository(dagger.Lazy { this }, emptySet()))

    @After
    fun cleanUp() = names.forEach { context.deleteDatabase(it) }

    @Test
    fun aRestoreIntoAnotherEncryptedDatabaseIsIdenticalAndSurvivesReopening() = runTest {
        cleanUp()
        val old = open(0)
        val db = old.openHelper.writableDatabase
        (1..3_000).forEach { id ->
            db.execSQL("INSERT INTO transactions VALUES ($id, ${id * 101}, 'DEBIT', 1, 1, ${1780000000000 + id}, 'Shop $id ₹ 🎉', NULL, 'SMS', NULL, 0, 0)")
        }
        db.execSQL("INSERT INTO people VALUES (2, 'Asha', NULL)")
        db.execSQL("DELETE FROM transactions WHERE id = 3000")
        val backup = old.backups().read()
        old.close()

        open(1).let {
            it.backups().replaceWith(backup)
            it.close()
        }
        val new = open(1)
        assertEquals(backup, new.backups().read())
        assertEquals(2_999, backup.payments)

        // One that fails in the middle changes nothing.
        val twice = backup.tables.map { if (it.name == "transactions") it.copy(rows = it.rows + listOf(it.rows.first())) else it }
        assertTrue(runCatching { new.backups().replaceWith(backup.copy(tables = twice)) }.exceptionOrNull() is BackupException)
        assertEquals(backup, new.backups().read())
        new.close()
    }

    @Test
    fun aBackupFromVersionOneIsBroughtUpToDateOnThePhone() = runTest {
        cleanUp()
        val schema = InstrumentationRegistry.getInstrumentation().context.assets.open(OldVersion.schema(1)).bufferedReader().use { it.readText() }
        val sql = OldVersion.createSql(schema).filter { it.startsWith("CREATE") && "room_master_table" !in it }
            .map { it.replace(" IF NOT EXISTS", "") }
        fun table(name: String, columns: String, vararg rows: List<Any?>) = TableDump(name, sql.filter { "`$name`" in it }, columns.split(' '), rows.toList())
        val old = DatabaseDump(
            version = 1,
            tables = listOf(
                table("accounts", "id key name kind", listOf(1L, "kotak", "Renamed by me", "BANK")),
                table("categories", "id kind defaultKey customName archived", listOf(1L, "SPENDING", "FOOD", null, 1L)),
                table(
                    "transactions",
                    "id amountPaise direction accountId categoryId occurredAtMillis merchant note source upiReference isTransfer isIgnored",
                    listOf(7L, 12345L, "DEBIT", 1L, 1L, 1780000000000L, "Test Shop", null, "SMS", null, 0L, 0L),
                ),
                table("rules", "id type categoryId origin pattern minAmountPaise maxAmountPaise accountId enabled"),
                table("people", "id name note", listOf(2L, "Asha", null)),
            ),
            lastIds = mapOf("transactions" to 7L, "people" to 2L),
        )
        val new = open(1)
        new.backups().replaceWith(old)
        val restored = new.backups().read()
        assertEquals(15, restored.tables.size)
        old.tables.filter { it.name in setOf("transactions", "people") }.forEach { before ->
            assertEquals(before.rows, restored.tables.single { it.name == before.name }.rows)
        }
        assertEquals("Renamed by me", restored.tables.single { it.name == "accounts" }.rows.first()[2])
        new.close()
    }
}
