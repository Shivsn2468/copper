package com.copper.feature.transactions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.LedgerRepository
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Account
import com.copper.core.model.Category
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

internal sealed interface EditorStatus {
    data object Loading : EditorStatus
    data object Editing : EditorStatus

    /** Saved in a new category: asks whether all of that payee's payments belong there. */
    data class AskAll(val place: NewPlace) : EditorStatus

    /** Saved, and the lending screen opens for it. */
    data class Mark(val transactionId: Long) : EditorStatus

    /** Saved or deleted: the screen closes. */
    data object Done : EditorStatus

    /** The entry was deleted elsewhere while this screen was closed. */
    data object Missing : EditorStatus
}

@HiltViewModel
internal class EditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: LedgerRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val zone: ZoneId = ZoneId.systemDefault()
    private val id: Long = savedState[SharedRoutes.TRANSACTION_ID_ARG] ?: SharedRoutes.NEW_TRANSACTION_ID

    /**
     * A new entry can arrive with an account and category already picked, and with what was
     * typed in the widget's quick-add sheet before you tapped "More".
     */
    private val presetAccount: Long? = savedState.get<Long>(SharedRoutes.ACCOUNT_ID_ARG)?.takeIf { it != SharedRoutes.NONE }
    private val presetCategory: Long? = savedState.get<Long>(SharedRoutes.CATEGORY_ID_ARG)?.takeIf { it != SharedRoutes.NONE }
    private val presetAmount: Money? = savedState.get<Long>(SharedRoutes.AMOUNT_ARG)?.takeIf { it > 0 }?.let(::Money)
    private val presetDirection: Direction =
        if (savedState.get<Boolean>(SharedRoutes.RECEIVED_ARG) == true) Direction.CREDIT else Direction.DEBIT
    private val presetNote: String? = savedState.get<String>(SharedRoutes.NOTE_ARG)

    private val _form = MutableStateFlow(
        TransactionForm.new(Instant.now(), zone, presetAccount, presetCategory, presetAmount, presetDirection, presetNote),
    )
    val form: StateFlow<TransactionForm> = _form.asStateFlow()

    private val _status = MutableStateFlow<EditorStatus>(if (id == SharedRoutes.NEW_TRANSACTION_ID) EditorStatus.Editing else EditorStatus.Loading)
    val status: StateFlow<EditorStatus> = _status.asStateFlow()

    /** True once you've tried to save with an amount that isn't valid. */
    private val _showAmountError = MutableStateFlow(false)
    val showAmountError: StateFlow<Boolean> = _showAmountError.asStateFlow()

    val accounts: StateFlow<List<Account>> =
        repository.observeAccounts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories: StateFlow<List<Category>> =
        repository.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Lending has its own switch in Settings; its button hides while that is off. */
    val lendingOn: StateFlow<Boolean> = settings.switchedOffFeatures
        .map { FeatureIds.LENDING !in it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        if (id != SharedRoutes.NEW_TRANSACTION_ID) {
            viewModelScope.launch {
                val existing = repository.get(id)
                if (existing == null) {
                    _status.value = EditorStatus.Missing
                } else {
                    _form.value = TransactionForm.from(existing, zone)
                    _status.value = EditorStatus.Editing
                }
            }
        }
    }

    fun setAmount(text: String) {
        // Only digits, one point and commas can be typed; Money.parse decides if it's valid.
        if (text.all { it.isDigit() || it == '.' || it == ',' } && text.count { it == '.' } <= 1 && text.length <= 16) {
            _form.update { it.copy(amountText = text) }
            if (_showAmountError.value && Money.parse(text) != null) _showAmountError.value = false
        }
    }

    fun setDirection(direction: Direction) = _form.update { it.withDirection(direction, categories.value) }

    fun setAccount(id: Long) = _form.update { it.copy(accountId = id) }

    /** Tapping the chosen category again clears it. */
    fun setCategory(id: Long) = _form.update { it.copy(categoryId = if (it.categoryId == id) null else id) }

    fun setTransfer(on: Boolean) = _form.update { it.copy(isTransfer = on) }

    fun setDate(date: LocalDate) = _form.update { it.copy(date = date) }

    fun setTime(time: LocalTime) = _form.update { it.copy(time = time) }

    fun setMerchant(text: String) = _form.update { it.copy(merchant = text.take(80)) }

    fun setNote(text: String) = _form.update { it.copy(note = text.take(200)) }

    fun save() = saveThen { transaction, _ ->
        val place = _form.value.newPlace(transaction)
        val sortingOn = FeatureIds.SORTING !in settings.switchedOffFeatures.first()
        if (place != null && sortingOn) EditorStatus.AskAll(place) else EditorStatus.Done
    }

    /** "Lent, borrowed or split": what is typed here is saved first, so nothing is lost on the way. */
    fun saveAndMark() = saveThen { _, savedId -> EditorStatus.Mark(savedId) }

    private fun saveThen(next: suspend (Transaction, Long) -> EditorStatus) {
        val transaction = _form.value.toTransaction(zone)
        if (transaction == null) {
            _showAmountError.value = true
            return
        }
        viewModelScope.launch {
            val savedId = repository.save(transaction)
            _status.value = next(transaction, savedId)
        }
    }

    /** "All of them": that payee's earlier payments move too, and new ones follow. */
    fun moveAll(place: NewPlace) {
        viewModelScope.launch {
            repository.rememberPayee(place.payee, place.target, place.from)
            _status.value = EditorStatus.Done
        }
    }

    /** "Just this one": it is already saved. */
    fun finish() {
        _status.value = EditorStatus.Done
    }

    fun delete() {
        val original = _form.value.original ?: return
        viewModelScope.launch {
            repository.delete(original.id)
            _status.value = EditorStatus.Done
        }
    }
}
