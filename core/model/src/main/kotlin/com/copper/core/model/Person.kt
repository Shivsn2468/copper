package com.copper.core.model

/** Someone you lend to or borrow from (Phase 9). Typed by you; contacts are never read. */
data class Person(
    val id: Long = 0,
    val name: String,
    val note: String? = null,
) {
    init {
        require(name.isNotBlank()) { "Name must not be blank" }
    }
}
