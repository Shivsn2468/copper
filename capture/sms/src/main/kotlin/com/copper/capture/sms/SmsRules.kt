package com.copper.capture.sms

import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Otp

/** An amount after Rs, Rs., INR or ₹, such as "Rs.1,250.50" or "INR 92.00". Group 1 is the number. */
internal const val MONEY = """(?:Rs\.?|INR|₹) ?([\d,]+(?:\.\d{1,2})?)"""

/** One wording a bank uses for a payment. [build] turns a match into a payment, or null if it doesn't add up. */
internal class PaymentPattern(pattern: String, private val build: (MatchResult) -> SmsReading.Payment?) {
    private val regex = Regex(pattern, RegexOption.IGNORE_CASE)
    fun read(text: String): SmsReading.Payment? = regex.find(text)?.let(build)
}

/** Builds a payment from a match whose group 1 is the amount. */
internal fun MatchResult.payment(
    direction: Direction,
    method: PaymentMethod,
    counterparty: Int? = null,
    upiReference: Int? = null,
    reference: Int? = null,
    isReversal: Boolean = false,
): SmsReading.Payment? {
    val amount = Money.parse(groupValues[1]) ?: return null
    return SmsReading.Payment(
        direction = direction,
        amount = amount,
        method = method,
        counterparty = counterparty?.let { group(it) },
        upiReference = upiReference?.let { group(it) },
        reference = reference?.let { group(it) },
        isReversal = isReversal,
    )
}

private fun MatchResult.group(index: Int): String? =
    groups[index]?.value?.trim()?.trimEnd('.', ',')?.ifBlank { null }

/** The checks every bank shares, in this order. */
internal object SmsRules {
    private val FAILED = Regex("""\b(failed|declined|unsuccessful|rejected)\b""", RegexOption.IGNORE_CASE)
    private val CREDITED = Regex("""\bcredited\b""", RegexOption.IGNORE_CASE)
    private val MANDATE = Regex("""\bmandate\b""", RegexOption.IGNORE_CASE)
    private val ADVANCE_NOTICE = Regex("""will be (?:auto[ -]?)?debited""", RegexOption.IGNORE_CASE)
    private val ANY_AMOUNT = Regex("""(?:Rs\.?|INR|₹) ?\d""", RegexOption.IGNORE_CASE)
    private val MONEY_WORD = Regex(
        """\b(debited|credited|spent|withdrawn|sent|received|paid|deducted|transferred|refunded)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val SPACES = Regex("""\s+""")

    /**
     * 1. OTPs are skipped first, so they never reach the "Unrecognised" list.
     * 2. Failed payments, mandates and advance notices are skipped.
     * 3. The bank's own [patterns] are tried in order.
     * 4. Whatever is left is "Unrecognised" if it names an amount and money moving, otherwise not money.
     */
    fun read(body: String, patterns: List<PaymentPattern>): SmsReading {
        val text = body.replace(SPACES, " ").trim()
        return when {
            Otp.looksLikeOtp(text) -> SmsReading.Skipped(SkipReason.OTP)
            FAILED.containsMatchIn(text) && !CREDITED.containsMatchIn(text) -> SmsReading.Skipped(SkipReason.FAILED)
            MANDATE.containsMatchIn(text) -> SmsReading.Skipped(SkipReason.MANDATE)
            ADVANCE_NOTICE.containsMatchIn(text) -> SmsReading.Skipped(SkipReason.ADVANCE_NOTICE)
            else -> patterns.firstNotNullOfOrNull { it.read(text) }
                ?: if (ANY_AMOUNT.containsMatchIn(text) && MONEY_WORD.containsMatchIn(text)) {
                    SmsReading.Unrecognised
                } else {
                    SmsReading.Skipped(SkipReason.NOT_MONEY)
                }
        }
    }
}
