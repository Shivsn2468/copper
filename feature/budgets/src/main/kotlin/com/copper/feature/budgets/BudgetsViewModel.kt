package com.copper.feature.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.BudgetRepository
import com.copper.core.database.LedgerRepository
import com.copper.core.model.Budget
import com.copper.core.model.Category
import com.copper.core.model.CategoryKind
import com.copper.core.model.Money
import com.copper.core.model.MonthRange
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

internal data class BudgetsState(
    val month: YearMonth,
    /** All spending first, then the most used budget first. */
    val budgets: List<BudgetStatus>,
    val categories: Map<Long, Category>,
    /** What a new budget can be for: [Budget.OVERALL] and spending categories that have none yet. */
    val available: List<Long>,
)

@HiltViewModel
internal class BudgetsViewModel @Inject constructor(
    budgets: BudgetRepository,
    ledger: LedgerRepository,
    private val keeper: BudgetKeeper,
) : ViewModel() {
    private val zone = ZoneId.systemDefault()
    private val month = YearMonth.now(zone)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val statuses = budgets.observeAll().flatMapLatest { all ->
        ledger.observeTransactionsBetween(
            MonthRange.of(all.firstMonthNeeded(month), zone).start,
            MonthRange.of(month, zone).endExclusive,
        ).map { items -> budgetStatuses(all, items, month, zone) }
    }

    /** Null until the first read from the database. */
    val state: StateFlow<BudgetsState?> = combine(statuses, ledger.observeCategories()) { all, categories ->
        val taken = all.map { it.categoryId }.toSet()
        val spending = categories.filter { it.kind == CategoryKind.SPENDING }.map { it.id }
        BudgetsState(
            month = month,
            budgets = all.sortedWith(compareByDescending<BudgetStatus> { it.categoryId == Budget.OVERALL }.thenByDescending { it.used }),
            categories = categories.associateBy { it.id },
            available = (listOf(Budget.OVERALL) + spending) - taken,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(categoryId: Long, limit: Money, rollover: Boolean) {
        viewModelScope.launch { keeper.setBudget(categoryId, limit, rollover) }
    }

    fun remove(categoryId: Long) {
        viewModelScope.launch { keeper.removeBudget(categoryId) }
    }
}
