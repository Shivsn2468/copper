package com.copper.feature.bills

import com.copper.core.model.Bill
import com.copper.core.model.Money
import com.copper.core.model.Repeats
import java.time.LocalDate
import java.time.YearMonth

/** What is typed on the add/edit screen, checked when you save. Plain logic, tested. */
internal data class BillForm(
    val name: String = "",
    val amount: String = "",
    val amountChanges: Boolean = false,
    val repeats: Repeats = Repeats.MONTHLY,
    val day: String = "",
    /** 1 to 12, for a yearly bill. */
    val month: Int,
    val remindDays: Int = Bill.DEFAULT_REMIND_DAYS,
    val categoryId: Long? = null,
    val payee: String? = null,
) {
    val nameError: Boolean get() = name.isBlank()

    /** An empty amount is fine for a bill that changes; a wrong one never is. */
    val amountError: Boolean get() = Money.parse(amount) == null && !(amountChanges && amount.isBlank())
    val dayError: Boolean get() = dueDay == null

    private val dueDay: Int? get() = day.trim().toIntOrNull()?.takeIf { it in 1..31 }

    /** Null while something is missing or wrong. [BillKeeper.save] works out the first month. */
    fun toBill(id: Long, today: LocalDate): Bill? {
        if (nameError || amountError || dayError) return null
        return Bill(
            id = id,
            name = name.trim(),
            amount = Money.parse(amount),
            amountChanges = amountChanges,
            repeats = repeats,
            from = YearMonth.from(today),
            dueDay = dueDay!!,
            categoryId = categoryId,
            payee = payee,
            remindDays = remindDays,
        )
    }

    companion object {
        fun of(bill: Bill) = BillForm(
            name = bill.name,
            amount = bill.amount?.toInput().orEmpty(),
            amountChanges = bill.amountChanges,
            repeats = bill.repeats,
            day = bill.dueDay.toString(),
            month = bill.from.monthValue,
            remindDays = bill.remindDays,
            categoryId = bill.categoryId,
            payee = bill.payee,
        )
    }
}
