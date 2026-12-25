package com.copper.feature.statements

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.database.CopperDatabase
import com.copper.core.database.LedgerRepository
import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Instant

/** From the masked statement into a real (in-memory) ledger. */
@RunWith(RobolectricTestRunner::class)
class StatementKeeperTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val database =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), CopperDatabase::class.java)
            .allowMainThreadQueries().build()
    private val ledger = LedgerRepository(dagger.Lazy { database }, emptySet())
    private val sample = File(checkNotNull(System.getProperty("copper.statement"))).readBytes()

    @After
    fun close() = database.close()

    private fun keeper(scope: TestScope): StatementKeeper {
        val store = PreferenceDataStoreFactory.create(scope = scope.backgroundScope, produceFile = { File(folder.root, "s.preferences_pb") })
        return StatementKeeper(ledger, SettingsRepository(store))
    }

    private suspend fun all() = ledger.transactionsBetween(Instant.EPOCH, Instant.parse("2100-01-01T00:00:00Z"))

    @Test
    fun `adds what is missing, once`() = runTest {
        val keeper = keeper(this)
        val statement = keeper.read(sample)
        // One payment is already there from its SMS.
        val known = statement.rows[4]
        ledger.addAll(
            listOf(
                Transaction(
                    amount = known.amount,
                    direction = known.direction,
                    accountId = DefaultAccount.KOTAK.id,
                    categoryId = null,
                    occurredAt = known.paidAt.plusSeconds(40),
                    merchant = "FROM THE SMS",
                    source = TransactionSource.SMS,
                    upiReference = known.upiReference,
                ),
            ),
        )

        val first = keeper.compare(statement)
        assertEquals(listOf(known), first.saved)
        assertEquals(40, first.new.size)
        assertEquals(40, keeper.add(statement, statement.rows.toSet()))

        val change = all().sumOf { if (it.direction == Direction.CREDIT) it.amount.paise else -it.amount.paise }
        assertEquals("the ledger moved as the statement says", statement.rows.sumOf { if (it.direction == Direction.CREDIT) it.amount.paise else -it.amount.paise }, change)
        assertEquals("nothing left the second time", 41, keeper.compare(statement).saved.size)
        assertEquals("a second tap adds nothing", 0, keeper.add(statement, statement.rows.toSet()))
        assertEquals(41, all().size)
    }

    @Test
    fun `adds only what you ticked`() = runTest {
        val keeper = keeper(this)
        val statement = keeper.read(sample)
        assertEquals(1, keeper.add(statement, setOf(statement.rows[2])))
        val entry = all().single()
        assertEquals(TransactionSource.STATEMENT_IMPORT, entry.source)
        assertEquals(statement.rows[2].paidAt, entry.occurredAt)
        assertTrue(entry.amount > Money.ZERO)
    }
}
