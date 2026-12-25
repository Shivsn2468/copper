package com.copper.capture.sms

import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Money

/** The banks whose SMS Copper reads, and the account each one's payments belong to. */
enum class Bank(val account: DefaultAccount) {
    KOTAK(DefaultAccount.KOTAK),
    /** Jupiter's messages come from Federal Bank, its partner bank (D-058). */
    JUPITER(DefaultAccount.JUPITER),
}

/** How the money moved. */
enum class PaymentMethod { UPI, CARD, ATM, NEFT, IMPS, OTHER }

/** Why a bank SMS is not a payment. */
enum class SkipReason {
    /** A one-time password: dropped at once, never stored or shown. */
    OTP,
    /** A payment that didn't go through. */
    FAILED,
    /** A UPI AutoPay mandate being set up or cancelled: no money moved. */
    MANDATE,
    /** "Will be debited" on a later date: the real debit comes in its own SMS. */
    ADVANCE_NOTICE,
    /** Offers, alerts and notices with no money moving. */
    NOT_MONEY,
}

/** What one bank SMS turned out to be. */
sealed interface SmsReading {

    /**
     * Money that left or arrived in the account. [counterparty] is the shop or person as the bank
     * wrote it. [upiReference] is the 12-digit UPI number used later to find doubles; [reference]
     * holds any other reference (card, NEFT, IMPS, or the original payment of a reversal).
     */
    data class Payment(
        val direction: Direction,
        val amount: Money,
        val method: PaymentMethod,
        val counterparty: String? = null,
        val upiReference: String? = null,
        val reference: String? = null,
        val isReversal: Boolean = false,
    ) : SmsReading

    data class Skipped(val reason: SkipReason) : SmsReading

    /** Mentions money moving, but no pattern fits: listed on the "Unrecognised messages" screen. */
    data object Unrecognised : SmsReading
}

/** One SMS from a bank Copper reads. */
data class BankSms(val bank: Bank, val reading: SmsReading)

/** Reads the SMS of one bank. Adding a bank means adding one of these, with sample tests. */
interface BankSmsParser {
    val bank: Bank
    fun read(body: String): SmsReading
}
