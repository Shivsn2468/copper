package com.copper.feature.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.LedgerRepository
import com.copper.core.feature.FeatureIds
import com.copper.core.model.Account
import com.copper.core.model.Category
import com.copper.core.model.DayGroup
import com.copper.core.model.MonthRange
import com.copper.core.model.Totals
import com.copper.core.model.byDay
import com.copper.core.model.totals
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

internal data class MonthListState(
    val month: YearMonth,
    val isCurrentMonth: Boolean,
    val days: List<DayGroup>,
    val totals: Totals,
    val accounts: Map<Long, Account>,
    val categories: Map<Long, Category>,
)

@HiltViewModel
internal class TransactionsViewModel @Inject constructor(
    repository: LedgerRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val zone: ZoneId = ZoneId.systemDefault()
    private val thisMonth = YearMonth.now(zone)
    private val month = MutableStateFlow(thisMonth)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthItems = month.flatMapLatest { m ->
        repository.observeTransactions(MonthRange.of(m, zone)).map { m to it }
    }

    /** Null until the first read from the database. */
    val state: StateFlow<MonthListState?> = combine(
        monthItems,
        repository.observeAccounts(),
        repository.observeCategories(),
    ) { (m, items), accounts, categories ->
        MonthListState(
            month = m,
            isCurrentMonth = m == thisMonth,
            days = items.byDay(zone),
            totals = items.totals(),
            accounts = accounts.associateBy { it.id },
            categories = categories.associateBy { it.id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Search has its own switch in Settings; its button hides while that is off. */
    val showSearch: StateFlow<Boolean> = settings.switchedOffFeatures
        .map { FeatureIds.SEARCH !in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun previousMonth() = month.update { it.minusMonths(1) }

    /** You can't go past this month: there's nothing there yet. */
    fun nextMonth() = month.update { if (it < thisMonth) it.plusMonths(1) else it }
}
