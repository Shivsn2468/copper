package com.copper.core.model

import java.time.Duration
import kotlin.math.abs

/**
 * How far apart two records of the same amount, account and direction can be and still be one
 * payment, when no UPI number tells them apart (D-066, D-095).
 */
object Doubles {
    private val SAME_KIND: Duration = Duration.ofMinutes(2)

    /** A bank SMS can trail the app's notification for the same money by several minutes. */
    private val NOTIFICATION_AND_SMS: Duration = Duration.ofMinutes(10)

    fun closeInTime(one: Transaction, other: Transaction): Boolean {
        val sources = setOf(one.source, other.source)
        val window = if (sources == setOf(TransactionSource.NOTIFICATION, TransactionSource.SMS)) NOTIFICATION_AND_SMS else SAME_KIND
        return abs(Duration.between(one.occurredAt, other.occurredAt).toMillis()) <= window.toMillis()
    }
}
