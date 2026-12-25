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

private const val LOAN_PAISE =
    "(SELECT COALESCE(SUM(CASE WHEN isSpending THEN 0 ELSE debts.amountPaise END), 0) FROM debts WHERE debts.transactionId = transactions.id)"

/** Payments with what is lent or borrowed in them. Reading both at once keeps every total right everywhere. */
private const val PAYMENTS =
    "SELECT *, $LOAN_PAISE AS loanPaise, (SELECT GROUP_CONCAT(name, ', ') FROM people WHERE id IN " +
        "(SELECT personId FROM debts WHERE debts.transactionId = transactions.id)) AS loanPeople FROM transactions"

private const val UNSORTED = "categoryId IS NULL AND isTransfer = 0 AND isIgnored = 0 AND transactions.amountPaise > $LOAN_PAISE"

/** Payments marked with a person. */
private const val MARKED = "SELECT transactionId FROM debts WHERE transactionId IS NOT NULL"

@Dao
interface TransactionDao {
    /** Newest first. [endMillis] is excluded, so a month never overlaps the next one. */
    @Query(
        "$PAYMENTS WHERE occurredAtMillis >= :startMillis AND occurredAtMillis < :endMillis " +
            "ORDER BY occurredAtMillis DESC, id DESC",
    )
    fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<PaymentRow>>

    /** Every entry ever saved to one account, newest first (for the cash balance). */
    @Query("$PAYMENTS WHERE accountId = :accountId ORDER BY occurredAtMillis DESC, id DESC")
    fun observeForAccount(accountId: Long): Flow<List<PaymentRow>>

    @Query("$PAYMENTS WHERE id = :id")
    suspend fun get(id: Long): PaymentRow?

    /** A one-off read of every entry in a time range (used to spot doubles before adding SMS entries). */
    @Query("$PAYMENTS WHERE occurredAtMillis >= :startMillis AND occurredAtMillis < :endMillis")
    suspend fun between(startMillis: Long, endMillis: Long): List<PaymentRow>

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>): List<Long>

    /** Returns the number of rows changed: 0 means the transaction no longer exists. */
    @Update
    suspend fun update(transaction: TransactionEntity): Int

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long): Int

    /** Entries still waiting for a category, newest first. Transfers, ignored entries and money only lent need none. */
    @Query(
        "$PAYMENTS WHERE $UNSORTED " +
            "ORDER BY occurredAtMillis DESC, id DESC",
    )
    fun observeUnsorted(): Flow<List<PaymentRow>>

    @Query("$PAYMENTS WHERE $UNSORTED")
    suspend fun unsorted(): List<PaymentRow>

    @Query("$PAYMENTS WHERE categoryId = :categoryId AND isTransfer = 0")
    suspend fun inCategory(categoryId: Long): List<PaymentRow>

    @Query("$PAYMENTS WHERE isTransfer = 1")
    suspend fun transfers(): List<PaymentRow>

    /** A payment marked with a person can't become a transfer: it isn't your own money moving. */
    @Query(
        "UPDATE transactions SET categoryId = :categoryId, isTransfer = :isTransfer WHERE id = :id " +
            "AND (:isTransfer = 0 OR id NOT IN ($MARKED))",
    )
    suspend fun setPlace(id: Long, categoryId: Long?, isTransfer: Boolean): Int

    /**
     * One UPI number leaving one of your accounts and arriving in another, for the same amount, is
     * your own money moving. Entries you gave a category are left as you put them.
     */
    @Query(
        "UPDATE transactions SET isTransfer = 1 WHERE isTransfer = 0 AND categoryId IS NULL " +
            "AND id NOT IN ($MARKED) AND upiReference IS NOT NULL AND EXISTS (SELECT 1 FROM transactions AS other " +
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

@Dao
interface LendingDao {
    @Query(
        "SELECT people.id, name, note, COALESCE(hidden, 0) AS hidden, remindOnDay, COALESCE(reminded, 0) AS reminded " +
            "FROM people LEFT JOIN person_settings ON personId = people.id ORDER BY name COLLATE NOCASE, people.id",
    )
    fun observePeople(): Flow<List<PersonRow>>

    /** A payment you ignored changes no balance. */
    @Query(
        "SELECT debts.id, personId, debts.kind, transactionId, debts.amountPaise, " +
            "COALESCE(payment.direction, debts.direction) AS direction, " +
            "COALESCE(payment.occurredAtMillis, debts.atMillis) AS atMillis, isSpending, " +
            "COALESCE(debts.note, payment.merchant, payment.note) AS note " +
            "FROM debts LEFT JOIN transactions AS payment ON payment.id = debts.transactionId " +
            "WHERE payment.id IS NULL OR payment.isIgnored = 0 ORDER BY atMillis DESC, debts.id DESC",
    )
    fun observeDebts(): Flow<List<DebtRow>>

    @Query("SELECT * FROM person_payees")
    fun observePayees(): Flow<List<PersonPayeeEntity>>

    @Query("SELECT transactionId FROM loan_rejections")
    fun observeRejections(): Flow<List<Long>>

    @Insert
    suspend fun insertPerson(person: PersonEntity): Long

    @Query("UPDATE people SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun deletePerson(id: Long)

    @Query("DELETE FROM person_settings WHERE personId = :id")
    suspend fun deleteSettings(id: Long)

    @Query("DELETE FROM person_payees WHERE personId = :id")
    suspend fun deletePayees(id: Long)

    @Query("SELECT * FROM person_settings WHERE personId = :id")
    suspend fun settings(id: Long): PersonSettingsEntity?

    @Upsert
    suspend fun putSettings(settings: PersonSettingsEntity)

    @Query("SELECT COUNT(*) FROM debts WHERE personId = :id")
    suspend fun debtCount(id: Long): Int

    @Query("SELECT * FROM debts WHERE transactionId = :transactionId ORDER BY id")
    suspend fun debtsOf(transactionId: Long): List<DebtEntity>

    @Insert
    suspend fun insertDebts(debts: List<DebtEntity>)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun deleteDebt(id: Long)

    @Query("DELETE FROM debts WHERE transactionId = :transactionId")
    suspend fun deleteDebtsOf(transactionId: Long)

    @Upsert
    suspend fun putPayee(payee: PersonPayeeEntity)

    @Query("DELETE FROM person_payees WHERE payeeKey = :payeeKey AND personId = :personId")
    suspend fun deletePayee(payeeKey: String, personId: Long)

    /** The names on the payments marked with a person. */
    @Query("SELECT merchant FROM transactions WHERE merchant IS NOT NULL AND id IN (SELECT transactionId FROM debts WHERE personId = :personId)")
    suspend fun namesPaid(personId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun reject(rejection: LoanRejectionEntity)

    @Query("DELETE FROM loan_rejections WHERE transactionId = :transactionId")
    suspend fun deleteRejection(transactionId: Long)
}
