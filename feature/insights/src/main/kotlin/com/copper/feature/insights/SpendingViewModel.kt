package com.copper.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.LedgerRepository
import com.copper.core.model.Account
import com.copper.core.model.Category
import com.copper.core.model.CategorySpend
import com.copper.core.model.DayGroup
import com.copper.core.model.Totals
import com.copper.core.model.byDay
import com.copper.core.model.spendingByCategory
import com.copper.core.model.totals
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

internal data class SpendingState(
    val period: SpendingPeriod,
    val hasNext: Boolean,
    /** The category you tapped, or null for all of them. */
    val chosen: ChosenCategory?,
    /** Of everything, or of the chosen category only. */
    val totals: Totals,
    /** Every category, largest first; empty while one is chosen. */
    val byCategory: List<CategorySpend>,
    /** Each month, for a year; empty for a single month. */
    val byMonth: List<MonthSpend>,
    /** The chosen category's payments; empty while none is chosen. */
    val days: List<DayGroup>,
    val accounts: Map<Long, Account>,
    val categories: Map<Long, Category>,
)

@HiltViewModel
internal class SpendingViewModel @Inject constructor(repository: LedgerRepository) : ViewModel() {
    val zone: ZoneId = ZoneId.systemDefault()
    private val thisMonth = YearMonth.now(zone)
    private val period = MutableStateFlow<SpendingPeriod>(SpendingPeriod.Month(thisMonth))
    private val chosen = MutableStateFlow<ChosenCategory?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val periodItems = period.flatMapLatest { p ->
        repository.observeTransactionsBetween(
            p.first.atStartOfDay(zone).toInstant(),
            p.endExclusive.atStartOfDay(zone).toInstant(),
        ).map { p to it }
    }

    /** Null until the first read from the database. */
    val state: StateFlow<SpendingState?> = combine(
        periodItems,
        chosen,
        repository.observeAccounts(),
        repository.observeCategories(),
    ) { (p, all), choice, accounts, categories ->
        val items = if (choice == null) all else all.spentOn(choice)
        SpendingState(
            period = p,
            hasNext = p.hasNext(thisMonth),
            chosen = choice,
            totals = items.totals(),
            byCategory = if (choice == null) items.spendingByCategory() else emptyList(),
            byMonth = if (p is SpendingPeriod.Year) items.spentByMonth(p.year, thisMonth, zone) else emptyList(),
            days = if (choice == null) emptyList() else items.byDay(zone),
            accounts = accounts.associateBy { it.id },
            categories = categories.associateBy { it.id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun previous() = period.update { it.previous() }

    fun next() = period.update { if (it.hasNext(thisMonth)) it.next() else it }

    fun showYear() = period.update { it.toYear() }

    fun showMonth() = period.update { it.toMonth(thisMonth) }

    fun open(month: YearMonth) {
        period.value = SpendingPeriod.Month(month)
    }

    fun choose(category: ChosenCategory?) {
        chosen.value = category
    }
}
