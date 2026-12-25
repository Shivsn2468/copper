package com.copper.core.database

import androidx.room.withTransaction
import com.copper.core.model.DebtEntry
import com.copper.core.model.DebtKind
import com.copper.core.model.Debts
import com.copper.core.model.Direction
import com.copper.core.model.KnownShops
import com.copper.core.model.LoanPart
import com.copper.core.model.Money
import com.copper.core.model.Person
import com.copper.core.model.RepaymentQuestion
import com.copper.core.model.Rule
import com.copper.core.model.RuleType
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Everything Copper knows about lending and borrowing. */
data class LendingRecords(
    /** By name, hidden ones included. */
    val people: List<Person>,
    /** Newest first. */
    val entries: List<DebtEntry>,
    /** The names banks use ([Sorting.payeeKey]) and whom they mean. */
    val links: Map<String, Long>,
    /** Payments you said were not repayments. */
    val rejected: Set<Long>,
) {
    fun entriesOf(personId: Long): List<DebtEntry> = entries.filter { it.personId == personId }

    fun balanceOf(personId: Long): Money = Debts.balance(entriesOf(personId))

    /** What everyone together owes you, and what you owe: two sums, never set off against each other. */
    fun totals(): Pair<Money, Money> {
        val balances = people.map { balanceOf(it.id).paise }
        return Money(balances.filter { it > 0 }.sum()) to Money(-balances.filter { it < 0 }.sum())
    }
}

/**
 * People and what is lent, borrowed or split with them. A mark is kept beside the payment, not in it,
 * so taking it off leaves the payment as it was.
 */
@Singleton
class LendingRepository @Inject constructor(
    private val database: Lazy<CopperDatabase>,
    /** Totals change with every mark, so whatever follows the ledger is told. */
    private val ledger: LedgerRepository,
) {
    private suspend fun <T> change(block: suspend (CopperDatabase) -> T): T =
        withContext(Dispatchers.IO) { database.get().run { withTransaction { block(this) } } }

    fun observe(): Flow<LendingRecords> = flow {
        val dao = database.get().lendingDao()
        emitAll(
            combine(dao.observePeople(), dao.observeDebts(), dao.observePayees(), dao.observeRejections()) { people, debts, payees, rejected ->
                LendingRecords(
                    people = people.map { it.toModel() },
                    entries = debts.map { it.toModel() },
                    links = payees.associate { it.payeeKey to it.personId },
                    rejected = rejected.toSet(),
                )
            },
        )
    }.flowOn(Dispatchers.IO)

    suspend fun records(): LendingRecords = observe().first()

    /** Payments that look like someone settling up, newest first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeQuestions(): Flow<List<RepaymentQuestion>> = observe().flatMapLatest { records ->
        val since = records.people.mapNotNull { Debts.openSince(records.entriesOf(it.id)) }.minOrNull()
            ?: return@flatMapLatest flowOf(emptyList())
        ledger.observeTransactionsBetween(since, Instant.ofEpochMilli(Long.MAX_VALUE)).map { payments ->
            Debts.questions(records.people, records.entries, records.links, records.rejected, payments)
        }
    }.flowOn(Dispatchers.Default)

    suspend fun addPerson(name: String): Long = change { it.lendingDao().insertPerson(PersonEntity(0, name.trim(), null)) }

    suspend fun rename(personId: Long, name: String) {
        require(name.isNotBlank()) { "Name must not be blank" }
        change { it.lendingDao().rename(personId, name.trim()) }
    }

    /** Removes someone with no history. With history they are only hidden, because older totals depend on it. */
    suspend fun removePerson(personId: Long) = change { db ->
        val dao = db.lendingDao()
        if (dao.debtCount(personId) > 0) {
            dao.putSettings(PersonSettingsEntity(personId, hidden = true, remindOnDay = null, reminded = false))
        } else {
            dao.deletePerson(personId)
            dao.deleteSettings(personId)
            dao.deletePayees(personId)
        }
    }

    suspend fun bringBack(personId: Long) = change { db ->
        db.lendingDao().settings(personId)?.let { db.lendingDao().putSettings(it.copy(hidden = false)) }
        Unit
    }

    /** Sets the day of the reminder, or with null takes it away. */
    suspend fun setReminder(personId: Long, on: LocalDate?) = change { db ->
        val hidden = db.lendingDao().settings(personId)?.hidden ?: false
        db.lendingDao().putSettings(PersonSettingsEntity(personId, hidden, on?.toEpochDay(), reminded = false))
    }

    suspend fun markReminded(personId: Long) = change { db ->
        db.lendingDao().settings(personId)?.let { db.lendingDao().putSettings(it.copy(reminded = true)) }
        Unit
    }

    /**
     * Marks a payment as lent, borrowed, paid back or split: [parts] replace what was marked before.
     * What is left of the payment counts as before. No parts takes the mark off.
     */
    suspend fun mark(transactionId: Long, parts: List<LoanPart>) {
        change { db ->
            val payment = checkNotNull(db.transactionDao().get(transactionId)?.transaction) { "Transaction $transactionId no longer exists" }
            mark(db, payment, parts)
        }
        ledger.notifyChanged()
    }

    /** Adds a new payment, such as cash handed over, together with its mark. Returns its id. */
    suspend fun addMarked(transaction: Transaction, parts: List<LoanPart>): Long {
        require(transaction.id == 0L && parts.isNotEmpty()) { "A new payment with a mark is expected" }
        val id = change { db ->
            val entity = transaction.toEntity()
            db.transactionDao().insert(entity).also { mark(db, entity.copy(id = it), parts) }
        }
        ledger.notifyChanged()
        return id
    }

    private suspend fun mark(db: CopperDatabase, payment: TransactionEntity, parts: List<LoanPart>) {
        require(parts.all { it.amount > Money.ZERO }) { "Every part must be more than zero" }
        require(parts.sumOf { it.amount.paise } <= payment.amountPaise) { "The parts are more than the payment" }
        val dao = db.lendingDao()
        val before = dao.debtsOf(payment.id)
        val wasTransfer = before.firstOrNull()?.wasTransfer ?: payment.isTransfer
        dao.deleteDebtsOf(payment.id)
        dao.insertDebts(
            parts.map {
                DebtEntity(
                    id = 0,
                    personId = it.personId,
                    kind = DebtKind.PAYMENT,
                    transactionId = payment.id,
                    amountPaise = it.amount.paise,
                    direction = payment.direction,
                    atMillis = payment.occurredAtMillis,
                    isSpending = it.isSpending,
                    note = null,
                    wasTransfer = wasTransfer,
                )
            },
        )
        // While it is marked it isn't your own money moving; without the mark it is what it was.
        val isTransfer = parts.isEmpty() && wasTransfer && payment.categoryId == null
        if (payment.isTransfer != isTransfer) db.transactionDao().update(payment.copy(isTransfer = isTransfer))
        if (parts.isNotEmpty()) dao.deleteRejection(payment.id)
        learnName(dao, payment, before.map { it.personId }.toSet(), parts)
    }

    /**
     * A payment that is all one person's, or money from one person, tells which name the bank uses for
     * them. A split bill doesn't: that name is the restaurant's.
     */
    private suspend fun learnName(dao: LendingDao, payment: TransactionEntity, before: Set<Long>, parts: List<LoanPart>) {
        val key = Sorting.payeeKey(payment.merchant) ?: return
        val person = parts.map { it.personId }.distinct().singleOrNull()
        for (id in before) {
            if (id != person && dao.namesPaid(id).none { Sorting.payeeKey(it) == key }) dao.deletePayee(key, id)
        }
        val isTheirs = payment.direction == Direction.CREDIT || parts.sumOf { it.amount.paise } == payment.amountPaise
        if (person != null && isTheirs && KnownShops.categoryOf(key) == null) dao.putPayee(PersonPayeeEntity(key, person))
    }

    /** They paid for something and [amount] of it was yours. It is counted when you pay them back. */
    suspend fun addShare(personId: Long, amount: Money, note: String?, at: Instant) =
        addWithoutPayment(personId, DebtKind.THEY_PAID, amount, Direction.CREDIT, note, at)

    /** Calls it settled although no money moved. Does nothing if nobody owes anything. */
    suspend fun clear(personId: Long, at: Instant) {
        val balance = records().balanceOf(personId)
        when {
            balance > Money.ZERO -> addWithoutPayment(personId, DebtKind.CLEARED, balance, Direction.CREDIT, null, at)
            balance < Money.ZERO -> addWithoutPayment(personId, DebtKind.CLEARED, Money.ZERO - balance, Direction.DEBIT, null, at)
        }
    }

    private suspend fun addWithoutPayment(personId: Long, kind: DebtKind, amount: Money, direction: Direction, note: String?, at: Instant) {
        require(amount > Money.ZERO) { "Amount must be more than zero" }
        change {
            it.lendingDao().insertDebts(
                listOf(DebtEntity(0, personId, kind, null, amount.paise, direction, at.toEpochMilli(), false, note?.trim()?.ifEmpty { null }, false)),
            )
        }
    }

    /** Removes an entry that isn't part of a payment. A payment's mark is taken off with [mark]. */
    suspend fun remove(entry: DebtEntry) {
        require(entry.kind != DebtKind.PAYMENT) { "Take the mark off the payment instead" }
        change { it.lendingDao().deleteDebt(entry.id) }
    }

    /** "Not a repayment": this payment isn't asked about again. */
    suspend fun reject(transactionId: Long) = change { it.lendingDao().reject(LoanRejectionEntity(transactionId)) }

    /** Whether you told Copper that this name is your own account (D-074). */
    suspend fun isOwnAccount(payee: String?): Boolean = change { db -> ownAccountRules(db, payee).isNotEmpty() }

    /** From now on, payments with this name are no longer taken for your own money moving. Earlier ones stay. */
    suspend fun forgetOwnAccount(payee: String) = change { db -> ownAccountRules(db, payee).forEach { db.ruleDao().delete(it.id) } }

    private suspend fun ownAccountRules(db: CopperDatabase, payee: String?): List<RuleEntity> {
        val key = Sorting.payeeKey(payee) ?: return emptyList()
        return db.ruleDao().all().filter {
            it.type == RuleType.MERCHANT && it.categoryId == Rule.OWN_TRANSFER && Sorting.payeeKey(it.pattern) == key
        }
    }
}
