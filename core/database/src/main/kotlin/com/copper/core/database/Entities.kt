package com.copper.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.copper.core.model.AccountKind
import com.copper.core.model.CategoryKind
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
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
