package com.copper.feature.search

import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The words the file needs, from strings.xml. */
internal data class CsvWords(
    /** Date, time, name, category, account, spent, received, not counted, note: in that order. */
    val header: List<String>,
    /** Stands in for the category of a move between your own accounts. */
    val transfer: String,
    /** Stands in for the category of money lent, borrowed or paid back. The person isn't named: the file is readable by anyone. */
    val loan: String,
    /** Stands in for a missing category. */
    val unsorted: String,
)

private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/**
 * These entries as the text of a CSV file, one line each, in the order given.
 *
 * Adding up the "spent" and "received" columns gives the totals Copper shows. Own transfers and
 * ignored entries are in "not counted" instead, with a minus for money going out, and so is the part of a
 * payment that was lent, borrowed or shared by others. UPI reference
 * numbers are left out. The file is not encrypted, so you are warned before it is saved.
 */
internal fun List<Transaction>.toCsv(
    words: CsvWords,
    categoryNames: Map<Long, String>,
    accountNames: Map<Long, String>,
    zone: ZoneId,
): String = buildString {
    append(BYTE_ORDER_MARK)
    line(words.header)
    for (t in this@toCsv) {
        val at = t.occurredAt.atZone(zone)
        val out = t.direction == Direction.DEBIT
        line(
            listOf(
                DATE.format(at),
                TIME.format(at),
                text(t.merchant),
                text(
                    when {
                        t.loan != null && !t.countsInTotals -> words.loan
                        else -> categoryNames[t.categoryId] ?: if (t.isTransfer) words.transfer else words.unsorted
                    },
                ),
                text(accountNames[t.accountId]),
                if (t.countsInTotals && out) t.counted.plain() else "",
                if (t.countsInTotals && !out) t.counted.plain() else "",
                if (t.counted == t.amount) "" else (if (out) "-" else "") + (t.amount - t.counted).plain(),
                text(t.note),
            ),
        )
    }
}

/** Tells Excel the file is UTF-8, so names in any script show properly. */
private const val BYTE_ORDER_MARK = '\uFEFF'

private val LINE_BREAKS = Regex("""[\r\n]+""")

private fun StringBuilder.line(cells: List<String>) {
    cells.joinTo(this, ",") { if (it.any { c -> c == ',' || c == '"' }) "\"" + it.replace("\"", "\"\"") + "\"" else it }
    append("\r\n")
}

/**
 * A name or note as it is safe to open in a spreadsheet: on one line, and with an apostrophe in front
 * if it starts like a formula, because a payee's name comes from outside and must never run as one.
 */
private fun text(value: String?): String {
    val line = value.orEmpty().replace(LINE_BREAKS, " ").trim()
    return if (line.isNotEmpty() && line.first() in "=+-@\t") "'$line" else line
}

/** "1234.50": no commas or rupee sign, so a spreadsheet can add it up. */
private fun Money.plain(): String = "${paise / 100}.${(paise % 100).toString().padStart(2, '0')}"
