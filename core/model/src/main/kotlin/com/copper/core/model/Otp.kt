package com.copper.core.model

/**
 * Spots one-time passwords and other secret codes, so that bank SMS and payment-app notifications
 * holding one are dropped before anything else reads them. They are never logged or stored.
 */
object Otp {
    private val WORDS = Regex(
        """\bOTP\b|one[ -]?time pass|verification code|do not share|don'?t share""",
        RegexOption.IGNORE_CASE,
    )

    fun looksLikeOtp(text: String): Boolean = WORDS.containsMatchIn(text)
}
