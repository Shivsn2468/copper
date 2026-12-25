package com.copper.core.model

enum class AccountKind { BANK, CASH }

/**
 * Somewhere money is held. [key] is stable and never shown: parsers and the widget find
 * accounts by it. Balances are not tracked for now, except cash from Phase 2.
 */
data class Account(
    val id: Long,
    val key: String,
    val name: String,
    val kind: AccountKind,
) {
    init {
        require(key.isNotBlank()) { "Account key must not be blank" }
        require(name.isNotBlank()) { "Account name must not be blank" }
    }
}

/** The accounts every install starts with. Ids are fixed so that seeding is repeatable. */
enum class DefaultAccount(val id: Long, val key: String, val displayName: String, val kind: AccountKind) {
    KOTAK(1, "kotak", "Kotak", AccountKind.BANK),
    JUPITER(2, "jupiter", "Jupiter", AccountKind.BANK),
    CASH(3, "cash", "Cash", AccountKind.CASH),
    ;

    fun toAccount() = Account(id, key, displayName, kind)
}
