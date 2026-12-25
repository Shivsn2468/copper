package com.copper.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.copper.core.model.AccountKind
import com.copper.core.model.CategoryKind
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Repeats
import com.copper.core.model.RuleOrigin
import com.copper.core.model.RuleType
import com.copper.core.model.TransactionSource

// Room stores enums by name. Renaming an enum constant therefore needs a migration.
// Money is stored as Long paise and time as epoch milliseconds (UTC).

@Entity(tableName = "accounts", indices = [Index(value = ["key"], unique = true)])
data class AccountEntity(
    @PrimaryKey val id: Long,
    val key: String,
    val name: String,
    val kind: AccountKind,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: Long,
    val kind: CategoryKind,
    val defaultKey: DefaultCategory?,
    val customName: String?,
    val archived: Boolean,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index("occurredAtMillis"),
        Index("accountId"),
        Index("categoryId"),
        Index("upiReference"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val amountPaise: Long,
    val direction: Direction,
    val accountId: Long,
    val categoryId: Long?,
    val occurredAtMillis: Long,
    val merchant: String?,
    val note: String?,
    val source: TransactionSource,
    val upiReference: String?,
    val isTransfer: Boolean,
    val isIgnored: Boolean,
)

@Entity(tableName = "rules", indices = [Index("categoryId")])
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val type: RuleType,
    val categoryId: Long,
    val origin: RuleOrigin,
    val pattern: String?,
    val minAmountPaise: Long?,
    val maxAmountPaise: Long?,
    val accountId: Long?,
    val enabled: Boolean,
)

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val note: String?,
)

/** A monthly limit from [fromMonth] on. Category 0 is all spending together. Months are kept as 202612. */
@Entity(tableName = "budgets", primaryKeys = ["categoryId", "fromMonth"])
data class BudgetEntity(
    val categoryId: Long,
    val fromMonth: Int,
    val limitPaise: Long,
    val rollover: Boolean,
)

/** A threshold you were already told about, so each one alerts once per budget per month. */
@Entity(tableName = "budget_alerts", primaryKeys = ["categoryId", "month", "percent"])
data class BudgetAlertEntity(
    val categoryId: Long,
    val month: Int,
    val percent: Int,
)

/** A subscription or bill. [fromMonth] is the first month it is due in, kept as 202612. */
@Entity(tableName = "bills")
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val amountPaise: Long?,
    val amountChanges: Boolean,
    val repeats: Repeats,
    val fromMonth: Int,
    val dueDay: Int,
    val categoryId: Long?,
    val payee: String?,
    val remindDays: Int,
)

/**
 * What happened to a bill in one due month. The amount and payee the bill had before a payment
 * changed them are kept, so undoing a wrong match puts them back.
 */
@Entity(tableName = "bill_months", primaryKeys = ["billId", "month"])
data class BillMonthEntity(
    val billId: Long,
    val month: Int,
    /** Days since 1 January 1970; null while unpaid. */
    val paidOnDay: Long?,
    val transactionId: Long?,
    val reminded: Boolean,
    val amountBeforePaise: Long?,
    val payeeBefore: String?,
)

/** "Not this payment": it is never matched to this bill again. */
@Entity(tableName = "bill_rejections", primaryKeys = ["billId", "transactionId"])
data class BillRejectionEntity(
    val billId: Long,
    val transactionId: Long,
)

/** A name whose repeating payments you don't want suggested. */
@Entity(tableName = "dismissed_repeats")
data class DismissedRepeatEntity(
    @PrimaryKey val payeeKey: String,
    val name: String,
)
