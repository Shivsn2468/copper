package com.copper.core.database

import com.copper.core.model.Account
import com.copper.core.model.Bill
import com.copper.core.model.BillMonth
import com.copper.core.model.Budget
import com.copper.core.model.Category
import com.copper.core.model.DebtEntry
import com.copper.core.model.Loan
import com.copper.core.model.Money
import com.copper.core.model.Person
import com.copper.core.model.Rule
import com.copper.core.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

internal fun AccountEntity.toModel() = Account(id = id, key = key, name = name, kind = kind)

internal fun CategoryEntity.toModel() = Category(
    id = id,
    kind = kind,
    default = defaultKey,
    customName = customName,
    archived = archived,
)

internal fun TransactionEntity.toModel() = Transaction(
    id = id,
    amount = Money(amountPaise),
    direction = direction,
    accountId = accountId,
    categoryId = categoryId,
    occurredAt = Instant.ofEpochMilli(occurredAtMillis),
    merchant = merchant,
    note = note,
    source = source,
    upiReference = upiReference,
    isTransfer = isTransfer,
    isIgnored = isIgnored,
)

internal fun PaymentRow.toModel() =
    transaction.toModel().copy(loan = loanPeople?.let { Loan(Money(loanPaise), it) })

/** Time is kept to the millisecond; anything finer is dropped. [Transaction.loan] has its own table. */
internal fun Transaction.toEntity() = TransactionEntity(
    id = id,
    amountPaise = amount.paise,
    direction = direction,
    accountId = accountId,
    categoryId = categoryId,
    occurredAtMillis = occurredAt.toEpochMilli(),
    merchant = merchant,
    note = note,
    source = source,
    upiReference = upiReference,
    isTransfer = isTransfer,
    isIgnored = isIgnored,
)

internal fun RuleEntity.toModel() = Rule(
    id = id,
    type = type,
    categoryId = categoryId,
    origin = origin,
    pattern = pattern,
    minAmount = minAmountPaise?.let(::Money),
    maxAmount = maxAmountPaise?.let(::Money),
    accountId = accountId,
    enabled = enabled,
)

internal fun Rule.toEntity() = RuleEntity(
    id = id,
    type = type,
    categoryId = categoryId,
    origin = origin,
    pattern = pattern,
    minAmountPaise = minAmount?.paise,
    maxAmountPaise = maxAmount?.paise,
    accountId = accountId,
    enabled = enabled,
)

/** December 2026 is kept as 202612: easy to read, and it sorts in the right order. */
internal fun YearMonth.toStored(): Int = year * 100 + monthValue

internal fun Int.toYearMonth(): YearMonth = YearMonth.of(this / 100, this % 100)

internal fun BudgetEntity.toModel() = Budget(
    categoryId = categoryId,
    from = fromMonth.toYearMonth(),
    limit = Money(limitPaise),
    rollover = rollover,
)

internal fun Budget.toEntity() = BudgetEntity(
    categoryId = categoryId,
    fromMonth = from.toStored(),
    limitPaise = limit.paise,
    rollover = rollover,
)

internal fun BillEntity.toModel() = Bill(
    id = id,
    name = name,
    amount = amountPaise?.let(::Money),
    amountChanges = amountChanges,
    repeats = repeats,
    from = fromMonth.toYearMonth(),
    dueDay = dueDay,
    categoryId = categoryId,
    payee = payee,
    remindDays = remindDays,
)

internal fun Bill.toEntity() = BillEntity(
    id = id,
    name = name,
    amountPaise = amount?.paise,
    amountChanges = amountChanges,
    repeats = repeats,
    fromMonth = from.toStored(),
    dueDay = dueDay,
    categoryId = categoryId,
    payee = payee,
    remindDays = remindDays,
)

internal fun BillMonthEntity.toModel() = BillMonth(
    billId = billId,
    month = month.toYearMonth(),
    paidOn = paidOnDay?.let(LocalDate::ofEpochDay),
    transactionId = transactionId,
    reminded = reminded,
)

internal fun PersonRow.toModel() = Person(
    id = id,
    name = name,
    note = note,
    hidden = hidden,
    remindOn = remindOnDay?.let(LocalDate::ofEpochDay),
    reminded = reminded,
)

internal fun DebtRow.toModel() = DebtEntry(
    id = id,
    personId = personId,
    kind = kind,
    amount = Money(amountPaise),
    direction = direction,
    at = Instant.ofEpochMilli(atMillis),
    transactionId = transactionId,
    isSpending = isSpending,
    note = note,
)
