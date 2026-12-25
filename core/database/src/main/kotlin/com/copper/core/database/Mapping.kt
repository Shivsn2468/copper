package com.copper.core.database

import com.copper.core.model.Account
import com.copper.core.model.Budget
import com.copper.core.model.Category
import com.copper.core.model.Money
import com.copper.core.model.Rule
import com.copper.core.model.Transaction
import java.time.Instant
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

/** Time is kept to the millisecond; anything finer is dropped. */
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

internal fun BudgetEntity.toModel() = Budget(
    categoryId = categoryId,
    from = YearMonth.of(fromMonth / 100, fromMonth % 100),
    limit = Money(limitPaise),
    rollover = rollover,
)

internal fun Budget.toEntity() = BudgetEntity(
    categoryId = categoryId,
    fromMonth = from.toStored(),
    limitPaise = limit.paise,
    rollover = rollover,
)
