package com.copper.core.model

import java.time.Instant

/** What changed the balance with a person. Stored by name: renaming one needs a migration. */
enum class DebtKind {
    /** All or part of a payment in Copper. */
    PAYMENT,

    /** They paid for something and you owe them your share. No money of yours moved yet. */
    THEY_PAID,

    /** You agreed to call it settled without any money moving. */
    CLEARED,
}

/** One line in the history with a person. */
data class DebtEntry(
    val id: Long,
    val personId: Long,
    val kind: DebtKind,
    /** Always positive; [direction] says which way it moves the balance. */
    val amount: Money,
    /** DEBIT: they owe you more (or you owe them less). CREDIT: the other way round. */
    val direction: Direction,
    val at: Instant,
    /** The payment this is part of; null for the kinds without one. */
    val transactionId: Long? = null,
    /** This part pays for your share of something, so it counts as spending although it settles the balance. */
    val isSpending: Boolean = false,
    val note: String? = null,
)

/** A part of a payment that belongs to one person. */
data class LoanPart(val personId: Long, val amount: Money, val isSpending: Boolean = false)

/** A payment that looks like [person] settling up with you, or you with them. Copper asks; it never decides. */
data class RepaymentQuestion(val person: Person, val transaction: Transaction)

/**
 * Who owes whom, worked out from the entries each time and never stored. Plain logic with no Android
 * in it, so it is tested.
 */
object Debts {
    /** Above zero they owe you; below zero you owe them. */
    fun balance(entries: Iterable<DebtEntry>): Money =
        Money(entries.sumOf { if (it.direction == Direction.DEBIT) it.amount.paise else -it.amount.paise })

    /**
     * How much of what you owe this person is for your share of things they paid for. Paying it is
     * spending; giving back money you borrowed isn't. Never more than you owe them now.
     */
    fun shareToPay(entries: List<DebtEntry>): Money {
        val shares = entries.filter { it.kind == DebtKind.THEY_PAID }.sumOf { it.amount.paise }
        val paid = entries.filter { it.isSpending }.sumOf { it.amount.paise }
        return Money(minOf(shares - paid, -balance(entries).paise).coerceAtLeast(0))
    }

    /**
     * How much of a payment of [amount] to suggest for this person: all of it, except that money
     * coming in only covers what they owe you. What is above that may be a gift.
     */
    fun suggested(amount: Money, direction: Direction, entries: List<DebtEntry>): Money {
        val owed = balance(entries)
        return if (direction == Direction.CREDIT && owed > Money.ZERO) minOf(amount, owed) else amount
    }

    /** One person's part as it is saved: what pays for your share of something is kept apart, because it is spending. */
    fun parts(personId: Long, amount: Money, direction: Direction, entries: List<DebtEntry>): List<LoanPart> {
        val spending = if (direction == Direction.DEBIT) minOf(amount, shareToPay(entries)) else Money.ZERO
        return listOf(LoanPart(personId, spending, isSpending = true), LoanPart(personId, amount - spending))
            .filter { it.amount > Money.ZERO }
    }

    /** What each of [others] people owes when a bill is split equally with you. Paise that don't divide stay with you. */
    fun equalShare(amount: Money, others: Int): Money = Money(amount.paise / (others + 1))

    /**
     * The same split after the payment's amount changed from [before] to [after]: a payment that was
     * all lent stays all lent, and an equal split stays equal, to the paisa.
     */
    fun rescaled(parts: List<Money>, before: Money, after: Money): List<Money> {
        // The sum of the parts so far is scaled, not each part, so no paisa is lost to rounding.
        fun scaled(paise: Long): Long =
            (paise.toBigInteger() * after.paise.toBigInteger() / before.paise.toBigInteger()).toLong()
        var sum = 0L
        return parts.map {
            val start = scaled(sum)
            sum += it.paise
            Money(scaled(sum) - start)
        }
    }

    /** When the balance last left zero: anything before that has nothing to do with what is owed now. */
    fun openSince(entries: List<DebtEntry>): Instant? {
        var paise = 0L
        var since: Instant? = null
        for (entry in entries.sortedWith(compareBy({ it.at }, { it.id }))) {
            val next = paise + if (entry.direction == Direction.DEBIT) entry.amount.paise else -entry.amount.paise
            if (next == 0L) since = null else if (since == null || (next > 0) != (paise > 0)) since = entry.at
            paise = next
        }
        return since
    }

    /**
     * Payments that may settle a balance, newest first. One must go the right way, be newer than the
     * debt, and either carry a name you linked to the person or that contains theirs, or, for money
     * received without any name (the Jupiter app gives none), be exactly what one person owes.
     * [links] maps [Sorting.payeeKey] to a person. [candidates] must not hold payments already marked.
     */
    fun questions(
        people: List<Person>,
        entries: List<DebtEntry>,
        links: Map<String, Long>,
        rejected: Set<Long>,
        candidates: List<Transaction>,
    ): List<RepaymentQuestion> {
        val byPerson = entries.groupBy { it.personId }
        val open = people.mapNotNull { person ->
            val own = byPerson[person.id].orEmpty()
            openSince(own)?.let { Open(person, balance(own), it) }
        }
        if (open.isEmpty()) return emptyList()
        return candidates
            .filter { it.id !in rejected && it.loan == null && it.countsInTotals && it.categoryId in UNCERTAIN }
            .sortedWith(compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id })
            .mapNotNull { payment ->
                val fitting = open.filter { it.isSettledBy(payment) }
                val key = Sorting.payeeKey(payment.merchant)
                val match = if (key == null) {
                    // With two people owing the same amount there is no telling whose it is.
                    fitting.filter { payment.direction == Direction.CREDIT && it.balance == payment.amount }.singleOrNull()
                } else {
                    fitting.firstOrNull { links[key] == it.person.id }
                        ?: fitting.takeIf { key !in links }?.filter { key.hasWords(it.person.name) }?.singleOrNull()
                }
                match?.let { RepaymentQuestion(it.person, payment) }
            }
    }

    private class Open(val person: Person, val balance: Money, val since: Instant) {
        /** Money in when they owe you, money out when you owe them. */
        fun isSettledBy(payment: Transaction): Boolean =
            payment.occurredAt > since && (payment.direction == Direction.CREDIT) == (balance > Money.ZERO)
    }

    /** Unsorted, or somewhere a friend's money lands. A salary or a shop is never asked about. */
    private val UNCERTAIN = setOf(
        null,
        DefaultCategory.FAMILY.id,
        DefaultCategory.FAMILY_INCOME.id,
        DefaultCategory.OTHER.id,
        DefaultCategory.OTHER_INCOME.id,
    )

    /** Whole words only: "asha" is in "asha test", but not in "natasha test". */
    private fun String.hasWords(name: String): Boolean {
        val wanted = Sorting.payeeKey(name) ?: return false
        return " $wanted " in " ${replace(NOT_LETTERS, " ").trim()} "
    }

    private val NOT_LETTERS = Regex("""[^\p{L}\p{M}\p{N}]+""")
}
