package com.copper.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.model.AccountKind
import com.copper.core.model.CategoryKind
import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.MonthRange
import com.copper.core.model.Rule
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Uses plain SQLite in memory: what is tested here is the schema, queries and mapping. */
@RunWith(RobolectricTestRunner::class)
class LedgerRepositoryTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val december = MonthRange.of(YearMonth.of(2026, 12), ist)
    private lateinit var database: CopperDatabase
    private lateinit var repository: LedgerRepository

    @Before
    fun open() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            CopperDatabase::class.java,
        ).addCallback(SeedDefaults).allowMainThreadQueries().build()
        repository = LedgerRepository(dagger.Lazy { database }, emptySet())
    }

    @After
    fun close() = database.close()

    private fun spend(paise: Long, at: String, note: String? = null) = Transaction(
        amount = Money(paise),
        direction = Direction.DEBIT,
        accountId = DefaultAccount.CASH.id,
        categoryId = DefaultCategory.FOOD.id,
        occurredAt = Instant.parse(at),
        note = note,
    )

    @Test
    fun `a new database has the three accounts and 25 categories`() = runTest {
        val accounts = repository.observeAccounts().first()
        assertEquals(listOf("Kotak", "Jupiter", "Cash"), accounts.map { it.name })
        assertEquals(AccountKind.CASH, accounts.last().kind)

        val categories = repository.observeCategories().first()
        assertEquals(DefaultCategory.entries.toSet(), categories.mapNotNull { it.default }.toSet())
        assertEquals(19, categories.count { it.kind == CategoryKind.SPENDING })
        assertEquals(6, categories.count { it.kind == CategoryKind.INCOME })
    }

    @Test
    fun `seeding again adds nothing and keeps your changes`() = runTest {
        database.openHelper.writableDatabase.execSQL("UPDATE accounts SET name = 'Kotak savings' WHERE id = 1")
        seedDefaults(database.openHelper.writableDatabase)
        val accounts = repository.observeAccounts().first()
        assertEquals(3, accounts.size)
        assertEquals("Kotak savings", accounts.first().name)
        assertEquals(25, repository.observeCategories().first().size)
    }

    @Test
    fun `categories new in this version are added to an existing database, leaving entries alone`() = runTest {
        val id = repository.save(spend(50_00, "2026-12-10T08:00:00Z"))
        val before = repository.get(id)
        val db = database.openHelper.writableDatabase
        db.execSQL("DELETE FROM categories WHERE id IN (19, 106)") // as it was before "Family and friends"
        seedDefaults(db)
        val added = repository.observeCategories().first().filter { it.id in setOf(19L, 106L) }
        assertEquals(setOf(DefaultCategory.FAMILY, DefaultCategory.FAMILY_INCOME), added.map { it.default }.toSet())
        assertEquals(before, repository.get(id))
    }

    @Test
    fun `every field survives a save and a read`() = runTest {
        val original = Transaction(
            amount = Money(1_23_456_78),
            direction = Direction.CREDIT,
            accountId = DefaultAccount.JUPITER.id,
            categoryId = null,
            occurredAt = Instant.parse("2026-12-05T10:15:30.123Z"),
            merchant = "Ramesh Kirana",
            note = "Diwali stock",
            source = TransactionSource.SMS,
            upiReference = "412345678901",
            isTransfer = true,
            isIgnored = true,
        )
        val id = repository.save(original)
        assertEquals(original.copy(id = id), repository.get(id))
    }

    @Test
    fun `a month shows only its own transactions, newest first`() = runTest {
        repository.save(spend(100_00, "2026-11-30T18:29:59Z")) // 30 Nov, 23:59:59 IST
        val first = repository.save(spend(200_00, "2026-11-30T18:30:00Z")) // 1 Dec, 00:00 IST
        val last = repository.save(spend(300_00, "2026-12-31T18:29:59Z")) // 31 Dec, 23:59:59 IST
        repository.save(spend(400_00, "2026-12-31T18:30:00Z")) // 1 Jan, 00:00 IST

        val ids = repository.observeTransactions(december).first().map { it.id }
        assertEquals(listOf(last, first), ids)
    }

    @Test
    fun `edits replace the stored transaction and deletes remove it`() = runTest {
        val id = repository.save(spend(50_00, "2026-12-10T08:00:00Z"))
        val edited = repository.get(id)!!.copy(amount = Money(75_00), note = "Tea and snacks")
        assertEquals(id, repository.save(edited))
        assertEquals(edited, repository.get(id))

        assertTrue(repository.delete(id))
        assertNull(repository.get(id))
        assertFalse(repository.delete(id))
        val saveAfterDelete = runCatching { repository.save(edited) }.exceptionOrNull()
        assertTrue(saveAfterDelete is IllegalStateException)
    }

    @Test
    fun `listeners hear about each save and real delete, and a failing one doesn't stop the save`() = runTest {
        var changes = 0
        val listening = LedgerRepository(
            database = dagger.Lazy { database },
            io = kotlinx.coroutines.Dispatchers.Unconfined,
            listeners = setOf(LedgerListener { changes++ }, LedgerListener { error("widget broke") }),
        )
        val id = listening.save(spend(10_00, "2026-12-15T12:00:00Z"))
        assertEquals(1, changes)
        listening.save(listening.get(id)!!.copy(amount = Money(20_00)))
        assertEquals(2, changes)
        assertTrue(listening.delete(id))
        assertEquals(3, changes)
        assertFalse(listening.delete(id)) // nothing was there, so nothing changed
        assertEquals(3, changes)
    }

    @Test
    fun `any range can be watched, e g one day, newest first`() = runTest {
        repository.save(spend(100_00, "2026-12-20T18:29:59Z")) // 20 Dec, 23:59:59 IST
        val morning = repository.save(spend(200_00, "2026-12-20T18:30:00Z")) // 21 Dec, 00:00 IST
        val evening = repository.save(spend(300_00, "2026-12-21T12:00:00Z"))
        repository.save(spend(400_00, "2026-12-21T18:30:00Z")) // 22 Dec, 00:00 IST

        val day = java.time.LocalDate.of(2026, 12, 21)
        val ids = repository.observeTransactionsBetween(
            day.atStartOfDay(ist).toInstant(),
            day.plusDays(1).atStartOfDay(ist).toInstant(),
        ).first().map { it.id }
        assertEquals(listOf(evening, morning), ids)
    }

    @Test
    fun `the observed list updates when a transaction is added`() = runTest {
        assertEquals(0, repository.observeTransactions(december).first().size)
        repository.save(spend(10_00, "2026-12-15T12:00:00Z"))
        assertEquals(1, repository.observeTransactions(december).first().size)
    }

    private fun fromBank(
        payee: String?,
        direction: Direction = Direction.DEBIT,
        account: DefaultAccount = DefaultAccount.KOTAK,
        upi: String? = null,
        paise: Long = 100_00,
    ) = Transaction(
        amount = Money(paise),
        direction = direction,
        accountId = account.id,
        categoryId = null,
        occurredAt = Instant.parse("2026-12-20T10:00:00Z"),
        merchant = payee,
        source = TransactionSource.SMS,
        upiReference = upi,
    )

    @Test
    fun `known shops sort themselves and the rest wait for you`() = runTest {
        val swiggy = repository.save(fromBank("SWIGGY"))
        val kirana = repository.save(fromBank("Ramesh Kirana"))
        assertEquals(1, repository.sortUnsorted())
        assertEquals(DefaultCategory.FOOD.id, repository.get(swiggy)!!.categoryId)
        assertEquals(listOf(kirana), repository.observeUnsorted().first().map { it.id })
        assertEquals(0, repository.sortUnsorted())
    }

    @Test
    fun `a remembered payee sorts waiting and later payments`() = runTest {
        val earlier = repository.save(fromBank("Ramesh Kirana"))
        repository.rememberPayee("RAMESH KIRANA", DefaultCategory.GROCERIES.id)
        assertEquals(DefaultCategory.GROCERIES.id, repository.get(earlier)!!.categoryId)

        val later = repository.save(fromBank("Ramesh  kirana"))
        repository.sortUnsorted()
        assertEquals(DefaultCategory.GROCERIES.id, repository.get(later)!!.categoryId)
    }

    @Test
    fun `putting a wrong choice right moves that payee's earlier payments and nobody else's`() = runTest {
        val asha = repository.save(fromBank("Asha"))
        repository.rememberPayee("Asha", DefaultCategory.FOOD.id)
        val ravi = repository.save(fromBank("Ravi").copy(categoryId = DefaultCategory.FOOD.id))

        repository.rememberPayee("Asha", DefaultCategory.RENT.id, movedFrom = DefaultCategory.FOOD.id)
        assertEquals(DefaultCategory.RENT.id, repository.get(asha)!!.categoryId)
        assertEquals(DefaultCategory.FOOD.id, repository.get(ravi)!!.categoryId)

        val next = repository.save(fromBank("Asha"))
        repository.sortUnsorted()
        assertEquals(DefaultCategory.RENT.id, repository.get(next)!!.categoryId)
    }

    @Test
    fun `your own account becomes a transfer, and can be turned back into spending`() = runTest {
        val id = repository.save(fromBank("My Name"))
        repository.rememberPayee("My Name", Rule.OWN_TRANSFER)
        assertTrue(repository.get(id)!!.isTransfer)

        repository.rememberPayee("My Name", DefaultCategory.GIFTS.id, movedFrom = Rule.OWN_TRANSFER)
        assertFalse(repository.get(id)!!.isTransfer)
        assertEquals(DefaultCategory.GIFTS.id, repository.get(id)!!.categoryId)
    }

    @Test
    fun `one UPI number out of one account and into another is your own money moving`() = runTest {
        val out = repository.save(fromBank("Someone", account = DefaultAccount.JUPITER, upi = "412345678901"))
        val into = repository.save(fromBank("Someone", Direction.CREDIT, DefaultAccount.KOTAK, upi = "412345678901"))
        val other = repository.save(fromBank("Someone", upi = "412345678902"))
        assertEquals(2, repository.sortUnsorted())
        assertTrue(repository.get(out)!!.isTransfer)
        assertTrue(repository.get(into)!!.isTransfer)
        assertFalse(repository.get(other)!!.isTransfer)
    }

    @Test
    fun `placing chosen entries changes only those`() = runTest {
        val one = repository.save(fromBank("Asha"))
        val two = repository.save(fromBank("Asha"))
        repository.place(listOf(one), DefaultCategory.GIFTS.id)
        assertEquals(DefaultCategory.GIFTS.id, repository.get(one)!!.categoryId)
        assertNull(repository.get(two)!!.categoryId)
    }

    private suspend fun entries() = repository.observeTransactions(december).first()

    private fun notified() =
        fromBank(null, Direction.CREDIT, DefaultAccount.JUPITER).copy(source = TransactionSource.NOTIFICATION)

    @Test
    fun `Kotak out and Jupiter in become a transfer as they are added, in either order`() = runTest {
        repository.addAll(listOf(fromBank("Someone", upi = "412345678901")))
        repository.addAll(listOf(notified()))
        assertEquals(listOf(true, true), entries().map { it.isTransfer })
        entries().forEach { repository.delete(it.id) }

        repository.addAll(listOf(notified()))
        repository.addAll(listOf(fromBank("Someone", upi = "412345678901")))
        assertEquals(listOf(true, true), entries().map { it.isTransfer })
        assertEquals(0, entries().count { it.countsInTotals })
    }

    @Test
    fun `a match you undo stays undone, and a shop payment is never matched`() = runTest {
        repository.addAll(listOf(fromBank("Someone", upi = "412345678901"), notified()))
        entries().forEach { repository.save(it.copy(isTransfer = false)) }
        repository.sortUnsorted()
        repository.addAll(listOf(fromBank("Someone else", paise = 70_00)))
        assertEquals(3, entries().count { it.countsInTotals })
        entries().forEach { repository.delete(it.id) }

        repository.addAll(listOf(fromBank("SWIGGY", upi = "412345678901"), notified()))
        assertEquals(2, entries().count { it.countsInTotals })
    }
}
