package com.copper.feature.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.BillRepository
import com.copper.core.database.LedgerRepository
import com.copper.core.database.LendingRepository
import com.copper.core.feature.FeatureCatalog
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.hasAccess
import com.copper.core.model.Account
import com.copper.core.model.BillStatus
import com.copper.core.model.Category
import com.copper.core.model.CategorySpend
import com.copper.core.model.Money
import com.copper.core.model.MonthRange
import com.copper.core.model.Totals
import com.copper.core.model.Transaction
import com.copper.core.model.balanceOf
import com.copper.core.model.cashAccountId
import com.copper.core.model.spendingByCategory
import com.copper.core.model.status
import com.copper.core.model.totals
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

internal data class HomeState(
    val month: YearMonth,
    val totals: Totals,
    val topCategories: List<CategorySpend>,
    val recent: List<Transaction>,
    val accounts: Map<Long, Account>,
    val categories: Map<Long, Category>,
    /** Cash you should have left, from every cash entry ever; null while the cash widget is switched off. */
    val cashInHand: Money?,
    /** Payments still waiting for a category, from any month; 0 while sorting is switched off. */
    val toSort: Int = 0,
    /** Whether "Where it went" links to other months and the year; false while that is switched off. */
    val showSpendingLink: Boolean = false,
    /** Whether budgets can be opened; false while they are switched off or Android hasn't allowed their alerts. */
    val showBudgetsLink: Boolean = false,
    /** The same for bills. */
    val showBillsLink: Boolean = false,
    /** The bill to pay next; null with no bills, or none open. */
    val nextBill: BillStatus? = null,
    /** Who owes whom, in total; null while lending is switched off. */
    val lending: LendingSummary? = null,
    val today: LocalDate = LocalDate.now(),
)

/** [toAnswer] counts payments that look like someone settling up. */
internal data class LendingSummary(val owedToYou: Money, val youOwe: Money, val toAnswer: Int)

private data class Links(val toSort: Int, val spending: Boolean, val budgets: Boolean, val bills: Boolean, val nextBill: BillStatus?)

@HiltViewModel
internal class HomeViewModel @Inject constructor(
    repository: LedgerRepository,
    bills: BillRepository,
    lending: LendingRepository,
    settings: SettingsRepository,
    private val catalog: FeatureCatalog,
    @param:ApplicationContext private val appContext: Context,
) : ViewModel() {
    val zone: ZoneId = ZoneId.systemDefault()

    // Read when Home opens. A new month shows after Copper is next opened fresh.
    private val month = YearMonth.now(zone)

    /** Cash in hand belongs to the cash widget, so it hides when you switch that off in Settings. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val cashInHand: Flow<Money?> =
        settings.switchedOffFeatures
            .map { FeatureIds.CASH_WIDGET in it }
            .distinctUntilChanged()
            .flatMapLatest { off ->
                if (off) {
                    flowOf(null)
                } else {
                    repository.observeAccounts()
                        .map { it.cashAccountId() }
                        .distinctUntilChanged()
                        .flatMapLatest { id -> repository.observeAccountTransactions(id).map { it.balanceOf(id) } }
                }
            }

    /** Which of the linked features have the Android permission they need. */
    private val allowed = MutableStateFlow(withAccess())

    private fun withAccess(): Set<String> = catalog.features
        .filter { (it.id == FeatureIds.BUDGETS || it.id == FeatureIds.BILLS) && it.hasAccess(appContext) }
        .map { it.id }
        .toSet()

    /** Called each time Home shows: Android doesn't tell an app when you allow or refuse something. */
    fun checkAccess() {
        allowed.value = withAccess()
    }

    private val links: Flow<Links> =
        combine(repository.observeUnsorted(), settings.switchedOffFeatures, allowed, bills.observe()) { waiting, off, allowed, records ->
            val showBills = FeatureIds.BILLS in allowed - off
            Links(
                toSort = if (FeatureIds.SORTING in off) 0 else waiting.size,
                spending = FeatureIds.INSIGHTS !in off,
                budgets = FeatureIds.BUDGETS in allowed - off,
                bills = showBills,
                nextBill = if (showBills) records.bills.map { it.status(records.months, LocalDate.now(zone)) }.minByOrNull { it.nextDue } else null,
            )
        }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val lendingSummary: Flow<LendingSummary?> =
        settings.switchedOffFeatures
            .map { FeatureIds.LENDING in it }
            .distinctUntilChanged()
            .flatMapLatest { off ->
                if (off) {
                    flowOf(null)
                } else {
                    combine(lending.observe(), lending.observeQuestions()) { records, questions ->
                        val (owed, owing) = records.totals()
                        LendingSummary(owed, owing, questions.size)
                    }
                }
            }.distinctUntilChanged()

    /** Null until the first read from the database. */
    val state: StateFlow<HomeState?> = combine(
        repository.observeTransactions(MonthRange.of(month, zone)),
        repository.observeAccounts(),
        repository.observeCategories(),
        cashInHand,
        combine(links, lendingSummary, ::Pair),
    ) { items, accounts, categories, cash, (links, lending) ->
        HomeState(
            month = month,
            totals = items.totals(),
            topCategories = items.spendingByCategory().take(5),
            recent = items.take(5), // the database gives newest first
            accounts = accounts.associateBy { it.id },
            categories = categories.associateBy { it.id },
            cashInHand = cash,
            toSort = links.toSort,
            showSpendingLink = links.spending,
            showBudgetsLink = links.budgets,
            showBillsLink = links.bills,
            nextBill = links.nextBill,
            lending = lending,
            today = LocalDate.now(zone),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
