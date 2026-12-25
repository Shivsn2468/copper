package com.copper.core.database

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.model.Bill
import com.copper.core.model.Budget
import com.copper.core.model.Loan
import com.copper.core.model.LoanPart
import com.copper.core.model.Money
import com.copper.core.model.Person
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.YearMonth

/** Updating from any earlier version must keep every row exactly as it was. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"
    private val firstTables = listOf("accounts", "categories", "transactions", "rules", "people")
    private val budgetTables = listOf("budgets", "budget_alerts")
    private val billTables = listOf("bills", "bill_months", "bill_rejections", "dismissed_repeats")

    /** Builds a database of [version] with rows in all its [tables], and returns those rows. */
    private fun create(version: Int, tables: List<String>): Map<String, List<List<String?>>> {
        val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        return SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            OldVersion.createSql(File("schemas/${OldVersion.schema(version)}").readText()).forEach(db::execSQL)
            db.execSQL("INSERT INTO accounts VALUES (1, 'kotak', 'Renamed by me', 'BANK')")
            db.execSQL("INSERT INTO categories VALUES (1, 'SPENDING', 'FOOD', NULL, 1)")
            db.execSQL(
                "INSERT INTO transactions VALUES (7, 12345, 'DEBIT', 1, 1, 1780000000000, 'Test Shop', 'note', 'SMS', " +
                    "'412345678901', 0, 0), (9, 500, 'CREDIT', 1, NULL, 1780000000001, NULL, NULL, 'MANUAL', NULL, 1, 1)",
            )
            db.execSQL("INSERT INTO rules VALUES (3, 'MERCHANT', 1, 'LEARNED', 'test shop', NULL, NULL, NULL, 1)")
            db.execSQL("INSERT INTO people VALUES (2, 'Asha', NULL)")
            if ("budgets" in tables) {
                db.execSQL("INSERT INTO budgets VALUES (1, 202612, 500000, 1), (0, 202611, 900000, 0)")
                db.execSQL("INSERT INTO budget_alerts VALUES (1, 202612, 80)")
            }
            if ("bills" in tables) {
                db.execSQL("INSERT INTO bills VALUES (4, 'Rent', 1000000, 0, 'MONTHLY', 202612, 5, 8, 'Test Landlord', 1)")
                db.execSQL("INSERT INTO bill_months VALUES (4, 202612, 20800, 7, 1, NULL, NULL)")
                db.execSQL("INSERT INTO bill_rejections VALUES (4, 9)")
                db.execSQL("INSERT INTO dismissed_repeats VALUES ('test shop', 'Test Shop')")
            }
            db.version = version
            tables.associateWith { table -> db.rawQuery(everything(table), null).use { it.rows() } }
        }
    }

    // Without a migration Room refuses to open, and with a wrong one it reports the difference.
    private fun open() = Room.databaseBuilder(context, CopperDatabase::class.java, name)
        .addMigrations(*MIGRATIONS)
        .allowMainThreadQueries()
        .build()

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun `updating from version 1 keeps every row and adds empty budget and bill tables`() = runTest {
        val before = create(1, firstTables)
        val database = open()
        assertUpdated(database, before)
        assertTrue(BudgetRepository(dagger.Lazy { database }).all().isEmpty())
        database.close()
    }

    @Test
    fun `updating from version 2 keeps every row, budgets too, and adds empty bill tables`() = runTest {
        val before = create(2, firstTables + budgetTables)
        val database = open()
        assertUpdated(database, before)
        val budgets = BudgetRepository(dagger.Lazy { database }).all()
        assertTrue(Budget(1, YearMonth.of(2026, 12), Money(5_000_00), rollover = true) in budgets)
        database.close()
    }

    @Test
    fun `updating from version 3 keeps every row, bills too, and adds empty lending tables`() = runTest {
        val before = create(3, firstTables + budgetTables + billTables)
        val database = open()
        assertUpdated(database, before)
        val rent = BillRepository(dagger.Lazy { database }).records().bills.first { it.id == 4L }
        assertEquals("Test Landlord", rent.payee)
        database.close()
    }

    private suspend fun assertUpdated(database: CopperDatabase, before: Map<String, List<List<String?>>>) {
        val db = database.openHelper.writableDatabase
        assertEquals(4, db.version)
        before.forEach { (table, rows) ->
            assertTrue(table, rows.isNotEmpty())
            assertEquals(table, rows, db.query(everything(table)).use { it.rows() })
        }
        val bills = BillRepository(dagger.Lazy { database })
        if ("bills" !in before) assertEquals(BillRecords(emptyList(), emptyList(), emptySet(), emptyMap()), bills.records())
        val bill = Bill(name = "Rent", amount = Money(100_00), from = YearMonth.of(2027, 1), dueDay = 31)
        val id = bills.save(bill)
        assertEquals(bill.copy(id = id), bills.records().bills.single { it.id == id })

        // A person from an older version is still there, and a payment can be marked with them.
        val ledger = LedgerRepository(dagger.Lazy { database }, emptySet())
        val lending = LendingRepository(dagger.Lazy { database }, ledger)
        assertEquals(LendingRecords(listOf(Person(2, "Asha")), emptyList(), emptyMap(), emptySet()), lending.records())
        lending.mark(7, listOf(LoanPart(2, Money(123_45))))
        assertEquals(Money(123_45), lending.records().balanceOf(2))
        assertEquals(Loan(Money(123_45), "Asha"), ledger.get(7)?.loan)
    }

    private fun everything(table: String) = "SELECT * FROM $table ORDER BY 1, 2"

    private fun Cursor.rows(): List<List<String?>> = buildList {
        while (moveToNext()) add((0 until columnCount).map { getString(it) })
    }
}
