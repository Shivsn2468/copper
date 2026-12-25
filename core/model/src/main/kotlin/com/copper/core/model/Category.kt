package com.copper.core.model

/** Whether a category is for money going out or coming in. */
enum class CategoryKind { SPENDING, INCOME }

/**
 * A category. Default categories carry a [default] so the UI can show their translated
 * name, colour and icon; categories you create later carry a [customName] instead.
 */
data class Category(
    val id: Long,
    val kind: CategoryKind,
    val default: DefaultCategory? = null,
    val customName: String? = null,
    val archived: Boolean = false,
) {
    init {
        require((default == null) != (customName == null)) {
            "A category is either a default one or has a custom name, not both"
        }
        require(customName == null || customName.isNotBlank()) { "Custom name must not be blank" }
        require(default == null || default.kind == kind) { "Kind must match the default category" }
    }
}

/** The categories every install starts with, from the plan. Ids are fixed and never reused. */
enum class DefaultCategory(val id: Long, val kind: CategoryKind) {
    FOOD(1, CategoryKind.SPENDING),
    GROCERIES(2, CategoryKind.SPENDING),
    TRANSPORT(3, CategoryKind.SPENDING),
    FUEL(4, CategoryKind.SPENDING),
    SHOPPING(5, CategoryKind.SPENDING),
    BILLS(6, CategoryKind.SPENDING),
    RECHARGE(7, CategoryKind.SPENDING),
    RENT(8, CategoryKind.SPENDING),
    HEALTH(9, CategoryKind.SPENDING),
    ENTERTAINMENT(10, CategoryKind.SPENDING),
    TRAVEL(11, CategoryKind.SPENDING),
    EDUCATION(12, CategoryKind.SPENDING),
    PERSONAL_CARE(13, CategoryKind.SPENDING),
    GIFTS(14, CategoryKind.SPENDING),
    EMI(15, CategoryKind.SPENDING),
    FEES(16, CategoryKind.SPENDING),
    INVESTMENTS(17, CategoryKind.SPENDING),
    OTHER(18, CategoryKind.SPENDING),
    FAMILY(19, CategoryKind.SPENDING),

    SALARY(101, CategoryKind.INCOME),
    REFUND(102, CategoryKind.INCOME),
    CASHBACK(103, CategoryKind.INCOME),
    INTEREST(104, CategoryKind.INCOME),
    OTHER_INCOME(105, CategoryKind.INCOME),
    FAMILY_INCOME(106, CategoryKind.INCOME),
    ;

    fun toCategory() = Category(id = id, kind = kind, default = this)

    companion object {
        /** Ids below this are reserved for defaults; categories you add get ids from here up. */
        const val FIRST_CUSTOM_ID = 1_000L

        fun byId(id: Long): DefaultCategory? = entries.firstOrNull { it.id == id }
    }
}
