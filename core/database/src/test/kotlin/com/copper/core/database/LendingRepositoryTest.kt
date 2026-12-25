package com.copper.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.model.DebtKind
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Loan
import com.copper.core.model.LoanPart
import com.copper.core.model.Money
import com.copper.core.model.Rule
import com.copper.core.model.Transaction
import com.copper.core.model.totals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class LendingRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        CopperDatabase::class.java,
    ).addCallback(SeedDefaults).allowMainThreadQueries().build()
    private var told = 0
    private val ledger = LedgerRepository(dagger.Lazy { database }, setOf(LedgerListener { told++ }))
    private val lending = LendingRepository(dagger.Lazy { database }, ledger)
    private val noon = Instant.parse("2027-01-05T06:30:00Z")

    @After
    fun close() = database.close()

    private fun payment(
        rupees: Long,
        direction: Direction = Direction.DEBIT,
        payee: String? = "ASHA TEST",
        category: DefaultCategory? = null,
        at: Instant = noon,
    ) = Transaction(
        amount = Money(rupees * 100), direction = direction, accountId = 1, categoryId = category?.id, occurredAt = at, merchant = payee,
    )

    private fun part(person: Long, rupees: Long, spending: Boolean = false) = LoanPart(person, Money(rupees * 100), spending)

    private suspend fun balance(person: Long) = lending.records().balanceOf(person)

    @Test
    fun `a payment marked as a loan leaves the totals, and the repayment clears the balance`() = runTest {
        val asha = lending.addPerson(" Asha ")
        val lent = ledger.save(payment(500))
        lending.mark(lent, listOf(part(asha, 500)))
        assertEquals(Money(500_00), balance(asha))
        assertEquals(Loan(Money(500_00), "Asha"), ledger.get(lent)?.loan)

        val back = ledger.save(payment(500, Direction.CREDIT, at = noon.plusSeconds(60)))
        assertEquals(listOf(back), lending.observeQuestions().first().map { it.transaction.id })
        lending.mark(back, listOf(part(asha, 500)))
        assertEquals(Money.ZERO, balance(asha))
        assertTrue(lending.observeQuestions().first().isEmpty())

        val totals = ledger.transactionsBetween(noon, noon.plusSeconds(3600)).totals()
        assertEquals(Money.ZERO, totals.spent)
        assertEquals(Money.ZERO, totals.received)
    }

    @Test
    fun `everything that follows the ledger is told about a mark`() = runTest {
        val asha = lending.addPerson("Asha")
        val id = ledger.save(payment(500))
        told = 0
        lending.mark(id, listOf(part(asha, 500)))
        lending.mark(id, emptyList())
        assertEquals(2, told)
    }

    @Test
    fun `taking the mark off puts the payment back exactly as it was`() = runTest {
        val asha = lending.addPerson("Asha")
        val sorted = ledger.save(payment(500, category = DefaultCategory.FAMILY))
        val transfer = ledger.save(payment(700).copy(isTransfer = true))
        val before = listOf(sorted, transfer).map { ledger.get(it) }
        for (id in listOf(sorted, transfer)) {
            lending.mark(id, listOf(part(asha, 100)))
            assertFalse(ledger.get(id)!!.isTransfer)
            // Changing the mark must not forget how the payment started.
            lending.mark(id, listOf(part(asha, 200)))
            lending.mark(id, emptyList())
        }
        assertEquals(before, listOf(sorted, transfer).map { ledger.get(it) })
        assertEquals(Money.ZERO, balance(asha))
        assertTrue("the name is forgotten too", lending.records().links.isEmpty())
    }

    @Test
    fun `money lent needs no sorting and is never sorted as your own transfer`() = runTest {
        val asha = lending.addPerson("Asha")
        val lent = ledger.save(payment(500))
        val split = ledger.save(payment(1_200, payee = "Test Dhaba"))
        assertEquals(2, ledger.observeUnsorted().first().size)
        lending.mark(lent, listOf(part(asha, 500)))
        lending.mark(split, listOf(part(asha, 600)))
        assertEquals(listOf(split), ledger.observeUnsorted().first().map { it.id })

        ledger.place(listOf(lent), Rule.OWN_TRANSFER)
        ledger.save(ledger.get(lent)!!.copy(isTransfer = true))
        assertFalse(ledger.get(lent)!!.isTransfer)
    }

    @Test
    fun `paying for your share still needs a category, because it is spending`() = runTest {
        val asha = lending.addPerson("Asha")
        lending.addShare(asha, Money(300_00), "Dinner", noon)
        assertEquals(Money(-300_00), balance(asha))
        val paid = ledger.save(payment(300))
        lending.mark(paid, listOf(part(asha, 300, spending = true)))
        assertEquals(Money.ZERO, balance(asha))
        assertEquals(Loan(Money.ZERO, "Asha"), ledger.get(paid)?.loan)
        assertEquals(listOf(paid), ledger.observeUnsorted().first().map { it.id })
    }

    @Test
    fun `several people can share one bill, but never more than all of it`() = runTest {
        val asha = lending.addPerson("Asha")
        val ravi = lending.addPerson("Ravi")
        val id = ledger.save(payment(1_200, payee = "Test Dhaba", category = DefaultCategory.FOOD))
        lending.mark(id, listOf(part(asha, 400), part(ravi, 400)))
        assertEquals(Money(400_00), ledger.get(id)!!.counted)
        assertEquals(setOf("Asha", "Ravi"), ledger.get(id)!!.loan!!.people.split(", ").toSet())
        assertEquals(Money(800_00) to Money.ZERO, lending.records().totals())
        assertTrue("a restaurant isn't a person", lending.records().links.isEmpty())

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { lending.mark(id, listOf(part(asha, 800), part(ravi, 401))) }
        }
        assertEquals("a refused mark changes nothing", Money(400_00), balance(ravi))
    }

    @Test
    fun `editing the payment keeps the mark in step`() = runTest {
        val asha = lending.addPerson("Asha")
        val ravi = lending.addPerson("Ravi")
        val lent = ledger.save(payment(500))
        lending.mark(lent, listOf(part(asha, 500)))
        ledger.save(ledger.get(lent)!!.copy(note = "Books"))
        assertEquals(Money(500_00), balance(asha))
        ledger.save(ledger.get(lent)!!.copy(amount = Money(333_33)))
        assertEquals(Money(333_33), balance(asha))
        assertFalse(ledger.get(lent)!!.countsInTotals)

        ledger.save(ledger.get(lent)!!.copy(direction = Direction.CREDIT))
        assertEquals(Money(-333_33), balance(asha))

        val dinner = ledger.save(payment(1_200, payee = "Test Dhaba"))
        lending.mark(dinner, listOf(part(ravi, 600)))
        ledger.save(ledger.get(dinner)!!.copy(amount = Money(1_000_00)))
        assertEquals(Money(500_00), balance(ravi))
    }

    @Test
    fun `deleting a payment takes its part of the balance with it`() = runTest {
        val asha = lending.addPerson("Asha")
        val lent = ledger.save(payment(500))
        lending.mark(lent, listOf(part(asha, 500)))
        ledger.delete(lent)
        assertEquals(Money.ZERO, balance(asha))
        assertTrue(lending.records().entries.isEmpty())
    }

    @Test
    fun `an ignored payment changes no balance`() = runTest {
        val asha = lending.addPerson("Asha")
        val lent = ledger.save(payment(500))
        lending.mark(lent, listOf(part(asha, 500)))
        ledger.save(ledger.get(lent)!!.copy(isIgnored = true))
        assertEquals(Money.ZERO, balance(asha))
    }

    @Test
    fun `cash is added with its mark in one step`() = runTest {
        val asha = lending.addPerson("Asha")
        lending.addMarked(payment(250, Direction.CREDIT, payee = null), listOf(part(asha, 250)))
        assertEquals(Money(-250_00), balance(asha))
        val saved = ledger.transactionsBetween(noon, noon.plusSeconds(1)).single()
        assertEquals(Loan(Money(250_00), "Asha"), saved.loan)
    }

    @Test
    fun `clearing settles either way without a payment and can be taken back`() = runTest {
        val asha = lending.addPerson("Asha")
        val lent = ledger.save(payment(500))
        lending.mark(lent, listOf(part(asha, 500)))
        lending.clear(asha, noon.plusSeconds(60))
        lending.clear(asha, noon.plusSeconds(61))
        assertEquals(Money.ZERO, balance(asha))
        val cleared = lending.records().entries.single { it.kind == DebtKind.CLEARED }
        lending.remove(cleared)
        assertEquals(Money(500_00), balance(asha))

        val ravi = lending.addPerson("Ravi")
        lending.addShare(ravi, Money(80_00), null, noon)
        lending.clear(ravi, noon.plusSeconds(60))
        assertEquals(Money.ZERO, balance(ravi))
    }

    @Test
    fun `a rejected payment isn't asked about again until you mark it yourself`() = runTest {
        val asha = lending.addPerson("Asha")
        lending.mark(ledger.save(payment(500)), listOf(part(asha, 500)))
        val gift = ledger.save(payment(200, Direction.CREDIT, at = noon.plusSeconds(60)))
        assertEquals(1, lending.observeQuestions().first().size)
        lending.reject(gift)
        assertTrue(lending.observeQuestions().first().isEmpty())
        lending.mark(gift, listOf(part(asha, 200)))
        lending.mark(gift, emptyList())
        assertEquals(1, lending.observeQuestions().first().size)
    }

    @Test
    fun `someone with history is hidden, someone without is removed`() = runTest {
        val asha = lending.addPerson("Asha")
        val ravi = lending.addPerson("Ravi")
        lending.addShare(asha, Money(80_00), null, noon)
        lending.removePerson(asha)
        lending.removePerson(ravi)
        assertTrue(lending.records().people.single().hidden)
        lending.bringBack(asha)
        assertFalse(lending.records().people.single().hidden)
    }

    @Test
    fun `a reminder is kept with the person and starts afresh when the day changes`() = runTest {
        val asha = lending.addPerson("Asha")
        val day = LocalDate.of(2027, 1, 20)
        lending.setReminder(asha, day)
        lending.markReminded(asha)
        assertTrue(lending.records().people.single().reminded)
        lending.setReminder(asha, day.plusDays(7))
        assertEquals(day.plusDays(7), lending.records().people.single().remindOn)
        assertFalse(lending.records().people.single().reminded)
        lending.setReminder(asha, null)
        assertNull(lending.records().people.single().remindOn)
    }

    @Test
    fun `a name you called your own account can be given back`() = runTest {
        ledger.rememberPayee("Asha Test", Rule.OWN_TRANSFER)
        assertTrue(lending.isOwnAccount("ASHA  TEST"))
        lending.forgetOwnAccount("asha test")
        assertFalse(lending.isOwnAccount("Asha Test"))
        assertFalse(lending.isOwnAccount(null))
    }
}
