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

/** Runs on the phone: updates encrypted databases of earlier versions, separate from the app's own. */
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
    fun anEncryptedVersionOneDatabaseKeepsItsPayments() = update(from = 1)

    @Test
    fun anEncryptedVersionTwoDatabaseKeepsItsPaymentsAndBudgets() = update(from = 2)

    @Test
    fun anEncryptedVersionThreeDatabaseKeepsItsPaymentsAndBudgets() = update(from = 3)

    private fun update(from: Int) {
        System.loadLibrary("sqlcipher")
        context.deleteDatabase(name)
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open(OldVersion.schema(from)).bufferedReader().use { it.readText() }
        val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        val old = SQLiteDatabase.openOrCreateDatabase(file, passphrase.copyOf(), null, null, null)
        OldVersion.createSql(schema).forEach { old.execSQL(it) }
        (1..500).forEach { id ->
            old.execSQL(
                "INSERT INTO transactions VALUES ($id, ${id * 101}, 'DEBIT', 1, 1, ${1780000000000 + id}, 'Shop $id', " +
                    "NULL, 'SMS', NULL, 0, 0)",
            )
        }
        if (from >= 2) old.execSQL("INSERT INTO budgets VALUES (1, 202612, 500000, 1)")
        val before = old.rawQuery(PAYMENTS, null).use { it.rows() }
        old.version = from
        old.close()

        val database = CopperDatabase.openEncrypted(context, passphrase.copyOf(), name)
        val db = database.openHelper.writableDatabase
        assertEquals(4, db.version)
        assertEquals(500, before.size)
        assertEquals(before, db.query(PAYMENTS).use { it.rows() })
        assertEquals(if (from >= 2) 1 else 0, db.query("SELECT * FROM budgets").use { it.count })
        listOf("bills", "bill_months", "bill_rejections", "dismissed_repeats").forEach { table ->
            assertEquals(table, 0, db.query("SELECT * FROM $table").use { it.count })
        }
        database.close()
    }

    private fun Cursor.rows(): List<List<String?>> = buildList {
        while (moveToNext()) add((0 until columnCount).map { getString(it) })
    }

    private companion object {
        const val PAYMENTS = "SELECT * FROM transactions ORDER BY id"
    }
}
