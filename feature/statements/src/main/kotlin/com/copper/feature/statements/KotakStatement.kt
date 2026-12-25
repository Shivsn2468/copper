package com.copper.feature.statements

import com.copper.core.model.Direction
import com.copper.core.model.Money
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.math.abs

/** Statements print Indian time, wherever the phone is. */
internal val INDIA: ZoneId = ZoneId.of("Asia/Kolkata")

internal enum class StatementProblem {
    /** A PDF or an Excel file. */
    NOT_CSV,

    /** Some other file, or a layout Copper doesn't know. */
    NOT_KOTAK,

    /** The balances don't follow from the payments, or the end is missing. */
    INCOMPLETE,

    /** A statement without payments. */
    EMPTY,
}

internal class StatementException(val problem: StatementProblem) : Exception(problem.name)

/** One payment on a statement. */
internal data class StatementRow(
    /** Its number on the statement, which tells two otherwise equal rows apart. */
    val number: Int,
    val paidAt: Instant,
    val direction: Direction,
    val amount: Money,
    /** Who it was, as the bank prints it: UPI names are cut off after 14 letters. The bank's own text if not [understood]. */
    val payee: String,
    /** Whether the wording is one Copper knows. */
    val understood: Boolean,
    val upiReference: String?,
)

internal class Statement(val rows: List<StatementRow>) {
    val first: LocalDate = rows.minOf { it.paidAt }.atZone(INDIA).toLocalDate()
    val last: LocalDate = rows.maxOf { it.paidAt }.atZone(INDIA).toLocalDate()
}

/**
 * Reads the CSV statement you download from Kotak (`samples/kotak-statement.csv` shows the layout).
 * Your name, address and account number at its top are skipped, never kept. Every balance must follow
 * from the one before, so a payment that is missing or misread can't go unnoticed. Plain logic, tested.
 */
internal object KotakStatement {
    const val INTEREST = "Bank interest"
    const val CHARGE = "Bank charge"

    private val COLUMNS =
        listOf("Sl. No.", "Transaction Date", "Value Date", "Description", "Chq /Ref No.", "Amount", "Dr / Cr", "Balance", "Dr / Cr")
    private val TIME = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")
    private val AMOUNT = Regex("""[\d,]{1,20}\.\d{2}""")
    private val CLOSING = Regex("""Closing Balance .*INR (-?[\d,]+\.\d{2}).*""")

    private val UPI = Regex("""UPI/(.*)/[^/]*/(\d{12})/.*""")
    private val NEFT = Regex("""NEFT \S+ (.+)""")
    private val CARD = Regex("""PCD/\d+/([^/]+)/.*""")
    private val INTEREST_PAID = Regex("""Int\.Pd:.*""")
    private val CHARGED = Regex("""CHARGE FOR .*""")
    private val LONG_NUMBER = Regex("""\d{9,}""")
    private val SPACES = Regex("""\s+""")

    /** @throws StatementException if this isn't a complete Kotak statement. */
    fun read(file: ByteArray): Statement {
        val text = file.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        if (text.startsWith("%PDF") || text.startsWith("PK\u0003\u0004") || file.startsWith(OLD_EXCEL)) fail(StatementProblem.NOT_CSV)
        val lines = csv(text)
        val top = lines.indexOf(COLUMNS)
        val currency = lines.take(top.coerceAtLeast(0)).firstOrNull { "Currency" in it }
        if (top < 0 || currency == null || "INR" !in currency) fail(StatementProblem.NOT_KOTAK)

        val body = lines.drop(top + 1).takeWhile { it.size == COLUMNS.size }
        val closing = lines.drop(top + 1 + body.size).flatten().firstNotNullOfOrNull { CLOSING.matchEntire(it) }
            ?: fail(StatementProblem.INCOMPLETE)
        if (body.isEmpty()) fail(StatementProblem.EMPTY)

        var balance: Long? = null
        val rows = body.mapIndexed { index, cells ->
            if (cells[0] != "${index + 1}") fail(StatementProblem.INCOMPLETE)
            val direction = when (cells[6]) {
                "DR" -> Direction.DEBIT
                "CR" -> Direction.CREDIT
                else -> fail(StatementProblem.INCOMPLETE)
            }
            val amount = paise(cells[5])
            val after = if (cells[8] == "DR") -paise(cells[7]) else paise(cells[7])
            val change = if (direction == Direction.DEBIT) -amount else amount
            if (amount == 0L || balance?.let { it + change != after } == true) fail(StatementProblem.INCOMPLETE)
            balance = after
            row(index + 1, time(cells[1]), direction, Money(amount), cells[3])
        }
        // The closing line is printed without a side, so only its size can be compared.
        if (paise(closing.groupValues[1].removePrefix("-")) != abs(checkNotNull(balance))) fail(StatementProblem.INCOMPLETE)
        return Statement(rows)
    }

    private fun row(number: Int, paidAt: Instant, direction: Direction, amount: Money, description: String): StatementRow {
        val upi = UPI.matchEntire(description)
        val payee = when {
            upi != null -> upi.groupValues[1]
            INTEREST_PAID.matches(description) -> INTEREST
            CHARGED.matches(description) -> CHARGE
            else -> (NEFT.matchEntire(description) ?: CARD.matchEntire(description))?.groupValues?.get(1)
        }?.let(::tidy)?.ifEmpty { null }
        return StatementRow(
            number = number,
            paidAt = paidAt,
            direction = direction,
            amount = amount,
            payee = payee ?: tidy(description),
            understood = payee != null,
            upiReference = upi?.groupValues?.get(2),
        )
    }

    /** One space between words, and only the last four digits of anything as long as a phone or account number. */
    private fun tidy(text: String): String =
        LONG_NUMBER.replace(text) { "…" + it.value.takeLast(4) }.replace(SPACES, " ").trim()

    private fun time(text: String): Instant =
        try {
            LocalDateTime.parse(text, TIME).atZone(INDIA).toInstant()
        } catch (e: DateTimeParseException) {
            fail(StatementProblem.INCOMPLETE)
        }

    private fun paise(text: String): Long {
        if (!AMOUNT.matches(text)) fail(StatementProblem.INCOMPLETE)
        return text.filter(Char::isDigit).toLongOrNull() ?: fail(StatementProblem.INCOMPLETE)
    }

    private fun fail(problem: StatementProblem): Nothing = throw StatementException(problem)

    private fun ByteArray.startsWith(start: ByteArray) = size >= start.size && start.indices.all { this[it] == start[it] }

    /** How `.xls` files begin. */
    private val OLD_EXCEL = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())
}

/** The cells of a CSV text, line by line. A quoted cell may hold commas, line breaks and doubled quotes. */
internal fun csv(text: String): List<List<String>> {
    val lines = mutableListOf<List<String>>()
    var cells = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var at = 0
    fun endCell() {
        cells += cell.toString()
        cell.clear()
    }
    fun endLine() {
        endCell()
        lines += cells
        cells = mutableListOf()
    }
    while (at < text.length) {
        val letter = text[at]
        when {
            quoted && letter == '"' && text.getOrNull(at + 1) == '"' -> {
                cell.append('"')
                at++
            }
            letter == '"' -> quoted = !quoted
            quoted -> cell.append(letter)
            letter == ',' -> endCell()
            letter == '\n' -> endLine()
            letter != '\r' -> cell.append(letter)
        }
        at++
    }
    if (cell.isNotEmpty() || cells.isNotEmpty()) endLine()
    return lines
}
