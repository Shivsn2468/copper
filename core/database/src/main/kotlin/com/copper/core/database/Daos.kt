package com.copper.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id")
    fun observeAll(): Flow<List<AccountEntity>>
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE archived = 0 ORDER BY kind, id")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE archived = 0")
    suspend fun active(): List<CategoryEntity>
}

@Dao
interface TransactionDao {
    /** Newest first. [endMillis] is excluded, so a month never overlaps the next one. */
    @Query(
        "SELECT * FROM transactions WHERE occurredAtMillis >= :startMillis AND occurredAtMillis < :endMillis " +
            "ORDER BY occurredAtMillis DESC, id DESC",
    )
    fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>>

    /** Every entry ever saved to one account, newest first (for the cash balance). */
    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY occurredAtMillis DESC, id DESC")
    fun observeForAccount(accountId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): TransactionEntity?

    /** A one-off read of every entry in a time range (used to spot doubles before adding SMS entries). */
    @Query("SELECT * FROM transactions WHERE occurredAtMillis >= :startMillis AND occurredAtMillis < :endMillis")
    suspend fun between(startMillis: Long, endMillis: Long): List<TransactionEntity>

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>): List<Long>

    /** Returns the number of rows changed: 0 means the transaction no longer exists. */
    @Update
    suspend fun update(transaction: TransactionEntity): Int

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long): Int

    /** Entries still waiting for a category, newest first. Transfers and ignored entries need none. */
    @Query(
        "SELECT * FROM transactions WHERE categoryId IS NULL AND isTransfer = 0 AND isIgnored = 0 " +
            "ORDER BY occurredAtMillis DESC, id DESC",
    )
    fun observeUnsorted(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE categoryId IS NULL AND isTransfer = 0 AND isIgnored = 0")
    suspend fun unsorted(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE categoryId = :categoryId AND isTransfer = 0")
    suspend fun inCategory(categoryId: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE isTransfer = 1")
    suspend fun transfers(): List<TransactionEntity>

    @Query("UPDATE transactions SET categoryId = :categoryId, isTransfer = :isTransfer WHERE id = :id")
    suspend fun setPlace(id: Long, categoryId: Long?, isTransfer: Boolean): Int

    /**
     * One UPI number leaving one of your accounts and arriving in another, for the same amount, is
     * your own money moving. Entries you gave a category are left as you put them.
     */
    @Query(
        "UPDATE transactions SET isTransfer = 1 WHERE isTransfer = 0 AND categoryId IS NULL " +
            "AND upiReference IS NOT NULL AND EXISTS (SELECT 1 FROM transactions AS other " +
            "WHERE other.upiReference = transactions.upiReference AND other.accountId != transactions.accountId " +
            "AND other.direction != transactions.direction AND other.amountPaise = transactions.amountPaise)",
    )
    suspend fun markOwnTransfers(): Int
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules")
    suspend fun all(): List<RuleEntity>

    @Insert
    suspend fun insert(rule: RuleEntity): Long

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun delete(id: Long): Int
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY categoryId, fromMonth")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY categoryId, fromMonth")
    suspend fun all(): List<BudgetEntity>

    @Upsert
    suspend fun put(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun delete(categoryId: Long)

    /** Returns -1 when this alert was already there. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addAlert(alert: BudgetAlertEntity): Long

    @Query("DELETE FROM budget_alerts WHERE categoryId = :categoryId")
    suspend fun deleteAlerts(categoryId: Long)
}

@Dao
interface BillDao {
    @Query("SELECT * FROM bills ORDER BY id")
    fun observeAll(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bill_months")
    fun observeMonths(): Flow<List<BillMonthEntity>>

    @Query("SELECT * FROM bill_rejections")
    fun observeRejections(): Flow<List<BillRejectionEntity>>

    @Query("SELECT * FROM dismissed_repeats ORDER BY name")
    fun observeDismissed(): Flow<List<DismissedRepeatEntity>>

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun get(id: Long): BillEntity?

    @Insert
    suspend fun insert(bill: BillEntity): Long

    /** Returns the number of rows changed: 0 means the bill no longer exists. */
    @Update
    suspend fun update(bill: BillEntity): Int

    @Query("SELECT * FROM bill_months WHERE billId = :billId AND month = :month")
    suspend fun month(billId: Long, month: Int): BillMonthEntity?

    @Query("SELECT COUNT(*) FROM bill_months WHERE billId = :billId AND month > :month AND paidOnDay IS NOT NULL")
    suspend fun paidAfter(billId: Long, month: Int): Int

    @Upsert
    suspend fun putMonth(month: BillMonthEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun reject(rejection: BillRejectionEntity)

    @Upsert
    suspend fun dismiss(repeat: DismissedRepeatEntity)

    @Query("DELETE FROM dismissed_repeats WHERE payeeKey = :payeeKey")
    suspend fun bringBack(payeeKey: String)

    @Query("DELETE FROM bills WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM bill_months WHERE billId = :billId")
    suspend fun deleteMonths(billId: Long)

    @Query("DELETE FROM bill_rejections WHERE billId = :billId")
    suspend fun deleteRejections(billId: Long)
}
