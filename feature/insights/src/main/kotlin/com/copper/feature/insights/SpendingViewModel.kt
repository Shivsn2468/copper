package com.copper.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.LedgerRepository
import com.copper.core.model.Account
import com.copper.core.model.Category
import com.copper.core.model.CategorySpend
import com.copper.core.model.DayGroup
import com.copper.core.model.Totals
import com.copper.core.model.Transaction
import com.copper.core.model.byDay
import com.copper.core.model.spendingByCategory
import com.copper.core.model.totals
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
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
    /** The month before, or the same days of it; null for a year, or when nothing is saved for that month. */
    val comparison: Comparison?,
    /** Every category, largest first; empty while one is chosen. */
    val byCategory: List<CategorySpend>,
    /** Each month, for a year; empty for a single month. */
    val byMonth: List<MonthSpend>,
    /** The chosen category's payments; empty while none is chosen. */
    val days: List<DayGroup>,
    val accounts: Map<Long, Account>,
    val categories: Map<Long, Category>,
)

/** The entries of a [period], and everything saved for the month before it. */
private data class PeriodItems(val period: SpendingPeriod, val items: List<Transaction>, val earlier: List<Transaction>)

@HiltViewModel
internal class SpendingViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    val zone: ZoneId = ZoneId.systemDefault()
    private val today = LocalDate.now(zone)
    private val thisMonth = YearMonth.from(today)
    private val period = MutableStateFlow<SpendingPeriod>(SpendingPeriod.Month(thisMonth))
    private val chosen = MutableStateFlow<ChosenCategory?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val periodItems = period.flatMapLatest { p ->
        val before = if (p is SpendingPeriod.Month) entriesIn(p.previous()) else flowOf(emptyList())
        combine(entriesIn(p), before) { items, earlier -> PeriodItems(p, items, earlier) }
    }

    /** Null until the first read from the database. */
    val state: StateFlow<SpendingState?> = combine(
        periodItems,
        chosen,
        repository.observeAccounts(),
        repository.observeCategories(),
    ) { (p, all, earlier), choice, accounts, categories ->
        val items = if (choice == null) all else all.spentOn(choice)
        val comparison = (p as? SpendingPeriod.Month)?.let { compare(earlier, it.month.earlierDays(today), zone) }
        SpendingState(
            period = p,
            hasNext = p.hasNext(thisMonth),
            chosen = choice,
            totals = items.totals(),
            comparison = comparison,
            byCategory = if (choice == null) items.spendingByCategory().withEarlier(comparison) else emptyList(),
            byMonth = if (p is SpendingPeriod.Year) items.spentByMonth(p.year, thisMonth, zone) else emptyList(),
            days = if (choice == null) emptyList() else items.byDay(zone),
            accounts = accounts.associateBy { it.id },
            categories = categories.associateBy { it.id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun entriesIn(p: SpendingPeriod): Flow<List<Transaction>> = repository.observeTransactionsBetween(
        p.first.atStartOfDay(zone).toInstant(),
        p.endExclusive.atStartOfDay(zone).toInstant(),
    )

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
