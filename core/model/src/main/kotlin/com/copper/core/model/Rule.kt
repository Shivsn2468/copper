package com.copper.core.model

/** What a rule looks at (Phase 5). */
enum class RuleType {
    /** The merchant or payee name equals [Rule.pattern], ignoring case. */
    MERCHANT,

    /** The UPI ID contains [Rule.pattern], ignoring case. */
    UPI_ID_CONTAINS,

    /** The message or note contains [Rule.pattern] as a word, ignoring case. */
    KEYWORD,

    /** The amount is between [Rule.minAmount] and [Rule.maxAmount], both included. */
    AMOUNT_RANGE,

    /** The transaction is on [Rule.accountId]. */
    ACCOUNT,
}

/** Where a rule came from. Rules are tried in this order: yours first, built-in last. */
enum class RuleOrigin { USER, LEARNED, BUILT_IN }

/** Puts matching transactions into [categoryId], or marks them as moves between your own accounts ([OWN_TRANSFER]). */
data class Rule(
    val id: Long = 0,
    val type: RuleType,
    val categoryId: Long,
    val origin: RuleOrigin,
    val pattern: String? = null,
    val minAmount: Money? = null,
    val maxAmount: Money? = null,
    val accountId: Long? = null,
    val enabled: Boolean = true,
) {
    init {
        when (type) {
            RuleType.MERCHANT, RuleType.UPI_ID_CONTAINS, RuleType.KEYWORD ->
                require(!pattern.isNullOrBlank()) { "$type rule needs a pattern" }
            RuleType.AMOUNT_RANGE -> {
                require(minAmount != null || maxAmount != null) { "Amount rule needs a limit" }
                require(minAmount == null || maxAmount == null || minAmount <= maxAmount) {
                    "Minimum must not be above maximum"
                }
            }
            RuleType.ACCOUNT -> require(accountId != null) { "Account rule needs an account" }
        }
    }

    companion object {
        /**
         * Used as [categoryId] by a rule that says "this payee is me": the money only moved between
         * your own accounts, so it isn't spending. Real category ids start at 1.
         */
        const val OWN_TRANSFER = 0L
    }
}
