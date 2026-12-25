package com.copper.core.model

/** Payments to (or from) one payee that still have no category, newest first. */
data class PayeeGroup(
    /** The name as the newest payment shows it; null when the bank gave none (such a payment stands alone). */
    val payee: String?,
    val direction: Direction,
    val transactions: List<Transaction>,
) {
    val total: Money get() = Money(transactions.sumOf { it.counted.paise })
}

/**
 * Sorts payments into categories: first what you taught Copper about a payee, then well-known shops.
 * Whatever is left waits for you. Plain logic with no Android in it, so it is tested.
 */
object Sorting {
    private val SPACES = Regex("""\s+""")

    /** Two spellings of one payee ("ZEPTO  Mark", "zepto mark") give the same key. */
    fun payeeKey(payee: String?): String? =
        payee?.replace(SPACES, " ")?.trim()?.lowercase()?.ifEmpty { null }

    fun needsSorting(transaction: Transaction): Boolean =
        transaction.categoryId == null && transaction.countsInTotals

    /** Unsorted payments grouped by payee, the largest total first. Money out and in are never mixed. */
    fun groups(transactions: List<Transaction>): List<PayeeGroup> =
        transactions.filter(::needsSorting)
            .sortedWith(compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id })
            .groupBy { Triple(payeeKey(it.merchant), it.direction, if (payeeKey(it.merchant) == null) it.id else null) }
            .map { (key, items) -> PayeeGroup(items.first().merchant?.trim()?.ifEmpty { null }, key.second, items) }
            .sortedByDescending { it.total }

    /**
     * Where [transaction] belongs: a category id, [Rule.OWN_TRANSFER], or null if Copper can't tell.
     * [kinds] holds the kind of every usable category, so a rule never puts money received into a
     * spending category (a shop's refund, a friend paying you back) or the other way round.
     */
    fun choose(transaction: Transaction, rules: List<Rule>, kinds: Map<Long, CategoryKind>): Long? {
        if (!needsSorting(transaction)) return null
        val key = payeeKey(transaction.merchant) ?: return null
        val wanted = transaction.direction.categoryKind
        return rules
            .filter { it.enabled && it.type == RuleType.MERCHANT && payeeKey(it.pattern) == key }
            .filter { it.categoryId == Rule.OWN_TRANSFER || kinds[it.categoryId] == wanted }
            .minWithOrNull(compareBy<Rule> { it.origin }.thenByDescending { it.id })
            ?.categoryId
            ?: KnownShops.categoryOf(key).takeIf { transaction.direction == Direction.DEBIT }?.id?.takeIf { it in kinds }
    }

    /** The rules that a new choice of [target] for the same payee replaces. */
    fun replacedBy(target: Long, payee: String, rules: List<Rule>, kinds: Map<Long, CategoryKind>): List<Rule> {
        val key = payeeKey(payee)
        return rules.filter {
            it.type == RuleType.MERCHANT && payeeKey(it.pattern) == key &&
                (target == Rule.OWN_TRANSFER || it.categoryId == Rule.OWN_TRANSFER || kinds[it.categoryId] == kinds[target])
        }
    }
}

/** Spending categories for money out, income categories for money in. */
val Direction.categoryKind: CategoryKind
    get() = if (this == Direction.DEBIT) CategoryKind.SPENDING else CategoryKind.INCOME

/** Well-known Indian shops and services, looked up in a payee's name. Your own choices always win. */
object KnownShops {
    /** Short names must be a whole word: "ola" is a taxi, but "olavakkode stores" isn't. */
    private val WHOLE_WORDS = setOf("ola", "jio", "uber", "pvr", "inox", "kfc", "hpcl", "bpcl", "ikea", "ajio")

    /** Tried in order, so "swiggy instamart" is groceries before "swiggy" is food. */
    private val SHOPS: List<Pair<Regex, DefaultCategory>> = listOf(
        DefaultCategory.GROCERIES to "instamart|blinkit|grofers|zepto|bigbasket|big basket|jiomart|dmart",
        DefaultCategory.ENTERTAINMENT to "netflix|spotify|hotstar|jiohotstar|bookmyshow|prime ?video|amazon prime|google play|youtube|pvr|inox",
        DefaultCategory.FOOD to "swiggy|zomato|domino|mcdonald|kfc|burger king|pizza hut|starbucks",
        DefaultCategory.TRANSPORT to "uber|ola|olacabs|rapido|namma yatri",
        DefaultCategory.TRAVEL to "irctc|makemytrip|redbus|goibibo|cleartrip|ixigo|airbnb",
        DefaultCategory.FUEL to "indian ?oil|bharat petroleum|hindustan petroleum|hpcl|bpcl",
        DefaultCategory.HEALTH to "apollo|pharmeasy|1mg|tata 1mg|netmeds|medplus|practo",
        DefaultCategory.RECHARGE to "jio|airtel|vodafone|bsnl",
        // Card messages cut names short: "Bharat Con" is Bharat Connect, the bill payment network.
        DefaultCategory.BILLS to "bharat con|bharat connect|bharat billpay|bescom|tata power",
        DefaultCategory.SHOPPING to "amazon|amazonin|flipkart|myntra|ajio|meesho|nykaa|decathlon|ikea",
        DefaultCategory.INVESTMENTS to "zerodha|groww|upstox",
    ).map { (category, names) -> wordStart(names) to category }

    private fun wordStart(names: String): Regex =
        Regex(names.split('|').joinToString("|") { if (it in WHOLE_WORDS) "\\b$it\\b" else "\\b$it" })

    /** Names that contain a shop's name but aren't the shop. */
    private val NOT_A_SHOP = Regex("""payments bank|payment bank""")

    /** [key] is a [Sorting.payeeKey]. In a UPI ID only the part before the @ counts: the rest names an app or bank. */
    fun categoryOf(key: String): DefaultCategory? {
        val name = key.substringBefore('@')
        if (NOT_A_SHOP.containsMatchIn(name)) return null
        return SHOPS.firstOrNull { (shop, _) -> shop.containsMatchIn(name) }?.second
    }
}
