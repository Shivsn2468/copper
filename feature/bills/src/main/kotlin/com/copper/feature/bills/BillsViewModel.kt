package com.copper.feature.bills

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.BillRepository
import com.copper.core.database.LedgerRepository
import com.copper.core.model.Bill
import com.copper.core.model.BillStatus
import com.copper.core.model.Category
import com.copper.core.model.CategoryKind
import com.copper.core.model.Transaction
import com.copper.core.model.status
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** A bill as a screen shows it. */
internal data class BillLine(
    val status: BillStatus,
    /** What paid it, if a payment did. */
    val payment: Transaction?,
    /** Payments to pick from when you mark it as paid. */
    val choices: List<Transaction>,
)

internal data class BillsState(
    val today: LocalDate,
    val zone: ZoneId,
    /** The next one due first. */
    val bills: List<BillLine>,
    val suggestions: List<Suggestion>,
    val questions: List<Match>,
    /** Payee key to name. */
    val dismissed: Map<String, String>,
    val categories: Map<Long, Category>,
)

/** What the last "Check reminders now" did. */
internal sealed interface CheckResult {
    data class Shown(val count: Int) : CheckResult
    data object NotAllowed : CheckResult
}

/** Shared by the list and the editor, which each have their own copy. */
@HiltViewModel
internal class BillsViewModel @Inject constructor(
    bills: BillRepository,
    ledger: LedgerRepository,
    private val keeper: BillKeeper,
    saved: SavedStateHandle,
) : ViewModel() {
    /** The bill open in the editor; [BillsFeature.NEW_BILL] for a new one and on the list. */
    val billId: Long = saved[BillsFeature.ID_ARG] ?: BillsFeature.NEW_BILL

    /** Null until the first read from the database. */
    val state: StateFlow<BillsState?> = combine(
        bills.observe(),
        ledger.observeTransactionsBetween(Instant.EPOCH, Instant.ofEpochMilli(Long.MAX_VALUE)),
        ledger.observeCategories(),
    ) { records, transactions, categories ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val matching = BillMatching(records.bills, records.months, records.rejected, transactions, today, zone)
        val byId = transactions.associateBy { it.id }
        BillsState(
            today = today,
            zone = zone,
            bills = records.bills.map { bill ->
                val status = bill.status(records.months, today)
                BillLine(status, status.record?.transactionId?.let(byId::get), matching.choices(bill).take(MAX_CHOICES))
            }.sortedWith(compareBy({ it.status.nextDue }, { it.status.bill.name })),
            suggestions = RepeatFinder.find(transactions, records.bills, records.dismissed.keys, today, zone),
            questions = matching.questions(),
            dismissed = records.dismissed,
            categories = categories.filter { it.kind == CategoryKind.SPENDING }.associateBy { it.id },
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val lastCheck = MutableStateFlow<CheckResult?>(null)
    val checked: StateFlow<CheckResult?> = lastCheck.asStateFlow()

    /** The same check as the daily job, for when you don't want to wait for it. */
    fun checkNow() = act { lastCheck.value = keeper.checkReminders()?.let(CheckResult::Shown) ?: CheckResult.NotAllowed }

    fun confirm(suggestion: Suggestion) = act { keeper.confirm(suggestion) }

    fun dismiss(suggestion: Suggestion) = act { keeper.dismiss(suggestion) }

    fun bringBack(key: String) = act { keeper.bringBack(key) }

    fun answer(question: Match, yes: Boolean) = act {
        if (yes) keeper.markPaid(question.bill.id, question.month, question.transaction) else keeper.reject(question.bill.id, question.transaction)
    }

    fun markPaid(status: BillStatus, payment: Transaction?) = act { keeper.markPaid(status.bill.id, status.month, payment) }

    fun markUnpaid(status: BillStatus, payment: Transaction?) = act { keeper.markUnpaid(status.bill.id, status.month, payment) }

    fun save(bill: Bill, dueMonth: Int, then: () -> Unit) = act {
        keeper.save(bill, dueMonth)
        then()
    }

    fun remove(billId: Long, then: () -> Unit) = act {
        keeper.remove(billId)
        then()
    }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        const val MAX_CHOICES = 12
    }
}
