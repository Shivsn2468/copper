package com.copper.feature.budgets

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.database.BudgetRepository
import com.copper.core.database.CopperDatabase
import com.copper.core.database.LedgerListener
import com.copper.core.database.LedgerRepository
import com.copper.core.model.Budget
import com.copper.core.model.BudgetAlert
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Saves real payments through the ledger, as the app does, and looks at which alerts come out. */
@RunWith(RobolectricTestRunner::class)
class BudgetKeeperTest {
    private val food = 1L
    private val fuel = 4L
    private val ist = ZoneId.of("Asia/Kolkata")
    private var now = Instant.parse("2026-12-15T06:00:00Z")

    private val sender = object : AlertSender {
        var on = true
        val sent = mutableListOf<List<BudgetAlert>>()
        override suspend fun canSend() = on
        override suspend fun send(alerts: List<BudgetAlert>) {
            sent += alerts
        }
    }
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        CopperDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val budgets = BudgetRepository(dagger.Lazy { database })
    private val keeper: BudgetKeeper = BudgetKeeper(budgets, dagger.Lazy { ledger }, sender) { Clock.fixed(now, ist) }
    private val ledger: LedgerRepository = LedgerRepository(dagger.Lazy { database }, setOf(LedgerListener { keeper.ledgerChanged() }))

    @After
    fun close() = database.close()

    private fun payment(rupees: Long, category: Long? = food, at: Instant = now) = Transaction(
        amount = Money(rupees * 100),
        direction = Direction.DEBIT,
        accountId = 1,
        categoryId = category,
        occurredAt = at,
    )

    private suspend fun pay(rupees: Long, category: Long? = food, at: Instant = now) = ledger.save(payment(rupees, category, at))

    private suspend fun limit(rupees: Long, category: Long = food, rollover: Boolean = false) =
        keeper.setBudget(category, Money(rupees * 100), rollover)

    /** What was sent since the last look, one list per notification. */
    private fun sent(): List<List<BudgetAlert>> = sender.sent.toList().also { sender.sent.clear() }

    private fun one(percent: Int, category: Long = food) = listOf(listOf(BudgetAlert(category, percent)))

    @Test
    fun `the payment that reaches 80 percent alerts at once, and each threshold only once`() = runTest {
        limit(1_000)
        pay(799)
        assertEquals(emptyList<Any>(), sent())
        pay(1)
        assertEquals(one(80), sent())
        pay(50)
        assertEquals(emptyList<Any>(), sent())
        pay(150)
        assertEquals(one(100), sent())
        pay(500)
        assertEquals(emptyList<Any>(), sent())
    }

    @Test
    fun `one payment past both thresholds gives one alert, for the higher`() = runTest {
        limit(1_000)
        val id = pay(2_000)
        assertEquals(one(100), sent())
        // Taking it back and paying again crosses both once more, but they were already given.
        ledger.delete(id)
        pay(900)
        pay(900)
        assertEquals(emptyList<Any>(), sent())
    }

    @Test
    fun `a new month alerts again`() = runTest {
        limit(1_000)
        pay(850)
        assertEquals(one(80), sent())
        now = Instant.parse("2027-01-02T06:00:00Z")
        pay(850)
        assertEquals(one(80), sent())
    }

    @Test
    fun `older payments never alert, however many are added`() = runTest {
        limit(1_000)
        limit(1_000, Budget.OVERALL)
        ledger.addAll((1..11).flatMap { month ->
            List(20) { payment(900, at = Instant.parse("2026-%02d-05T06:00:00Z".format(month))) }
        })
        pay(5_000, at = Instant.parse("2026-11-30T18:29:59Z")) // the last second of November
        assertEquals(emptyList<Any>(), sent())
    }

    @Test
    fun `an import that passes several budgets gives one notification`() = runTest {
        limit(1_000)
        limit(1_000, fuel)
        limit(10_000, Budget.OVERALL)
        ledger.addAll(List(20) { payment(50) } + List(17) { payment(50, fuel) })
        assertEquals(listOf(setOf(BudgetAlert(food, 100), BudgetAlert(fuel, 80))), sent().map { it.toSet() })
    }

    @Test
    fun `payments saved at the same moment don't give the same alert twice`() = runTest {
        limit(1_000)
        List(10) { async { pay(200) } }.awaitAll()
        val alerts = sent().flatten()
        assertEquals(alerts.distinct(), alerts)
        assertEquals(100, alerts.last().percent)
    }

    @Test
    fun `sorting a payment into a category can alert`() = runTest {
        limit(1_000)
        val id = pay(900, category = null)
        assertEquals(emptyList<Any>(), sent())
        ledger.place(listOf(id), food)
        assertEquals(one(80), sent())
    }

    @Test
    fun `setting a limit that is already passed is quiet, and the next threshold still alerts`() = runTest {
        pay(850)
        limit(1_000)
        pay(10)
        assertEquals(emptyList<Any>(), sent())
        pay(200)
        assertEquals(one(100), sent())
    }

    @Test
    fun `a new limit can alert afresh, saving the same one can't`() = runTest {
        limit(100)
        pay(100)
        assertEquals(one(100), sent())
        limit(100, rollover = true)
        pay(1)
        assertEquals(emptyList<Any>(), sent())
        limit(1_000)
        pay(700)
        assertEquals(one(80), sent())
    }

    @Test
    fun `money carried over raises the point where it alerts`() = runTest {
        now = Instant.parse("2026-11-15T06:00:00Z")
        limit(1_000, rollover = true)
        now = Instant.parse("2026-12-15T06:00:00Z")
        pay(1_599)
        assertEquals(emptyList<Any>(), sent())
        pay(1)
        assertEquals(one(80), sent())
    }

    @Test
    fun `nothing is sent while alerts are off, and switching on is quiet about what's past`() = runTest {
        limit(1_000)
        sender.on = false
        pay(850)
        sender.on = true
        keeper.startQuietly()
        pay(10)
        assertEquals(emptyList<Any>(), sent())
        pay(200)
        assertEquals(one(100), sent())
    }

    @Test
    fun `checking budgets leaves payments exactly as they were`() = runTest {
        val id = pay(900)
        val before = ledger.get(id)
        limit(1_000, rollover = true)
        keeper.ledgerChanged()
        keeper.removeBudget(food)
        assertEquals(before, ledger.get(id))
        pay(900)
        assertEquals(emptyList<Any>(), sent())
    }
}
