package com.copper.capture.sms

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Transaction
import java.time.LocalDate
import java.time.ZoneId

/**
 * Payments from before this month, which switching Bank SMS on doesn't read (D-078). You add them
 * yourself from Settings, after seeing how many there are. Plain logic, tested.
 */
object OlderPayments {
    /** The days covered: [first] up to and including [last]. */
    data class Period(val first: LocalDate, val last: LocalDate)

    /** From 1 January up to the end of last month. In January that is the whole year before. */
    fun period(today: LocalDate): Period {
        val last = today.withDayOfMonth(1).minusDays(1)
        return Period(last.withDayOfYear(1), last)
    }

    /**
     * What [messages] would add for [period], given what the ledger holds around it ([existing]).
     * An old ATM withdrawal only adds the bank's side: that cash was spent long ago, so putting it
     * in your wallet now would make "Cash in hand" wrong.
     */
    fun newEntries(
        messages: List<IncomingSms>,
        existing: List<Transaction>,
        period: Period,
        zone: ZoneId,
    ): List<Transaction> {
        val inPeriod = messages.filter { it.receivedAt.atZone(zone).toLocalDate() in period.first..period.last }
        return SmsEntries.newEntries(inPeriod, existing, zone).filter { it.accountId != DefaultAccount.CASH.id }
    }
}
