package com.copper.feature.statements

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** One made-up row; [text] is written between quotes as it is. */
internal data class Line(
    val text: String,
    val paise: Long,
    val side: String,
    val at: LocalDateTime = LocalDateTime.of(2026, 8, 15, 10, 0),
)

/** A made-up statement laid out like `samples/kotak-statement.csv`, with balances that add up. */
internal fun statement(vararg lines: Line): String {
    val time = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")
    val day = DateTimeFormatter.ofPattern("dd-MM-yyyy")
    fun rupees(paise: Long) = "%,d.%02d".format(java.util.Locale.ENGLISH, paise / 100, paise % 100)
    var balance = 50_000_00L
    return buildString {
        appendLine("\"\",\"\",\"Account Statement\"")
        appendLine("\"MADE UP\",\"\",\"\",\"\",\"Currency\",\"INR\"")
        appendLine()
        appendLine("\"Sl. No.\",\"Transaction Date\",\"Value Date\",\"Description\",\"Chq /Ref No.\",\"Amount\",\"Dr / Cr\",\"Balance\",\"Dr / Cr\"")
        lines.forEachIndexed { index, line ->
            balance += if (line.side == "CR") line.paise else -line.paise
            appendLine(
                listOf("${index + 1}", time.format(line.at), day.format(line.at), line.text, "UPI-999999999999", rupees(line.paise), line.side, rupees(balance), "CR")
                    .joinToString(",") { "\"$it\"" },
            )
        }
        appendLine("\"Closing Balance as on 21/09/2026 INR ${rupees(balance)}\"")
    }
}
