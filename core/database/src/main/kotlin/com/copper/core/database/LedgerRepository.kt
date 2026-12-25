package com.copper.core.database

import androidx.room.withTransaction
import com.copper.core.model.Account
import com.copper.core.model.Category
import com.copper.core.model.CategoryKind
import com.copper.core.model.Debts
import com.copper.core.model.Money
import com.copper.core.model.MonthRange
import com.copper.core.model.OwnTransfers
import com.copper.core.model.Rule
import com.copper.core.model.RuleOrigin
import com.copper.core.model.RuleType
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import com.copper.core.model.categoryKind
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one way features read and change the ledger. Rows become model types here.
 *
 * Opening the database reads its key from the Keystore and disk, so it happens on first use
 * and always on a background thread ([io]), never while a screen is being drawn.
 */
@Singleton
class LedgerRepository internal constructor(
    private val database: Lazy<CopperDatabase>,
    private val io: CoroutineDispatcher,
    private val listeners: Set<LedgerListener> = emptySet(),
) {
    @Inject
    constructor(
        database: Lazy<CopperDatabase>,
        listeners: Set<@JvmSuppressWildcards LedgerListener>,
    ) : this(database, Dispatchers.IO, listeners)

    private fun <T> observe(query: (CopperDatabase) -> Flow<T>): Flow<T> =
        flow { emitAll(query(database.get())) }.flowOn(io)

    private suspend fun <T> run(block: suspend (CopperDatabase) -> T): T =
        withContext(io) { block(database.get()) }

    fun observeAccounts(): Flow<List<Account>> =
        observe { it.accountDao().observeAll() }.map { rows -> rows.map { it.toModel() } }

    fun observeCategories(): Flow<List<Category>> =
        observe { it.categoryDao().observeActive() }.map { rows -> rows.map { it.toModel() } }

    fun observeTransactions(month: MonthRange): Flow<List<Transaction>> =
        observeTransactionsBetween(month.start, month.endExclusive)

    /** Transactions from [start] up to (not including) [endExclusive], newest first. */
    fun observeTransactionsBetween(start: Instant, endExclusive: Instant): Flow<List<Transaction>> =
        observe { it.transactionDao().observeBetween(start.toEpochMilli(), endExclusive.toEpochMilli()) }
            .map { rows -> rows.map { it.toModel() } }

    /** Every entry ever saved to [accountId], newest first. Used for the cash balance. */
    fun observeAccountTransactions(accountId: Long): Flow<List<Transaction>> =
        observe { it.transactionDao().observeForAccount(accountId) }.map { rows -> rows.map { it.toModel() } }

    suspend fun get(id: Long): Transaction? = run { it.transactionDao().get(id)?.toModel() }

    /** Every entry from [start] up to (not including) [endExclusive], read once. */
    suspend fun transactionsBetween(start: Instant, endExclusive: Instant): List<Transaction> =
        run { db -> db.transactionDao().between(start.toEpochMilli(), endExclusive.toEpochMilli()).map { it.toModel() } }

    /**
     * Adds several new entries at once (from bank SMS or a notification), telling listeners once.
     * Returns how many. A new entry that completes a move from Kotak to Jupiter marks both halves as
     * a transfer in the same step (D-094).
     */
    suspend fun addAll(transactions: List<Transaction>): Int {
        if (transactions.isEmpty()) return 0
        require(transactions.all { it.id == 0L }) { "addAll only adds new entries" }
        val ids = run { db ->
            db.withTransaction {
                db.transactionDao().insertAll(transactions.map { it.toEntity() }).also { markOwnTransfers(db, transactions, it.toSet()) }
            }
        }
        notifyChanged()
        return ids.size
    }

    /** Looks only at pairs with one of the [added] entries, so a match you undo stays undone. */
    private suspend fun markOwnTransfers(db: CopperDatabase, added: List<Transaction>, newIds: Set<Long>) {
        val times = added.filter(OwnTransfers::couldMatter).map { it.occurredAt }
        if (times.isEmpty()) return
        val dao = db.transactionDao()
        // Twice the window: a payment near the edge may already belong to a credit just beyond it.
        val reach = OwnTransfers.WINDOW.multipliedBy(2)
        val around = dao.between(times.min().minus(reach).toEpochMilli(), times.max().plus(reach).toEpochMilli() + 1)
        OwnTransfers.match(around.map { it.toModel() }, newIds, db.ruleDao().all().map { it.toModel() }, kinds(db))
            .forEach { dao.place(it, Rule.OWN_TRANSFER) }
    }

    /**
     * Adds a new transaction (id 0) or replaces an existing one. Returns its id. What is marked as lent
     * or split follows a new amount: all lent stays all lent, an equal split stays equal.
     */
    suspend fun save(transaction: Transaction): Long {
        val id = run { db ->
            val dao = db.transactionDao()
            if (transaction.id == 0L) return@run dao.insert(transaction.toEntity())
            db.withTransaction {
                val before = checkNotNull(dao.get(transaction.id)?.transaction) { "Transaction ${transaction.id} no longer exists" }
                val marks = db.lendingDao().debtsOf(transaction.id)
                dao.update(if (marks.isEmpty()) transaction.toEntity() else transaction.toEntity().copy(isTransfer = false))
                if (marks.isNotEmpty()) adjust(db, marks, before, transaction)
            }
            transaction.id
        }
        notifyChanged()
        return id
    }

    private suspend fun adjust(db: CopperDatabase, marks: List<DebtEntity>, before: TransactionEntity, after: Transaction) {
        val sameDirection = before.direction == after.direction
        if (sameDirection && before.amountPaise == after.amount.paise) return
        val amounts = Debts.rescaled(marks.map { Money(it.amountPaise) }, Money(before.amountPaise), after.amount)
        db.lendingDao().deleteDebtsOf(after.id)
        db.lendingDao().insertDebts(
            marks.zip(amounts) { mark, amount ->
                // Money coming in never pays for your share of something.
                mark.copy(amountPaise = amount.paise, direction = after.direction, isSpending = mark.isSpending && sameDirection)
            }.filter { it.amountPaise > 0 },
        )
    }

    /** Deletes only when you ask for it from the app; returns false if it was already gone. */
    suspend fun delete(id: Long): Boolean {
        val deleted = run { db ->
            db.withTransaction {
                // What it did to a balance with someone goes with it.
                db.lendingDao().deleteDebtsOf(id)
                db.lendingDao().deleteRejection(id)
                db.transactionDao().delete(id) == 1
            }
        }
        if (deleted) notifyChanged()
        return deleted
    }

    /** Entries still waiting for a category, newest first. */
    fun observeUnsorted(): Flow<List<Transaction>> =
        observe { it.transactionDao().observeUnsorted() }.map { rows -> rows.map { it.toModel() } }

    /**
     * Sorts every entry still waiting: moves between your own accounts, payees you taught Copper,
     * then well-known shops. Entries you sorted are never touched. Returns how many it sorted.
     */
    suspend fun sortUnsorted(): Int {
        val sorted = run { db -> db.withTransaction { sortUnsorted(db) } }
        if (sorted > 0) notifyChanged()
        return sorted
    }

    /** Puts these entries in [target]: a category id, or [Rule.OWN_TRANSFER] for your own money moving. */
    suspend fun place(ids: List<Long>, target: Long) {
        val changed = run { db -> db.withTransaction { ids.sumOf { db.transactionDao().place(it, target) } } }
        if (changed > 0) notifyChanged()
    }

    /**
     * Remembers that [payee] belongs in [target] (a category id or [Rule.OWN_TRANSFER]), replacing an
     * earlier choice, and sorts the entries still waiting. With [movedFrom], that payee's entries in
     * that place move too: this is how a wrong choice is put right in one go.
     */
    suspend fun rememberPayee(payee: String, target: Long, movedFrom: Long? = null) {
        val key = requireNotNull(Sorting.payeeKey(payee)) { "A payee needs a name" }
        run { db ->
            db.withTransaction {
                val dao = db.transactionDao()
                val kinds = kinds(db)
                val rules = db.ruleDao().all().map { it.toModel() }
                Sorting.replacedBy(target, payee, rules, kinds).forEach { db.ruleDao().delete(it.id) }
                db.ruleDao().insert(
                    Rule(type = RuleType.MERCHANT, categoryId = target, origin = RuleOrigin.LEARNED, pattern = key).toEntity(),
                )
                if (movedFrom != null) {
                    val earlier = if (movedFrom == Rule.OWN_TRANSFER) dao.transfers() else dao.inCategory(movedFrom)
                    earlier.map { it.toModel() }
                        .filter { Sorting.payeeKey(it.merchant) == key }
                        .filter { target == Rule.OWN_TRANSFER || kinds[target] == it.direction.categoryKind }
                        .forEach { dao.place(it.id, target) }
                }
                sortUnsorted(db)
            }
        }
        notifyChanged()
    }

    private suspend fun sortUnsorted(db: CopperDatabase): Int {
        val dao = db.transactionDao()
        val rules = db.ruleDao().all().map { it.toModel() }
        val kinds = kinds(db)
        return dao.markOwnTransfers() + dao.unsorted().sumOf { row ->
            val target = Sorting.choose(row.toModel(), rules, kinds)
            if (target == null) 0 else dao.place(row.transaction.id, target)
        }
    }

    private suspend fun kinds(db: CopperDatabase): Map<Long, CategoryKind> =
        db.categoryDao().active().associate { it.id to it.kind }

    private suspend fun TransactionDao.place(id: Long, target: Long): Int =
        if (target == Rule.OWN_TRANSFER) setPlace(id, null, true) else setPlace(id, target, false)

    /** The entry is already saved; a listener that fails (e.g. a widget) must not undo that. */
    internal suspend fun notifyChanged() {
        for (listener in listeners) {
            try {
                listener.ledgerChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nothing to show you: the listener will catch up on its next change.
            }
        }
    }
}
