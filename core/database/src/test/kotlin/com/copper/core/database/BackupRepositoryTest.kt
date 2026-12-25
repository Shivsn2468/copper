package com.copper.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.copper.core.model.BackupException
import com.copper.core.model.BackupProblem
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** Making a backup and restoring it must give identical data, or leave everything as it was. */
@RunWith(RobolectricTestRunner::class)
class BackupRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val opened = mutableListOf<CopperDatabase>()

    private class Copper(val database: CopperDatabase, context: Context) {
        var told = 0
        val ledger = LedgerRepository(dagger.Lazy { database }, setOf(LedgerListener { told++ }))
        val backups = BackupRepository(context, dagger.Lazy { database }, ledger)
        val db: SupportSQLiteDatabase get() = database.openHelper.writableDatabase
    }

    /** A freshly installed Copper: default accounts and categories, nothing else. */
    private fun fresh() = Copper(
        Room.inMemoryDatabaseBuilder(context, CopperDatabase::class.java).addCallback(SeedDefaults).allowMainThreadQueries().build()
            .also(opened::add),
        context,
    )

    /** Made-up rows in all 15 tables, with every column filled somewhere and awkward text. */
    private fun full() = fresh().apply { ALL_TABLES.forEach { (_, sql) -> db.execSQL(sql) } }

    @After
    fun close() = opened.forEach { it.close() }

    private fun DatabaseDump.throughAFile(): DatabaseDump {
        val bytes = ByteArrayOutputStream().also { writeTo(DataOutputStream(it)) }.toByteArray()
        return DatabaseDump.readFrom(DataInputStream(ByteArrayInputStream(bytes)))
    }

    private suspend fun problem(block: suspend () -> Unit): BackupProblem = try {
        block()
        throw AssertionError("Nothing went wrong")
    } catch (e: BackupException) {
        e.problem
    }

    @Test
    fun `the test data covers every table`() = runTest {
        val dump = full().backups.read()
        assertEquals(ALL_TABLES.keys + setOf("accounts", "categories"), dump.tables.map { it.name }.toSet())
        assertEquals(opened.first().openHelper.writableDatabase.query("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name NOT IN ('android_metadata', 'room_master_table', 'sqlite_sequence')").use { it.moveToFirst(); it.getInt(0) }, dump.tables.size)
        dump.tables.forEach { assertTrue(it.name, it.rows.isNotEmpty()) }
    }

    @Test
    fun `a restore onto a fresh app gives identical data in every table`() = runTest {
        val old = full()
        // An id that was given out and deleted must not come back for a new payment.
        old.db.execSQL("INSERT INTO transactions (id, amountPaise, direction, accountId, occurredAtMillis, source, isTransfer, isIgnored) VALUES (900, 1, 'DEBIT', 1, 1, 'MANUAL', 0, 0)")
        old.db.execSQL("DELETE FROM transactions WHERE id = 900")
        val backup = old.backups.read()

        val new = fresh()
        new.backups.replaceWith(backup.throughAFile())
        val restored = new.backups.read()
        backup.tables.zip(restored.tables).forEach { (before, after) -> assertEquals(before.name, before, after) }
        assertEquals(backup, restored)
        assertEquals(900L, restored.lastIds["transactions"])
        assertEquals(1, new.told)
    }

    @Test
    fun `a restore replaces what was there and doesn't mix the two`() = runTest {
        val backup = full().backups.read()
        val other = fresh()
        other.db.execSQL("INSERT INTO people VALUES (77, 'Someone Else', NULL)")
        other.db.execSQL("UPDATE accounts SET name = 'Changed' WHERE id = 1")
        other.backups.replaceWith(backup)
        assertEquals(backup, other.backups.read())
    }

    @Test
    fun `screens that are open show the restored payments`() = runTest {
        val backup = full().backups.read()
        val new = fresh()
        val counts = Channel<Int>(Channel.UNLIMITED)
        val screen = launch { new.ledger.observeAccountTransactions(1).collect { counts.send(it.size) } }
        assertEquals(0, counts.receive())
        new.backups.replaceWith(backup)
        // Two of the three made-up payments are on this account.
        assertEquals(2, counts.receive())
        screen.cancel()
    }

    @Test
    fun `backups from every older version are brought up to date`() = runTest {
        for (version in 1 until CopperDatabase.VERSION) {
            val dump = olderDump(version)
            assertEquals(version, dump.version)
            val new = fresh()
            new.backups.replaceWith(dump.throughAFile())
            val restored = new.backups.read()
            assertEquals(CopperDatabase.VERSION, restored.version)
            for (before in dump.tables) {
                val after = restored.tables.single { it.name == before.name }
                // Categories added to Copper since then are added too; nothing else changes.
                val kept = if (before.name in listOf("accounts", "categories")) after.rows.filter { it in before.rows } else after.rows
                assertEquals("version $version, ${before.name}", before.rows, kept)
            }
            assertEquals(15, restored.tables.size)
            // The next payment gets a new id, and Room can read everything.
            assertEquals(2, new.ledger.observeAccountTransactions(1).first().size)
        }
    }

    /** What an older Copper would have backed up: built from the schema saved when it was in use. */
    private fun olderDump(version: Int): DatabaseDump {
        val name = "older-$version.db"
        val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            OldVersion.createSql(File("schemas/${OldVersion.schema(version)}").readText()).forEach(db::execSQL)
            db.execSQL("INSERT INTO accounts VALUES (1, 'kotak', 'Renamed by me', 'BANK')")
            db.execSQL("INSERT INTO categories VALUES (1, 'SPENDING', 'FOOD', NULL, 1)")
            ALL_TABLES.forEach { (table, sql) ->
                val exists = db.rawQuery("SELECT 1 FROM sqlite_master WHERE name = ?", arrayOf(table)).use { it.count > 0 }
                if (exists) db.execSQL(sql)
            }
            db.version = version
        }
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                },
            ).build(),
        )
        return helper.use { it.writableDatabase.dump(version) }.also { context.deleteDatabase(name) }
    }

    @Test
    fun `a backup from a newer version is refused and nothing changes`() = runTest {
        val copper = full()
        val before = copper.backups.read()
        val newer = before.copy(version = CopperDatabase.VERSION + 1)
        assertEquals(BackupProblem.NEWER, problem { newer.throughAFile() })
        assertEquals(BackupProblem.NEWER, problem { copper.backups.replaceWith(newer) })
        assertEquals(before, copper.backups.read())
        assertEquals(0, copper.told)
    }

    @Test
    fun `a restore that fails halfway leaves everything as it was`() = runTest {
        val copper = full()
        val before = copper.backups.read()
        val other = fresh().backups.read()
        fun with(table: String, change: (TableDump) -> TableDump) = other.copy(tables = other.tables.map { if (it.name == table) change(it) else it })
        val broken = mapOf(
            // Fails after most tables were already emptied and filled again.
            "the same row twice" to with("transactions") { table ->
                val row = before.tables.single { it.name == "transactions" }.rows.first()
                table.copy(rows = listOf(row, row))
            },
            "a missing table" to other.copy(tables = other.tables.drop(1)),
            "an unknown column" to with("people") { it.copy(columns = listOf("id", "name", "nickname")) },
            "a value that isn't allowed" to with("people") { it.copy(rows = listOf(listOf(1L, null, null))) },
            "an old version with other SQL" to other.copy(version = 1, tables = other.tables.map { it.copy(createSql = listOf("DROP TABLE people")) }),
        )
        broken.forEach { (what, dump) ->
            assertEquals(what, BackupProblem.DAMAGED, problem { copper.backups.replaceWith(dump) })
            assertEquals(what, before, copper.backups.read())
        }
        assertEquals(0, copper.told)
    }

    @Test
    fun `data that is cut short or scrambled is never half read`() = runTest {
        val bytes = ByteArrayOutputStream().also { full().backups.read().writeTo(DataOutputStream(it)) }.toByteArray()
        for (size in 0 until bytes.size step 211) {
            try {
                DatabaseDump.readFrom(DataInputStream(ByteArrayInputStream(bytes, 0, size)))
                fail("$size bytes were accepted")
            } catch (e: IOException) {
                // As it should be.
            }
        }
    }

    @Test
    fun `any difference in the data makes two backups differ`() = runTest {
        val copper = full()
        val before = copper.backups.read()
        copper.db.execSQL("UPDATE debts SET amountPaise = amountPaise + 1 WHERE id = 1")
        assertNotEquals(before, copper.backups.read())
    }

    private companion object {
        /** Made-up rows for every table but the two that Copper fills itself. Column order as in the saved schemas. */
        val ALL_TABLES = mapOf(
            "transactions" to "INSERT INTO transactions VALUES " +
                "(7, 12345, 'DEBIT', 1, 1, 1780000000000, 'Test Shop', 'it''s \"quoted\", ₹ नमस्ते 🎉' || char(10) || 'second line', 'SMS', '412345678901', 0, 0), " +
                "(9, 9007199254740993, 'CREDIT', 1, NULL, 1780000000001, NULL, NULL, 'MANUAL', NULL, 1, 1), " +
                "(12, 5000, 'DEBIT', 3, 2, 1780000000002, '', '', 'WIDGET', NULL, 0, 0)",
            "rules" to "INSERT INTO rules VALUES (3, 'MERCHANT', 1, 'LEARNED', 'test shop', NULL, NULL, NULL, 1), (4, 'AMOUNT_RANGE', 0, 'USER', NULL, 100, 200, 2, 0)",
            "people" to "INSERT INTO people VALUES (2, 'Asha', NULL), (5, 'Ravi', 'a note')",
            "budgets" to "INSERT INTO budgets VALUES (1, 202612, 500000, 1), (0, 202611, 900000, 0)",
            "budget_alerts" to "INSERT INTO budget_alerts VALUES (1, 202612, 80)",
            "bills" to "INSERT INTO bills VALUES (4, 'Rent', 1000000, 0, 'MONTHLY', 202612, 5, 8, 'Test Landlord', 1), (6, 'Power', NULL, 1, 'YEARLY', 202701, 31, NULL, NULL, 0)",
            "bill_months" to "INSERT INTO bill_months VALUES (4, 202612, 20800, 7, 1, 990000, 'Old Name'), (4, 202701, NULL, NULL, 0, NULL, NULL)",
            "bill_rejections" to "INSERT INTO bill_rejections VALUES (4, 9)",
            "dismissed_repeats" to "INSERT INTO dismissed_repeats VALUES ('z shop', 'Z Shop'), ('a shop', 'A Shop')",
            "debts" to "INSERT INTO debts VALUES (1, 2, 'PAYMENT', 7, 6000, 'DEBIT', 1780000000000, 0, 'lunch', 1), (2, 5, 'THEY_PAID', NULL, 100, 'CREDIT', 1780000000005, 1, NULL, 0)",
            "person_settings" to "INSERT INTO person_settings VALUES (2, 1, 20900, 0), (5, 0, NULL, 1)",
            "person_payees" to "INSERT INTO person_payees VALUES ('asha test', 2)",
            "loan_rejections" to "INSERT INTO loan_rejections VALUES (9)",
        )
    }
}
