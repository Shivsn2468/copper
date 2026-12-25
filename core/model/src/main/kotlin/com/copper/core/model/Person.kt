package com.copper.core.model

import java.time.LocalDate

/** Someone you lend to or borrow from (Phase 9). Typed by you; contacts are never read. */
data class Person(
    val id: Long = 0,
    val name: String,
    val note: String? = null,
    /** Kept because of the history, but not offered any more. */
    val hidden: Boolean = false,
    /** The day to be reminded to settle up; null for no reminder. */
    val remindOn: LocalDate? = null,
    /** Whether the reminder for [remindOn] was already given. */
    val reminded: Boolean = false,
) {
    init {
        require(name.isNotBlank()) { "Name must not be blank" }
    }
}
