package com.copper.feature.search

import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Loan
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.totals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** The text of a saved file. All names, amounts and numbers are made up. */
class CsvFileTest {

    private val words = CsvWords(
        header = listOf("Date", "Time", "Name", "Category", "Account", "Spent", "Received", "Not counted", "Note"),
        transfer = "Transfer",
        loan = "Lent or borrowed",
        unsorted = "Not sorted yet",
    )
    private val categories = mapOf(DefaultCategory.FOOD.id to "Food and dining", DefaultCategory.SALARY.id to "Salary")
    private val accounts = mapOf(DefaultAccount.KOTAK.id to "Kotak", DefaultAccount.CASH.id to "Cash")

    private fun entry(
        paise: Long = 250_00,
        payee: String? = "Swiggy",
        note: String? = null,
        category: DefaultCategory? = DefaultCategory.FOOD,
        at: String = "2026-12-10T06:30:00Z",
        direction: Direction = Direction.DEBIT,
        reference: String? = null,
        transfer: Boolean = false,
        ignored: Boolean = false,
    ) = Transaction(
        1, Money(paise), direction, DefaultAccount.KOTAK.id, category?.id, Instant.parse(at), payee, note,
        upiReference = reference, isTransfer = transfer, isIgnored = ignored,
    )

    private fun csv(vararg items: Transaction) = items.toList().toCsv(words, categories, accounts, ZoneId.of("Asia/Kolkata"))

    private fun lines(vararg items: Transaction) = csv(*items).removePrefix("\uFEFF").removeSuffix("\r\n").split("\r\n").drop(1)

    @Test
    fun `the file starts with a marker for Excel and the column names`() {
        assertEquals("\uFEFFDate,Time,Name,Category,Account,Spent,Received,Not counted,Note\r\n", csv())
    }

    @Test
    fun `a payment is one line, with the date and time in India and a plain amount`() {
        assertEquals(
            listOf("2026-12-11,00:05,Swiggy,Food and dining,Kotak,123456.05,,,Dinner"),
            lines(entry(1_23_456_05, note = "Dinner", at = "2026-12-10T18:35:00Z")),
        )
    }

    @Test
    fun `money received, transfers and ignored entries each have their own column`() {
        assertEquals(
            listOf(
                "2026-12-10,12:00,,Salary,Kotak,,100.00,,",
                "2026-12-10,12:00,,Transfer,Kotak,,,-100.00,",
                "2026-12-10,12:00,,Transfer,Kotak,,,100.00,",
                "2026-12-10,12:00,,Food and dining,Kotak,,,-100.00,",
                "2026-12-10,12:00,,Not sorted yet,Kotak,100.00,,,",
            ),
            lines(
                entry(100_00, null, category = DefaultCategory.SALARY, direction = Direction.CREDIT),
                entry(100_00, null, category = null, transfer = true),
                entry(100_00, null, category = null, transfer = true, direction = Direction.CREDIT),
                entry(100_00, null, ignored = true),
                entry(100_00, null, category = null),
            ),
        )
    }

    @Test
    fun `of a split bill only your share is spent, and nobody you lent to is named`() {
        assertEquals(
            listOf(
                "2026-12-10,12:00,Test Dhaba,Food and dining,Kotak,300.00,,-900.00,",
                "2026-12-10,12:00,,Lent or borrowed,Kotak,,,-500.00,",
                "2026-12-10,12:00,,Lent or borrowed,Kotak,,,500.00,",
            ),
            lines(
                entry(1_200_00, "Test Dhaba").copy(loan = Loan(Money(900_00), "Asha")),
                entry(500_00, null).copy(loan = Loan(Money(500_00), "Asha")),
                entry(500_00, null, category = null, direction = Direction.CREDIT).copy(loan = Loan(Money(500_00), "Asha")),
            ),
        )
    }

    @Test
    fun `adding up the columns gives the totals on the screen`() {
        val items = arrayOf(
            entry(250_40), entry(99_05), entry(7), entry(5_000_00, direction = Direction.CREDIT, category = DefaultCategory.SALARY),
            entry(900_00, category = null, transfer = true), entry(1_00, ignored = true),
        )
        val rows = lines(*items).map { it.split(",") }
        fun sum(column: Int) = rows.mapNotNull { it[column].toBigDecimalOrNull() }.fold(java.math.BigDecimal.ZERO) { a, b -> a + b }
        val totals = items.toList().totals()
        assertEquals(totals.spent.paise, sum(5).movePointRight(2).longValueExact())
        assertEquals(totals.received.paise, sum(6).movePointRight(2).longValueExact())
    }

    @Test
    fun `commas, quotes and line breaks stay inside their cell`() {
        val line = lines(entry(payee = "Asha, \"Tiffin\" Co", note = "two\r\nlines")).single()
        assertEquals("2026-12-10,12:00,\"Asha, \"\"Tiffin\"\" Co\",Food and dining,Kotak,250.00,,,two lines", line)
    }

    @Test
    fun `a name that looks like a formula is kept as text`() {
        for (name in listOf("=HYPERLINK(1)", "+1", "-1", "@cmd")) {
            assertEquals("'$name", lines(entry(payee = name)).single().split(",")[2])
        }
        assertTrue(lines(entry(payee = "Tea = life")).single().contains(",Tea = life,"))
        assertTrue(lines(entry(payee = "नमस्ते")).single().contains(",नमस्ते,"))
    }

    @Test
    fun `UPI reference numbers are left out`() {
        assertFalse(csv(entry(reference = "123456789012")).contains("123456789012"))
    }
}
