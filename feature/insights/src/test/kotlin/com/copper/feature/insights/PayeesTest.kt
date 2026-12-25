package com.copper.feature.insights

import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Who was paid the most. The names are made up. */
class PayeesTest {

    private fun payment(
        rupees: Long,
        payee: String?,
        day: Int = 1,
        category: DefaultCategory? = DefaultCategory.FOOD,
        direction: Direction = Direction.DEBIT,
        transfer: Boolean = false,
        ignored: Boolean = false,
    ) = Transaction(
        amount = Money(rupees * 100),
        direction = direction,
        accountId = DefaultAccount.KOTAK.id,
        categoryId = category?.id,
        occurredAt = Instant.parse("2026-12-%02dT06:30:00Z".format(day)),
        merchant = payee,
        isTransfer = transfer,
        isIgnored = ignored,
    )

    @Test
    fun `spellings of one name are added together under the newest one, largest first`() {
        val payees = listOf(
            payment(100, "RAMESH  Kirana", day = 1),
            payment(250, "Swiggy", day = 2),
            payment(200, " Ramesh Kirana ", day = 3),
        ).spendingByPayee()
        assertEquals(listOf("Ramesh Kirana", "Swiggy"), payees.map { it.name })
        assertEquals(listOf(Money(300_00), Money(250_00)), payees.map { it.spent })
        assertEquals(listOf(2, 1), payees.map { it.payments })
    }

    @Test
    fun `payments without a name, money received, own transfers and ignored entries are left out`() {
        val payees = listOf(
            payment(10, null),
            payment(20, "  "),
            payment(30, "Asha", direction = Direction.CREDIT),
            payment(40, "Asha", transfer = true),
            payment(50, "Asha", ignored = true),
        ).spendingByPayee()
        assertTrue(payees.isEmpty())
    }

    @Test
    fun `a payee shows the category most of its money went to`() {
        val payee = listOf(
            payment(10, "Amazon", category = null),
            payment(500, "Amazon", category = DefaultCategory.SHOPPING),
            payment(90, "Amazon", category = DefaultCategory.GROCERIES),
        ).spendingByPayee().single()
        assertEquals(DefaultCategory.SHOPPING.id, payee.categoryId)
    }

    @Test
    fun `tapping a payee lists its payments, adding up to its total`() {
        val items = listOf(
            payment(100, "RAMESH  Kirana"),
            payment(200, "Ramesh Kirana", category = null),
            payment(70, "Ramesh Kirana", direction = Direction.CREDIT),
            payment(250, "Swiggy"),
        )
        val payee = items.spendingByPayee().first { it.key == "ramesh kirana" }
        val listed = items.spentOn(ChosenPayee(payee.key, payee.name))
        assertEquals(items.take(2), listed)
        assertEquals(payee.spent.paise, listed.sumOf { it.amount.paise })
    }
}
