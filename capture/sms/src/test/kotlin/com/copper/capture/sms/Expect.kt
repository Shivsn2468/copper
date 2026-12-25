package com.copper.capture.sms

import com.copper.core.model.Direction
import com.copper.core.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Short ways to write what a sample should read as. */
object Expect {

    fun debit(
        amount: String,
        method: PaymentMethod,
        counterparty: String? = null,
        upi: String? = null,
        reference: String? = null,
    ) = SmsReading.Payment(Direction.DEBIT, money(amount), method, counterparty, upi, reference)

    fun credit(
        amount: String,
        method: PaymentMethod,
        counterparty: String? = null,
        upi: String? = null,
        reference: String? = null,
        reversal: Boolean = false,
    ) = SmsReading.Payment(Direction.CREDIT, money(amount), method, counterparty, upi, reference, reversal)

    fun skipped(reason: SkipReason) = SmsReading.Skipped(reason)

    private fun money(amount: String) = Money.parse(amount) ?: error("Bad amount in test: $amount")

    /**
     * Checks that every sample has exactly one expectation, comes from [bank]'s sender and reads as
     * expected. All differences are listed at once.
     */
    fun checkAll(bank: Bank, samples: List<Sample>, expected: Map<String, SmsReading>) {
        assertTrue("No samples found", samples.isNotEmpty())
        assertEquals("Samples without an expectation, or expectations without a sample",
            expected.keys, samples.map { it.id }.toSet())

        val problems = samples.mapNotNull { sample ->
            val read = SmsReader.read(sample.sender, sample.body)
            when {
                read == null -> "${sample.id}: sender ${sample.sender} not recognised"
                read.bank != bank -> "${sample.id}: read as ${read.bank}"
                read.reading != expected[sample.id] ->
                    "${sample.id}:\n  expected ${expected[sample.id]}\n  got      ${read.reading}"
                else -> null
            }
        }
        assertTrue(problems.joinToString("\n", prefix = "\n"), problems.isEmpty())
    }
}
