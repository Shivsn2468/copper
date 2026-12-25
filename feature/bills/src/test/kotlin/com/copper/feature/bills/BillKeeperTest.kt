package com.copper.feature.bills

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.database.BillRepository
import com.copper.core.database.CopperDatabase
import com.copper.core.database.LedgerListener
import com.copper.core.database.LedgerRepository
import com.copper.core.database.LendingRepository
import com.copper.core.feature.DailyChecks
import com.copper.core.model.Bill
import com.copper.core.model.BillStatus
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.LoanPart
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.status
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** Saves real payments through the ledger, as the app does, and lets days pass. */
@RunWith(RobolectricTestRunner::class)
class BillKeeperTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private var today = LocalDate.parse("2027-01-01")
    private val landlord = "Test Landlord"

    private val sender = object : ReminderSender {
        var on = true
        val sent = mutableListOf<Pair<String, LocalDate>>()
        val cancelled = mutableListOf<Long>()
        override suspend fun isOn() = on
        override fun send(reminder: Reminder, today: LocalDate) {
            sent += reminder.bill.name to reminder.due
        }
        override fun cancel(billId: Long) {
            cancelled += billId
        }
    }
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        CopperDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val bills = BillRepository(dagger.Lazy { database })
    private var refreshed = 0
    private val daily = object : DailyChecks {
        override suspend fun refresh() {
            refreshed++
        }
    }
    private val keeper: BillKeeper = BillKeeper(bills, dagger.Lazy { ledger }, sender, daily) {
        Clock.fixed(today.atTime(9, 0).atZone(ist).toInstant(), ist)
    }
    private val ledger: LedgerRepository = LedgerRepository(dagger.Lazy { database }, setOf(LedgerListener { keeper.ledgerChanged() }))

    @After
    fun close() = database.close()

    private fun payment(rupees: Long, payee: String? = landlord, on: LocalDate = today) = Transaction(
        amount = Money(rupees * 100),
        direction = Direction.DEBIT,
        accountId = 1,
        categoryId = DefaultCategory.RENT.id,
        occurredAt = on.atTime(LocalTime.NOON).atZone(ist).toInstant(),
        merchant = payee,
    )

    private suspend fun pay(rupees: Long, payee: String? = landlord, on: LocalDate = today) = ledger.save(payment(rupees, payee, on))

    /** Adds a bill and returns its id. */
    private suspend fun bill(day: Int = 5, payee: String? = landlord, rupees: Long = 1_000, name: String = "Rent", changes: Boolean = false): Long {
        keeper.save(
            Bill(name = name, amount = Money(rupees * 100), amountChanges = changes, from = YearMonth.from(today), dueDay = day, payee = payee),
            dueMonth = 1,
        )
        return bills.records().bills.maxOf { it.id }
    }

    private suspend fun status(id: Long): BillStatus {
        val records = bills.records()
        return records.bills.single { it.id == id }.status(records.months, today)
    }

    private suspend fun questions(): List<Match> {
        val records = bills.records()
        val all = ledger.transactionsBetween(java.time.Instant.EPOCH, java.time.Instant.ofEpochMilli(Long.MAX_VALUE))
        return BillMatching(records.bills, records.months, records.rejected, all, today, ist).questions()
    }

    private fun day(text: String) = LocalDate.parse(text)

    @Test
    fun `a matching payment ticks the bill, takes the reminder away and shows the next date`() = runTest {
        val id = bill()
        pay(1_050)
        val status = status(id)
        assertTrue(status.isPaid)
        assertEquals(day("2027-02-05"), status.nextDue)
        assertEquals(Money(1_050_00), status.bill.amount)
        assertEquals(listOf(id), sender.cancelled)
    }

    @Test
    fun `another name, own transfers and money received don't tick it`() = runTest {
        val id = bill()
        pay(1_000, "Test Shop")
        ledger.save(payment(1_000).copy(isTransfer = true, categoryId = null))
        ledger.save(payment(1_000).copy(direction = Direction.CREDIT))
        assertFalse(status(id).isPaid)
    }

    @Test
    fun `a payment that is all lent doesn't tick a bill, a split one does`() = runTest {
        val lending = LendingRepository(dagger.Lazy { database }, ledger)
        val asha = lending.addPerson("Asha")
        val id = bill()
        lending.addMarked(payment(1_000), listOf(LoanPart(asha, Money(1_000_00))))
        assertFalse(status(id).isPaid)
        lending.addMarked(payment(1_000), listOf(LoanPart(asha, Money(500_00))))
        assertTrue(status(id).isPaid)
    }

    @Test
    fun `a payment counts from ten days early, and a late one for the date it was late for`() = runTest {
        val id = bill()
        pay(1_000, on = day("2026-12-25")) // eleven days before the 5th
        assertFalse(status(id).isPaid)
        pay(1_000, on = day("2026-12-26"))
        assertTrue(status(id).isPaid)

        today = day("2027-02-20")
        pay(1_000)
        assertEquals(day("2027-03-05"), status(id).nextDue)
        today = day("2027-02-24")
        assertFalse(status(id).isPaid) // the days before 5 March belong to March
    }

    @Test
    fun `a very different amount is asked about, not decided`() = runTest {
        val id = bill()
        pay(1_500)
        assertFalse(status(id).isPaid)
        val question = questions().single()
        keeper.markPaid(id, question.month, question.transaction)
        assertTrue(status(id).isPaid)
        assertEquals(Money(1_500_00), status(id).bill.amount)
        assertTrue(questions().isEmpty())
    }

    @Test
    fun `answering no is remembered, and a name paid for many things isn't asked about`() = runTest {
        val id = bill()
        pay(1_500)
        keeper.reject(id, questions().single().transaction)
        assertTrue(questions().isEmpty())
        pay(200)
        pay(300)
        assertTrue(questions().isEmpty())
    }

    @Test
    fun `a bill whose amount changes takes any amount`() = runTest {
        val id = bill(changes = true)
        pay(2_700)
        assertTrue(status(id).isPaid)
        assertEquals(Money(2_700_00), status(id).bill.amount)
    }

    @Test
    fun `not this payment opens the bill again and never matches that payment again`() = runTest {
        val id = bill()
        val wrong = ledger.get(pay(900))!!
        keeper.markUnpaid(id, status(id).month, wrong)
        assertFalse(status(id).isPaid)
        assertEquals(Money(1_000_00), status(id).bill.amount)
        pay(50, "Test Shop") // any later change to the ledger
        assertFalse(status(id).isPaid)
        pay(1_000)
        assertTrue(status(id).isPaid)
    }

    @Test
    fun `deleting or ignoring the payment opens the bill again`() = runTest {
        val id = bill()
        val payment = pay(1_000)
        ledger.delete(payment)
        assertFalse(status(id).isPaid)
        val second = pay(1_000)
        assertTrue(status(id).isPaid)
        ledger.save(ledger.get(second)!!.copy(isTransfer = true, categoryId = null))
        assertFalse(status(id).isPaid)
    }

    @Test
    fun `a typed bill learns its name from the payment you pick`() = runTest {
        val id = bill(payee = null)
        val payment = ledger.get(pay(1_000))!!
        assertFalse(status(id).isPaid)
        keeper.markPaid(id, status(id).month, payment)
        today = day("2027-02-04")
        assertFalse(status(id).isPaid)
        pay(1_000)
        assertTrue(status(id).isPaid)
    }

    @Test
    fun `paid in cash needs no payment, and can be undone`() = runTest {
        val id = bill()
        keeper.markPaid(id, status(id).month, null)
        assertEquals(today, status(id).record!!.paidOn)
        keeper.markUnpaid(id, status(id).month, null)
        assertFalse(status(id).isPaid)
    }

    @Test
    fun `one payment settles one bill, the closest in amount`() = runTest {
        val rent = bill()
        val parking = bill(rupees = 900, name = "Parking")
        pay(910)
        assertFalse(status(rent).isPaid)
        assertTrue(status(parking).isPaid)
        List(5) { async { pay(1_000) } }.awaitAll()
        val used = bills.records().months.mapNotNull { it.transactionId }
        assertEquals(2, used.size)
        assertEquals(used.distinct(), used)
    }

    @Test
    fun `older payments added later don't touch today's bill`() = runTest {
        val id = bill()
        ledger.addAll((1..11).map { payment(1_000, on = LocalDate.of(2026, it, 5)) })
        assertFalse(status(id).isPaid)
        assertTrue(bills.records().months.isEmpty())
    }

    @Test
    fun `a reminder comes three days before, once`() = runTest {
        bill()
        assertEquals(0, keeper.checkReminders())
        today = day("2027-01-02")
        assertEquals(1, keeper.checkReminders())
        today = day("2027-01-03")
        assertEquals(0, keeper.checkReminders())
        assertEquals(listOf("Rent" to day("2027-01-05")), sender.sent)
        today = day("2027-02-02")
        assertEquals(1, keeper.checkReminders())
    }

    @Test
    fun `a missed check still reminds at the next one, even after the due date`() = runTest {
        bill()
        today = day("2027-01-09")
        assertEquals(1, keeper.checkReminders())
        assertEquals("Rent" to day("2027-01-05"), sender.sent.single())
    }

    @Test
    fun `a paid bill gives no reminder, nor does anything while bills are off`() = runTest {
        bill()
        sender.on = false
        today = day("2027-01-04")
        assertNull(keeper.checkReminders())
        pay(1_000) // saved while bills are off
        sender.on = true
        assertEquals(0, keeper.checkReminders()) // the check sees the payment first
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `confirming a suggestion shows its next date and reminds before it`() = runTest {
        pay(120, "Test Music", day("2026-11-28"))
        pay(120, "Test Music", day("2026-12-28"))
        val all = ledger.transactionsBetween(java.time.Instant.EPOCH, java.time.Instant.ofEpochMilli(Long.MAX_VALUE))
        keeper.confirm(RepeatFinder.find(all, emptyList(), emptySet(), today, ist).single())
        val id = bills.records().bills.single().id
        assertTrue(status(id).isPaid)
        assertEquals(day("2027-01-28"), status(id).nextDue)
        assertTrue(RepeatFinder.find(all, bills.records().bills, emptySet(), today, ist).isEmpty())
        today = day("2027-01-25")
        assertEquals(1, keeper.checkReminders())
        assertEquals("Test Music" to day("2027-01-28"), sender.sent.single())
    }

    @Test
    fun `payments are never changed, and the daily job hears about every change to bills`() = runTest {
        val payment = pay(1_000)
        val before = ledger.get(payment)
        val id = bill()
        keeper.markUnpaid(id, status(id).month, before)
        keeper.remove(id)
        assertEquals(before, ledger.get(payment))
        assertEquals(3, refreshed)
        assertTrue(bills.records().months.isEmpty())
    }
}
