package com.copper.core.model

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * A calendar month, from the 1st at midnight up to (not including) the 1st of the next
 * month, in the phone's time zone.
 */
data class MonthRange(val start: Instant, val endExclusive: Instant) {
    operator fun contains(instant: Instant) = instant >= start && instant < endExclusive

    companion object {
        fun of(month: YearMonth, zone: ZoneId) = MonthRange(
            start = month.atDay(1).atStartOfDay(zone).toInstant(),
            endExclusive = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant(),
        )

        fun containing(instant: Instant, zone: ZoneId) =
            of(YearMonth.from(instant.atZone(zone)), zone)
    }
}

/** Spent and received in a set of transactions; transfers, ignored ones and money lent or borrowed are left out. */
data class Totals(val spent: Money, val received: Money)

fun Iterable<Transaction>.totals(): Totals {
    var spent = Money.ZERO
    var received = Money.ZERO
    for (t in this) {
        if (!t.countsInTotals) continue
        when (t.direction) {
            Direction.DEBIT -> spent += t.counted
            Direction.CREDIT -> received += t.counted
        }
    }
    return Totals(spent, received)
}
