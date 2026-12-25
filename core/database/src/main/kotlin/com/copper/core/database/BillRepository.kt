package com.copper.core.database

import androidx.room.withTransaction
import com.copper.core.model.Bill
import com.copper.core.model.BillMonth
import com.copper.core.model.Transaction
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** Everything Copper knows about your bills. */
data class BillRecords(
    val bills: List<Bill>,
    val months: List<BillMonth>,
    /** Bill id and payment id: "not this payment". */
    val rejected: Set<Pair<Long, Long>>,
    /** Dismissed names: the payee key, and the name to show. */
    val dismissed: Map<String, String>,
)

/** Your subscriptions and bills, and which are paid. It never changes a payment. */
@Singleton
class BillRepository @Inject constructor(private val database: Lazy<CopperDatabase>) {

    private suspend fun <T> change(block: suspend (BillDao) -> T): T =
        withContext(Dispatchers.IO) { database.get().run { withTransaction { block(billDao()) } } }

    fun observe(): Flow<BillRecords> = flow {
        val dao = database.get().billDao()
        emitAll(
            combine(dao.observeAll(), dao.observeMonths(), dao.observeRejections(), dao.observeDismissed()) { bills, months, rejected, dismissed ->
                BillRecords(
                    bills = bills.map { it.toModel() },
                    months = months.map { it.toModel() },
                    rejected = rejected.map { it.billId to it.transactionId }.toSet(),
                    dismissed = dismissed.associate { it.payeeKey to it.name },
                )
            },
        )
    }.flowOn(Dispatchers.IO)

    suspend fun records(): BillRecords = observe().first()

    /** Adds a new bill (id 0) or changes one. Returns its id. */
    suspend fun save(bill: Bill): Long = change { dao ->
        if (bill.id == 0L) return@change dao.insert(bill.toEntity())
        check(dao.update(bill.toEntity()) == 1) { "Bill ${bill.id} no longer exists" }
        bill.id
    }

    /** Removes a bill and its history. The payments themselves stay. */
    suspend fun remove(id: Long) = change { dao ->
        dao.delete(id)
        dao.deleteMonths(id)
        dao.deleteRejections(id)
    }

    /**
     * Marks a bill paid for [month], by [transaction] or, without one, by your word. The bill then
     * expects this payment's amount and name next time, unless a later month is already paid.
     */
    suspend fun markPaid(billId: Long, month: YearMonth, paidOn: LocalDate, transaction: Transaction? = null) = change { dao ->
        val bill = dao.get(billId) ?: return@change
        dao.putMonth(
            BillMonthEntity(
                billId = billId,
                month = month.toStored(),
                paidOnDay = paidOn.toEpochDay(),
                transactionId = transaction?.id,
                reminded = dao.month(billId, month.toStored())?.reminded ?: false,
                amountBeforePaise = bill.amountPaise,
                payeeBefore = bill.payee,
            ),
        )
        if (transaction != null && dao.paidAfter(billId, month.toStored()) == 0) {
            dao.update(bill.copy(amountPaise = transaction.amount.paise, payee = transaction.merchant ?: bill.payee))
        }
    }

    /**
     * Makes [month] unpaid again. If [payment] is given, the bill's amount and name go back to what
     * they were before it, unless you changed them since; with [never], it can't be matched again.
     */
    suspend fun markUnpaid(billId: Long, month: YearMonth, payment: Transaction? = null, never: Boolean = false) = change { dao ->
        val record = dao.month(billId, month.toStored()) ?: return@change
        dao.putMonth(record.copy(paidOnDay = null, transactionId = null, amountBeforePaise = null, payeeBefore = null))
        if (payment == null) return@change
        if (never) dao.reject(BillRejectionEntity(billId, payment.id))
        val bill = dao.get(billId) ?: return@change
        val fromPayment = payment.id == record.transactionId
        val sameAmount = bill.amountPaise == payment.amount.paise && (record.amountBeforePaise != null || bill.amountChanges)
        dao.update(
            bill.copy(
                amountPaise = if (fromPayment && sameAmount) record.amountBeforePaise else bill.amountPaise,
                payee = if (fromPayment && bill.payee == payment.merchant) record.payeeBefore else bill.payee,
            ),
        )
    }

    /** "That isn't this bill" for a payment that was only asked about. */
    suspend fun reject(billId: Long, transactionId: Long) = change { it.reject(BillRejectionEntity(billId, transactionId)) }

    suspend fun dismiss(payeeKey: String, name: String) = change { it.dismiss(DismissedRepeatEntity(payeeKey, name)) }

    suspend fun bringBack(payeeKey: String) = change { it.bringBack(payeeKey) }

    /** Notes that you were reminded of [month], so it happens once. */
    suspend fun markReminded(billId: Long, month: YearMonth) = change { dao ->
        val record = dao.month(billId, month.toStored()) ?: BillMonthEntity(billId, month.toStored(), null, null, false, null, null)
        dao.putMonth(record.copy(reminded = true))
    }
}
