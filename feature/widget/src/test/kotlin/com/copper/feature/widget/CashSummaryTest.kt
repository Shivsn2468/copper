package com.copper.feature.widget

import com.copper.core.model.Category
import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CashSummaryTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 21)
    private val categories = DefaultCategory.entries.map { it.toCategory() }
    private val cash = DefaultAccount.CASH.id

    private fun entry(
        rupees: Long,
        at: String,
        category: DefaultCategory? = DefaultCategory.FOOD,
        account: Long = cash,
        direction: Direction = Direction.DEBIT,
        isTransfer: Boolean = false,
        isIgnored: Boolean = false,
    ) = Transaction(
        amount = Money(rupees * 100),
        direction = direction,
        accountId = account,
        categoryId = category?.id,
        occurredAt = Instant.parse(at),
        isTransfer = isTransfer,
        isIgnored = isIgnored,
    )

    private fun summarise(vararg entries: Transaction, active: List<Category> = categories) =
        CashSummaries.summarise(entries.toList(), active, today, ist, cash)

    @Test
    fun `today counts only cash spending from today, in the phone's time zone`() {
        val summary = summarise(
            entry(50, "2026-12-20T18:30:00Z"), // 21 Dec, 00:00 IST: counts
            entry(70, "2026-12-21T12:00:00Z"), // counts
            entry(999, "2026-12-20T18:29:59Z"), // 20 Dec, 23:59:59 IST: yesterday
            entry(999, "2026-12-21T12:00:00Z", account = DefaultAccount.KOTAK.id), // not cash
            entry(999, "2026-12-21T12:00:00Z", direction = Direction.CREDIT, category = DefaultCategory.REFUND),
            entry(999, "2026-12-21T12:00:00Z", isTransfer = true),
            entry(999, "2026-12-21T12:00:00Z", isIgnored = true),
        )
        assertEquals(Money(120_00), summary.spentToday)
    }

    @Test
    fun `nothing spent today is zero`() {
        assertEquals(Money.ZERO, summarise().spentToday)
    }

    @Test
    fun `with no history the buttons are the four starters`() {
        assertEquals(
            listOf(DefaultCategory.FOOD, DefaultCategory.GROCERIES, DefaultCategory.TRANSPORT, DefaultCategory.SHOPPING),
            summarise().chips.map { it.default },
        )
    }

    @Test
    fun `most used cash categories come first, then starters fill the gaps`() {
        val summary = summarise(
            entry(10, "2026-12-01T05:00:00Z", DefaultCategory.HEALTH),
            entry(10, "2026-12-02T05:00:00Z", DefaultCategory.HEALTH),
            entry(10, "2026-12-03T05:00:00Z", DefaultCategory.FUEL),
            entry(10, "2026-12-04T05:00:00Z", DefaultCategory.GIFTS), // same count as Fuel, used later
            entry(10, "2026-12-04T05:00:00Z", DefaultCategory.RENT, account = DefaultAccount.KOTAK.id), // not cash
            entry(10, "2026-12-04T05:00:00Z", category = null), // unsorted: no button
        )
        assertEquals(
            listOf(DefaultCategory.HEALTH, DefaultCategory.GIFTS, DefaultCategory.FUEL, DefaultCategory.FOOD),
            summary.chips.map { it.default },
        )
    }

    @Test
    fun `how often matters, not how much`() {
        val summary = summarise(
            entry(5000, "2026-12-01T05:00:00Z", DefaultCategory.SHOPPING),
            entry(20, "2026-12-02T05:00:00Z", DefaultCategory.TRANSPORT),
            entry(20, "2026-12-03T05:00:00Z", DefaultCategory.TRANSPORT),
        )
        assertEquals(DefaultCategory.TRANSPORT, summary.chips.first().default)
    }

    @Test
    fun `archived starters are skipped and the next spending categories fill in`() {
        val active = categories.filterNot {
            it.default == DefaultCategory.FOOD || it.default == DefaultCategory.GROCERIES
        }
        assertEquals(
            listOf(DefaultCategory.TRANSPORT, DefaultCategory.SHOPPING, DefaultCategory.FUEL, DefaultCategory.BILLS),
            summarise(active = active).chips.map { it.default },
        )
    }

    @Test
    fun `the look-back covers 60 days including today`() {
        assertEquals(Instant.parse("2026-10-22T18:30:00Z"), CashSummaries.lookbackStart(today, ist))
        assertEquals(Instant.parse("2026-12-21T18:30:00Z"), CashSummaries.endOfDay(today, ist))
    }
}
