package com.copper.capture.sms

import com.copper.core.model.Direction.CREDIT
import com.copper.core.model.Direction.DEBIT

/** Kotak Mahindra Bank, senders ending `KOTAKB`. Each wording comes from a sample in `samples/kotak.txt`. */
object KotakParser : BankSmsParser {
    override val bank = Bank.KOTAK

    private const val DATE = """\d{2}-\d{2}-\d{2,4}"""

    private val patterns = listOf(
        // Sent Rs.427.00 from Kotak Bank A/c X2222 to PERSON B on 08-06-26. UPI Ref 900000000003.
        PaymentPattern("""Sent $MONEY from Kotak Bank A/?c \S+ to (.+?) on $DATE\.? ?UPI Ref:? ?(\d{12})""") {
            it.payment(DEBIT, PaymentMethod.UPI, counterparty = 2, upiReference = 3)
        },
        // Received Rs.508.00 in your Kotak Bank AC 2222 from PERSON E on 12-05-26.UPI Ref:900000000009
        PaymentPattern("""Received $MONEY in your Kotak Bank A/?c \S+ from (.+?) on $DATE\.? ?UPI Ref:? ?(\d{12})""") {
            it.payment(CREDIT, PaymentMethod.UPI, counterparty = 2, upiReference = 3)
        },
        // Rs.84180 credited to your Kotak Bank a/c XX2222 via NEFT from beneficiary PERSON I. UTR Ref. AAAAA9…
        PaymentPattern(
            """$MONEY (?:is )?credited to your Kotak Bank a/c \S+ via (NEFT|IMPS|RTGS) from (?:beneficiary )?(.+?)\.? (?:UTR )?Ref\.?:? ?([A-Z0-9]+)""",
        ) {
            val method = when (it.groupValues[2].uppercase()) {
                "NEFT" -> PaymentMethod.NEFT
                "IMPS" -> PaymentMethod.IMPS
                else -> PaymentMethod.OTHER
            }
            it.payment(CREDIT, method, counterparty = 3, reference = 4)
        },
        // Received Rs. 5.00 on 10-07-25 in your Kotak Bank A/C x2222 by an A/C linked to mobile x666. IMPS Ref no 9…
        PaymentPattern("""Received $MONEY on \S+ in your Kotak Bank A/?c \S+ by .+? IMPS Ref no\.? ?(\d+)""") {
            it.payment(CREDIT, PaymentMethod.IMPS, reference = 2)
        },
        // Rs. 5.00 is credited to Kotak Bank A/C no. XXXXXX2222 for reversal of UPI transaction Ref no 9…
        // Rs.22.00 is credited to Kotak Bank a/c no. 2222 on 23-08-24 as a reversal of debit transaction (UPI Ref no 9…)
        PaymentPattern("""$MONEY is credited to Kotak Bank A/?c(?: no\.?)? \S+ .*?\breversal\b.*?UPI.*?Ref no\.? ?(\d{12})""") {
            it.payment(CREDIT, PaymentMethod.UPI, reference = 2, isReversal = true)
        },
        // You've spent Rs.74.00 thru Kotak Bank Debit Card XX4444 at SPOTIFY on 13/02/2025
        PaymentPattern("""You.ve spent $MONEY thru Kotak Bank (?:Debit |Credit )?Card \S+ at (.+?) on \d{2}/\d{2}/\d{4}""") {
            it.payment(DEBIT, PaymentMethod.CARD, counterparty = 2)
        },
        // Auto-Pay AUTOPAY001 of INR 92.00 to Google Play debited via Kotak Card x4444 on 07/01/2026.
        PaymentPattern("""Auto-Pay \S+ of $MONEY to (.+?) debited via Kotak (?:Bank )?(?:Debit |Credit )?Card""") {
            it.payment(DEBIT, PaymentMethod.CARD, counterparty = 2)
        },
        // INR 9,561.00 is credited to your Kotak Bank Account ending XXXXXX2222 on 30/06/2026 towards Direct Benefit Transfer Credit.
        PaymentPattern("""$MONEY is credited to your Kotak Bank Account ending \S+ on \S+ towards (.+?)\.?$""") {
            it.payment(CREDIT, PaymentMethod.OTHER, counterparty = 2)
        },
    )

    override fun read(body: String): SmsReading = SmsRules.read(body, patterns)
}
