package com.copper.feature.statements

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Direction.CREDIT
import com.copper.core.model.Direction.DEBIT
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class StatementMatchTest {
    private val noon = Instant.parse("2026-08-15T06:30:00Z")
    private var nextId = 1L
    private var nextRow = 1

    private fun row(
        reference: String? = null,
        rupees: Long = 100,
        after: Duration = Duration.ZERO,
        payee: String = "TEST SHOP",
        direction: Direction = DEBIT,
        understood: Boolean = true,
    ) = StatementRow(nextRow++, noon + after, direction, Money(rupees * 100), payee, understood, reference)

    private fun entry(
        reference: String? = null,
        rupees: Long = 100,
        after: Duration = Duration.ZERO,
        payee: String? = null,
        direction: Direction = DEBIT,
        account: DefaultAccount = DefaultAccount.KOTAK,
        source: TransactionSource = TransactionSource.SMS,
    ) = Transaction(nextId++, Money(rupees * 100), direction, account.id, null, noon + after, payee, null, source, reference)

    private fun compare(vararg rows: StatementRow, with: List<Transaction>) = StatementMatch.compare(rows.toList(), with)

    private val one = "100000000001"
    private val two = "100000000002"

    @Test
    fun `the same UPI number is the same payment, whatever you changed`() {
        val row = row(one)
        val changed = entry(one, rupees = 80, after = Duration.ofHours(9), account = DefaultAccount.JUPITER)
        assertEquals(listOf(row), compare(row, with = listOf(changed)).saved)
        assertEquals("money back has its own row", listOf(row), compare(row, with = listOf(entry(one, direction = CREDIT))).new)
    }

    @Test
    fun `different UPI numbers are different payments`() {
        val row = row(one)
        assertEquals(listOf(row), compare(row, with = listOf(entry(two, payee = "TEST SHOP"))).new)
    }

    @Test
    fun `without a number, minutes apart is the same payment`() {
        assertEquals(1, compare(row(), with = listOf(entry(after = Duration.ofMinutes(9)))).saved.size)
        assertEquals(1, compare(row(one), with = listOf(entry(after = Duration.ofMinutes(1), source = TransactionSource.MANUAL))).saved.size)
    }

    @Test
    fun `the same day and name is the same payment, also when the name is cut off`() {
        val result = compare(row(payee = "MADE UP COMPAN"), with = listOf(entry(after = Duration.ofHours(5), payee = "Made Up  Company Ltd")))
        assertEquals(1, result.saved.size)
    }

    @Test
    fun `the same amount around that day is only a maybe`() {
        val typed = entry(after = Duration.ofHours(20), payee = "Lunch", source = TransactionSource.MANUAL)
        val result = compare(row(one), with = listOf(typed))
        assertEquals(typed, result.doubtful.single().maybe)
        assertEquals(1, compare(row(one), with = listOf(typed.copy(occurredAt = noon + Duration.ofDays(2)))).new.size)
    }

    @Test
    fun `another account, amount or direction is another payment`() {
        val others = listOf(entry(account = DefaultAccount.CASH), entry(rupees = 101), entry(direction = CREDIT))
        assertEquals(1, compare(row(), with = others).new.size)
    }

    @Test
    fun `one entry stands for one payment`() {
        val near = row(after = Duration.ofMinutes(1))
        val far = row(after = Duration.ofMinutes(8))
        val result = compare(far, near, with = listOf(entry()))
        assertEquals("the nearest one", listOf(near), result.saved)
        assertEquals(listOf(far), result.new)
    }

    @Test
    fun `a wording Copper doesn't know waits for you, unless it is already there`() {
        val row = row(payee = "SOMETHING NEW", understood = false)
        assertEquals(null, compare(row, with = emptyList()).doubtful.single().maybe)
        assertTrue(compare(row, with = listOf(entry())).doubtful.isEmpty())
    }

    @Test
    fun `every row lands in exactly one group`() {
        val rows = List(40) { row(if (it % 3 == 0) null else "%012d".format(it), rupees = 100L + it % 4, after = Duration.ofHours(it * 7L), understood = it % 5 != 0) }
        val entries = List(25) { entry(if (it % 2 == 0) null else "%012d".format(it), rupees = 100L + it % 4, after = Duration.ofHours(it * 9L)) }
        val result = StatementMatch.compare(rows, entries)
        assertEquals(rows.toSet(), (result.saved + result.new + result.doubtful.map { it.row }).toSet())
        assertEquals(40, result.saved.size + result.new.size + result.doubtful.size)
    }
}
