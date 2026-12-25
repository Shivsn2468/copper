package com.copper.feature.lending

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.LedgerRepository
import com.copper.core.database.LendingRecords
import com.copper.core.database.LendingRepository
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.DebtEntry
import com.copper.core.model.Transaction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class MarkState(
    val payment: Transaction,
    val form: MarkForm,
    val records: LendingRecords,
    val isMarked: Boolean,
) {
    /** Each person's history without this payment. */
    val histories: Map<Long, List<DebtEntry>> get() = records.entries.filter { it.transactionId != payment.id }.groupBy { it.personId }
}

internal sealed interface MarkStep {
    data object Choosing : MarkStep

    /** Saved, but you once said this name is your own account (D-074). */
    data class AskOwnAccount(val payee: String) : MarkStep

    data object Done : MarkStep

    /** The payment was deleted meanwhile. */
    data object Missing : MarkStep
}

@HiltViewModel
internal class MarkViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val ledger: LedgerRepository,
    private val lending: LendingRepository,
    private val keeper: LendingKeeper,
) : ViewModel() {
    private val paymentId: Long = saved[SharedRoutes.LENDING_PAYMENT_ARG] ?: SharedRoutes.NONE
    private val personId: Long = saved[SharedRoutes.LENDING_PERSON_ARG] ?: SharedRoutes.NONE

    /** Read once: this screen changes the mark, not the payment. */
    private val payment = MutableStateFlow<Transaction?>(null)
    private val form = MutableStateFlow<MarkForm?>(null)

    val state: StateFlow<MarkState?> = combine(payment, form, lending.observe()) { payment, form, records ->
        if (payment == null || form == null) null else MarkState(payment, form, records, payment.loan != null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _step = MutableStateFlow<MarkStep>(MarkStep.Choosing)
    val step: StateFlow<MarkStep> = _step.asStateFlow()

    init {
        viewModelScope.launch {
            val found = ledger.get(paymentId)
            if (found == null) {
                _step.value = MarkStep.Missing
                return@launch
            }
            val records = lending.records()
            val marks = records.entries.filter { it.transactionId == paymentId }
            val start = MarkForm.of(found, marks)
            payment.value = found
            form.value = if (marks.isEmpty() && records.people.any { it.id == personId }) {
                start.toggle(personId, records.entriesOf(personId))
            } else {
                start
            }
        }
    }

    fun change(block: (MarkForm) -> MarkForm) = form.update { it?.let(block) }

    /** Adds someone new and picks them. */
    fun addPerson(name: String) {
        viewModelScope.launch {
            val id = keeper.change { addPerson(name) }
            change { it.toggle(id, emptyList()) }
        }
    }

    fun save() {
        val current = state.value ?: return
        val parts = current.form.parts(current.histories) ?: return
        viewModelScope.launch {
            keeper.change { mark(paymentId, parts) }
            val payee = current.payment.merchant
            val wasOwn = current.form.chosen.size == 1 && lending.isOwnAccount(payee)
            _step.value = if (payee != null && wasOwn) MarkStep.AskOwnAccount(payee) else MarkStep.Done
        }
    }

    fun takeOff() {
        viewModelScope.launch {
            keeper.change { mark(paymentId, emptyList()) }
            _step.value = MarkStep.Done
        }
    }

    fun answerOwnAccount(payee: String, stop: Boolean) {
        viewModelScope.launch {
            if (stop) keeper.change { forgetOwnAccount(payee) }
            _step.value = MarkStep.Done
        }
    }
}
