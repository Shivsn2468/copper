package com.copper.core.database

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.model.Budget
import com.copper.core.model.Money
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.YearMonth

/** Updating from version 1 (before budgets) must keep every row exactly as it was. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"
    private val oldTables = listOf("accounts", "categories", "transactions", "rules", "people")
    private lateinit var before: Map<String, List<List<String?>>>

    @Before
    fun createVersionOne() {
        val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            VersionOne.createSql(File("schemas/${VersionOne.SCHEMA}").readText()).forEach(db::execSQL)
            db.execSQL("INSERT INTO accounts VALUES (1, 'kotak', 'Renamed by me', 'BANK')")
            db.execSQL("INSERT INTO categories VALUES (1, 'SPENDING', 'FOOD', NULL, 1)")
            db.execSQL(
                "INSERT INTO transactions VALUES (7, 12345, 'DEBIT', 1, 1, 1780000000000, 'Test Shop', 'note', 'SMS', " +
                    "'412345678901', 0, 0), (9, 500, 'CREDIT', 1, NULL, 1780000000001, NULL, NULL, 'MANUAL', NULL, 1, 1)",
            )
            db.execSQL("INSERT INTO rules VALUES (3, 'MERCHANT', 1, 'LEARNED', 'test shop', NULL, NULL, NULL, 1)")
            db.execSQL("INSERT INTO people VALUES (2, 'Asha', NULL)")
            before = oldTables.associateWith { table -> db.rawQuery(everything(table), null).use { it.rows() } }
            db.version = 1
        }
    }

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun `updating from version 1 keeps every row and adds empty budget tables`() = runTest {
        // Without a migration Room refuses to open, and with a wrong one it reports the difference.
        val database = Room.databaseBuilder(context, CopperDatabase::class.java, name)
            .addMigrations(*MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val db = database.openHelper.writableDatabase
        assertEquals(2, db.version)
        oldTables.forEach { table -> assertEquals(table, before[table], db.query(everything(table)).use { it.rows() }) }

        val budgets = BudgetRepository(dagger.Lazy { database })
        assertTrue(budgets.all().isEmpty())
        val budget = Budget(categoryId = 1, from = YearMonth.of(2026, 12), limit = Money(5_000_00), rollover = true)
        budgets.put(budget)
        assertEquals(listOf(budget), budgets.all())
        database.close()
    }

    private fun everything(table: String) = "SELECT * FROM $table ORDER BY id"

    private fun Cursor.rows(): List<List<String?>> = buildList {
        while (moveToNext()) add((0 until columnCount).map { getString(it) })
    }
}
