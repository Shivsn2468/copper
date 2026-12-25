package com.copper.capture.sms

/**
 * Knows a bank by the middle of the sender name (D-059): the two letters before it are a telecom
 * code that changes, and the `-S`/`-T` after it only says what kind of message it is.
 * `FEDOTP` (Federal Bank's OTPs) and `KOTAKD` (Kotak app alerts) are deliberately not here.
 */
object BankSenders {
    private val SENDER = Regex("""^[A-Z]{2}-([A-Z0-9]{6})(?:-[A-Z])?$""")

    private val banks = mapOf(
        "KOTAKB" to Bank.KOTAK,
        "FEDBNK" to Bank.JUPITER,
    )

    fun bankOf(sender: String): Bank? =
        SENDER.matchEntire(sender.trim().uppercase())?.let { banks[it.groupValues[1]] }
}

/** The one way in: which bank sent this SMS, and what it says. Null when it isn't from a bank Copper reads. */
object SmsReader {
    private val parsers: Map<Bank, BankSmsParser> =
        listOf(KotakParser, JupiterParser).associateBy { it.bank }

    fun read(sender: String, body: String): BankSms? {
        val bank = BankSenders.bankOf(sender) ?: return null
        return BankSms(bank, parsers.getValue(bank).read(body))
    }
}
