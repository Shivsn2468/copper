package com.copper.capture.sms

import com.copper.core.model.Direction.DEBIT

/**
 * Jupiter, whose messages come from Federal Bank (senders ending `FEDBNK`). Each wording comes from a
 * sample in `samples/jupiter.txt`. No credit messages were found in the inbox yet, so any money
 * arriving shows as "Unrecognised" until a sample is added.
 */
object JupiterParser : BankSmsParser {
    override val bank = Bank.JUPITER

    /** 27AUG26 or 01FEB2025. */
    private const val DATE = """\d{2}[A-Z]{3}\d{2,4}"""

    private val patterns = listOf(
        // Debited Rs 209.00 from a/c X1111 on 12May26 15:17 via UPI to PERSON A. Ref 900000000001.Bal …
        PaymentPattern("""Debited $MONEY from a/c \S+ on .+? via UPI to (.+?)\. ?Ref:? ?(\d{12})""") {
            it.payment(DEBIT, PaymentMethod.UPI, counterparty = 2, upiReference = 3)
        },
        // Rs 888.00 sent via UPI on 09-08-2025 at 09:11:50 to PERSON J.Ref:900000000024.
        // Rs 100.00 debited via UPI on 01-01-2025 10:00:00 to VPA user3@ybl.Ref No 900000000035.
        PaymentPattern("""$MONEY (?:sent|debited) via UPI on .+? to (?:VPA )?(.+?)\. ?Ref(?: No)?:? ?(\d{12})""") {
            it.payment(DEBIT, PaymentMethod.UPI, counterparty = 2, upiReference = 3)
        },
        // Rs 1545 spent@ AMAZONIN on 27AUG26 19:43 Bal Rs 12,345.67 Ref 900000000005.
        // (Some phones show the @ as ¡.)
        PaymentPattern("""$MONEY spent ?[@¡] ?(.+?) on $DATE(?:.*?\bRef:? ?(\d+))?""") {
            it.payment(DEBIT, PaymentMethod.CARD, counterparty = 2, reference = 3)
        },
        // Rs 8524 withdrawn@ ICICI BA on 18AUG25 20:09 Bal Rs 12,345.67 Ref 900000000025.
        PaymentPattern("""$MONEY withdrawn ?[@¡] ?(.+?) on $DATE(?:.*?\bRef:? ?(\d+))?""") {
            it.payment(DEBIT, PaymentMethod.ATM, counterparty = 2, reference = 3)
        },
        // Rs.2196 debited by ECOM Txn using your card XX3333 at FLIPKART PAYMEN on 01FEB2025 18:52:44.
        PaymentPattern("""$MONEY debited by \S+ Txn using your card \S+ at (.+?) on $DATE""") {
            it.payment(DEBIT, PaymentMethod.CARD, counterparty = 2)
        },
        // Dear Customer,Rs.941 debited from your A/c XX1111 via HDFC BANK L ATM on 13AUG2023 18:41:17.
        PaymentPattern("""$MONEY debited from your A/c \S+ via (.+?) ATM on""") {
            it.payment(DEBIT, PaymentMethod.ATM, counterparty = 2)
        },
    )

    override fun read(body: String): SmsReading = SmsRules.read(body, patterns)
}
