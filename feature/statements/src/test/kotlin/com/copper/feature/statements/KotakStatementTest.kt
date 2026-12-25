package com.copper.feature.statements

import com.copper.core.model.Direction.CREDIT
import com.copper.core.model.Direction.DEBIT
import com.copper.core.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** Reads the masked statement in `samples/kotak-statement.csv`. */
class KotakStatementTest {
    private val sample = File(checkNotNull(System.getProperty("copper.statement"))).readText()
    private val lines = sample.lines()

    private fun read(text: String) = KotakStatement.read(text.toByteArray())

    private fun problemWith(text: String): StatementProblem? =
        try {
            read(text)
            null
        } catch (e: StatementException) {
            e.problem
        }

    @Test
    fun `reads every row of the sample`() {
        val statement = read(sample)
        assertEquals(41, statement.rows.size)
        assertEquals(LocalDate.of(2026, 8, 15), statement.first)
        assertEquals(LocalDate.of(2026, 9, 21), statement.last)
        assertTrue("every wording is known", statement.rows.all { it.understood })
    }

    @Test
    fun `reads the time, direction, amount, payee and UPI number`() {
        val row = read(sample).rows.first()
        assertEquals(LocalDateTime.of(2026, 8, 15, 5, 30, 57).atZone(INDIA).toInstant(), row.paidAt)
        assertEquals(DEBIT, row.direction)
        assertEquals(Money(9_690_50), row.amount)
        assertEquals("wordaa48-4@", row.payee)
        // The number in the description is the one in the bank's SMS; the last column holds another.
        assertEquals("159722193816", row.upiReference)
        assertEquals("spaces are tidied", "WORDAC WORDAD", read(sample).rows[1].payee)
        assertEquals("the last payment came in", CREDIT, read(sample).rows.last().direction)
    }

    @Test
    fun `reads transfers, card payments, interest and charges`() {
        fun only(text: String, side: String) = read(statement(Line(text, 100_00, side))).rows.single()

        val neft = only("NEFT ABCD123EFG4567890 MADE UP COMPANY", "CR")
        assertEquals("MADE UP COMPANY", neft.payee)
        assertNull(neft.upiReference)
        assertEquals("TEST SHOP", only("PCD/1234/TEST SHOP/CITY150826/10:15", "DR").payee)
        assertEquals(KotakStatement.INTEREST, only("Int.Pd:1234567890:01-07-2026 to 30-09-2026", "CR").payee)
        assertEquals(KotakStatement.CHARGE, only("CHARGE FOR 1 MADE UP CHARGES", "DR").payee)
    }

    @Test
    fun `an unknown wording is kept but not understood`() {
        val row = read(statement(Line("SOMETHING NEW 123", 100_00, "DR"))).rows.single()
        assertFalse(row.understood)
        assertEquals("SOMETHING NEW 123", row.payee)
    }

    @Test
    fun `long numbers never leave the reader`() {
        val rows = read(statement(Line("SOMETHING TO 12345678901234", 100_00, "DR"), Line("UPI/9876543210abc/BANK/123456789012/UPI", 50_00, "DR"))).rows
        assertEquals("SOMETHING TO …1234", rows[0].payee)
        assertEquals("…3210abc", rows[1].payee)
        assertTrue(read(sample).rows.none { Regex("""\d{9,}""").containsMatchIn(it.payee) })
    }

    @Test
    fun `refuses a file with a row missing, changed or cut off`() {
        val row = lines.indexOfFirst { it.startsWith("\"20\",") }
        assertEquals(StatementProblem.INCOMPLETE, problemWith((lines - lines[row]).joinToString("\n")))
        assertEquals(StatementProblem.INCOMPLETE, problemWith(lines.take(row).joinToString("\n")))
        assertEquals(StatementProblem.INCOMPLETE, problemWith(sample.replace("\"9,690.50\"", "\"9,690.51\"").replace("\"3,490.00\"", "\"3,491.00\"")))
        assertEquals(StatementProblem.INCOMPLETE, problemWith(sample.replace("16-08-2026 18:22:44", "16/08/26 18:22")))
    }

    @Test
    fun `refuses other files`() {
        assertEquals(StatementProblem.NOT_CSV, problemWith("%PDF-1.7 made up"))
        assertEquals(StatementProblem.NOT_CSV, problemWith("PK\u0003\u0004 made up"))
        assertEquals(StatementProblem.NOT_KOTAK, problemWith("Date,Amount\n1,2\n"))
        assertEquals(StatementProblem.NOT_KOTAK, problemWith(""))
        assertEquals(StatementProblem.NOT_KOTAK, problemWith(sample.replace("\"INR\"", "\"USD\"")))
        assertEquals(StatementProblem.EMPTY, problemWith(statement()))
    }

    @Test
    fun `reads other line endings and quotes`() {
        assertEquals(41, read("\uFEFF" + lines.joinToString("\r\n")).rows.size)
        assertEquals("A \"B\", C", read(statement(Line("UPI/A \"\"B\"\", C/BANK/123456789012/UPI", 1_00, "DR"))).rows.single().payee)
    }
}
