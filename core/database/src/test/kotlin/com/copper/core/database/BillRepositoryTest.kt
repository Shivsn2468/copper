package com.copper.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.model.Bill
import com.copper.core.model.BillMonth
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class BillRepositoryTest {
    private val january = YearMonth.of(2027, 1)
    private val paidOn = LocalDate.of(2027, 1, 5)
    private val rent = Bill(name = "Rent", amount = Money(1_000_00), from = january, dueDay = 5)
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        CopperDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val repository = BillRepository(dagger.Lazy { database })

    @After
    fun close() = database.close()

    private fun payment(id: Long, rupees: Long, payee: String? = "Test Landlord") = Transaction(
        id = id,
        amount = Money(rupees * 100),
        direction = Direction.DEBIT,
        accountId = 1,
        categoryId = null,
        occurredAt = Instant.parse("2027-01-05T06:00:00Z"),
        merchant = payee,
    )

    private suspend fun bill(id: Long) = repository.records().bills.single { it.id == id }

    @Test
    fun `a payment teaches the bill its name and new amount, and undoing it puts both back`() = runTest {
        val id = repository.save(rent)
        val payment = payment(7, 1_050)
        repository.markPaid(id, january, paidOn, payment)
        assertEquals(rent.copy(id = id, amount = Money(1_050_00), payee = "Test Landlord"), bill(id))
        assertEquals(BillMonth(id, january, paidOn, 7), repository.records().months.single())

        repository.markUnpaid(id, january, payment, never = true)
        assertEquals(rent.copy(id = id), bill(id))
        assertEquals(BillMonth(id, january), repository.records().months.single())
        assertEquals(setOf(id to 7L), repository.records().rejected)
    }

    @Test
    fun `undoing keeps an amount you typed since`() = runTest {
        val id = repository.save(rent)
        val payment = payment(7, 1_050)
        repository.markPaid(id, january, paidOn, payment)
        repository.save(bill(id).copy(amount = Money(1_200_00)))
        repository.markUnpaid(id, january, payment)
        assertEquals(Money(1_200_00), bill(id).amount)
        assertTrue(repository.records().rejected.isEmpty())
    }

    @Test
    fun `a payment for an earlier month doesn't bring back its old price`() = runTest {
        val id = repository.save(rent)
        repository.markPaid(id, january.plusMonths(1), paidOn.plusMonths(1), payment(8, 1_100))
        repository.markPaid(id, january, paidOn, payment(7, 1_000))
        assertEquals(Money(1_100_00), bill(id).amount)
    }

    @Test
    fun `paid by hand changes nothing about the bill, and reminders are remembered`() = runTest {
        val id = repository.save(rent)
        repository.markReminded(id, january)
        repository.markPaid(id, january, paidOn)
        assertEquals(rent.copy(id = id), bill(id))
        assertEquals(BillMonth(id, january, paidOn, null, reminded = true), repository.records().months.single())
    }

    @Test
    fun `removing a bill removes its history and no other's`() = runTest {
        val one = repository.save(rent)
        val two = repository.save(rent.copy(name = "Gym"))
        for (id in listOf(one, two)) {
            repository.markPaid(id, january, paidOn)
            repository.reject(id, 9)
        }
        repository.remove(one)
        val left = repository.records()
        assertEquals(listOf(two), left.bills.map { it.id })
        assertEquals(listOf(two), left.months.map { it.billId })
        assertEquals(setOf(two to 9L), left.rejected)
    }

    @Test
    fun `a dismissed name stays until you bring it back`() = runTest {
        repository.dismiss("test shop", "Test Shop")
        repository.dismiss("test shop", "TEST SHOP")
        assertEquals(mapOf("test shop" to "TEST SHOP"), repository.records().dismissed)
        repository.bringBack("test shop")
        assertTrue(repository.records().dismissed.isEmpty())
    }
}
