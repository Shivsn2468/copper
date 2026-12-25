package com.copper.core.database

import android.content.Context
import android.database.Cursor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the phone: updates an encrypted version 1 database, separate from the app's own. */
@RunWith(AndroidJUnit4::class)
class EncryptedMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "encrypted-migration-test.db"
    private val passphrase = ByteArray(32) { (it * 5 + 3).toByte() }

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun anEncryptedVersionOneDatabaseKeepsItsPaymentsAndGainsBudgets() {
        System.loadLibrary("sqlcipher")
        context.deleteDatabase(name)
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open(VersionOne.SCHEMA).bufferedReader().use { it.readText() }
        val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        val old = SQLiteDatabase.openOrCreateDatabase(file, passphrase.copyOf(), null, null, null)
        VersionOne.createSql(schema).forEach { old.execSQL(it) }
        (1..500).forEach { id ->
            old.execSQL(
                "INSERT INTO transactions VALUES ($id, ${id * 101}, 'DEBIT', 1, 1, ${1780000000000 + id}, 'Shop $id', " +
                    "NULL, 'SMS', NULL, 0, 0)",
            )
        }
        val before = old.rawQuery(PAYMENTS, null).use { it.rows() }
        old.version = 1
        old.close()

        val database = CopperDatabase.openEncrypted(context, passphrase.copyOf(), name)
        val db = database.openHelper.writableDatabase
        assertEquals(2, db.version)
        assertEquals(500, before.size)
        assertEquals(before, db.query(PAYMENTS).use { it.rows() })
        assertEquals(0, db.query("SELECT * FROM budgets").use { it.count })
        assertEquals(0, db.query("SELECT * FROM budget_alerts").use { it.count })
        database.close()
    }

    private fun Cursor.rows(): List<List<String?>> = buildList {
        while (moveToNext()) add((0 until columnCount).map { getString(it) })
    }

    private companion object {
        const val PAYMENTS = "SELECT * FROM transactions ORDER BY id"
    }
}
