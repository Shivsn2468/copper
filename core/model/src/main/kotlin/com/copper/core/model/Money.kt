package com.copper.core.model

/** An amount of rupees, held as whole paise so that sums are always exact. */
@JvmInline
value class Money(val paise: Long) : Comparable<Money> {

    operator fun plus(other: Money) = Money(Math.addExact(paise, other.paise))

    operator fun minus(other: Money) = Money(Math.subtractExact(paise, other.paise))

    override fun compareTo(other: Money) = paise.compareTo(other.paise)

    /** Indian grouping, e.g. ₹1,23,456. Paise are shown only when there are any. */
    fun format(): String {
        val magnitude = if (paise < 0) 0UL - paise.toULong() else paise.toULong()
        val fraction = magnitude % 100UL
        return buildString {
            if (paise < 0) append('-')
            append('₹')
            append(groupIndian((magnitude / 100UL).toString()))
            if (fraction != 0UL) append('.').append(fraction.toString().padStart(2, '0'))
        }
    }

    /** The amount as you would type it: "1234.5" becomes "1234.50", whole rupees have no point. */
    fun toInput(): String {
        val rupees = paise / 100
        val fraction = paise % 100
        return if (fraction == 0L) "$rupees" else "$rupees.${fraction.toString().padStart(2, '0')}"
    }

    companion object {
        val ZERO = Money(0)

        /** Up to ₹10 crore in one entry; anything bigger is almost certainly a typing slip. */
        val MAX_ENTRY = Money(10_00_00_000_00)

        private val INPUT = Regex("""(\d{1,10})(?:\.(\d{0,2}))?""")

        /**
         * Reads a typed amount such as "250", "49.5", "1,23,456.78" or "₹ 99". Commas, spaces and
         * the rupee sign are ignored. Returns null for anything else, including more than two
         * digits after the point, zero, negatives and amounts above [MAX_ENTRY].
         */
        fun parse(text: String): Money? {
            val cleaned = text.filterNot { it == ',' || it == ' ' || it == '₹' }
            val match = INPUT.matchEntire(cleaned) ?: return null
            val rupees = match.groupValues[1].toLong()
            val fraction = match.groupValues[2].padEnd(2, '0').ifEmpty { "00" }.toLong()
            val money = Money(rupees * 100 + fraction)
            return money.takeIf { it.paise > 0 && it <= MAX_ENTRY }
        }
    }
}

/** The last three digits form one group; every group before them has two. */
private fun groupIndian(digits: String): String {
    if (digits.length <= 3) return digits
    val head = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "$head,${digits.takeLast(3)}"
}
