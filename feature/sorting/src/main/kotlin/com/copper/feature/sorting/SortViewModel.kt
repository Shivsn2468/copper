package com.copper.feature.sorting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.LedgerRepository
import com.copper.core.model.Category
import com.copper.core.model.PayeeGroup
import com.copper.core.model.Sorting
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class SortState(val groups: List<PayeeGroup>, val categories: List<Category>)

@HiltViewModel
internal class SortViewModel @Inject constructor(private val ledger: LedgerRepository) : ViewModel() {

    /** Null until the first read from the database. */
    val state: StateFlow<SortState?> =
        combine(ledger.observeUnsorted(), ledger.observeCategories()) { waiting, categories ->
            SortState(Sorting.groups(waiting), categories)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Puts the whole [group] in [target] (a category id or Rule.OWN_TRANSFER); [remember] covers new payments too. */
    fun sort(group: PayeeGroup, target: Long, remember: Boolean) {
        viewModelScope.launch {
            ledger.place(group.transactions.map { it.id }, target)
            val payee = group.payee
            if (remember && payee != null) ledger.rememberPayee(payee, target)
        }
    }
}
