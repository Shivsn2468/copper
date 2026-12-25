package com.copper.core.model

import java.time.Duration
import kotlin.math.abs

/**
 * How far apart two records of the same amount, account and direction can be and still be one
 * payment, when no UPI number tells them apart (D-066, D-095).
 */
object Doubles {
    private val SAME_KIND: Duration = Duration.ofMinutes(2)

    /** A bank SMS can trail the app's notification or the statement's time for the same money by several minutes. */
    private val TWO_RECORDS: Duration = Duration.ofMinutes(10)

    /** Made by the bank or its app. Entries of yours are left out: their time may be when you typed them. */
    private val FROM_THE_BANK = setOf(TransactionSource.SMS, TransactionSource.NOTIFICATION, TransactionSource.STATEMENT_IMPORT)

    fun closeInTime(one: Transaction, other: Transaction): Boolean {
        val twoRecords = one.source != other.source && one.source in FROM_THE_BANK && other.source in FROM_THE_BANK
        val window = if (twoRecords) TWO_RECORDS else SAME_KIND
        return abs(Duration.between(one.occurredAt, other.occurredAt).toMillis()) <= window.toMillis()
    }
}
