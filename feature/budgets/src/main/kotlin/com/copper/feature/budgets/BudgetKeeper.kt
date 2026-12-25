package com.copper.feature.budgets

import com.copper.core.database.BudgetRepository
import com.copper.core.database.LedgerRepository
import com.copper.core.model.Budget
import com.copper.core.model.BudgetAlert
import com.copper.core.model.Money
import com.copper.core.model.MonthRange
import dagger.Lazy
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** Shows the alerts. Kept apart so the rules in [BudgetKeeper] can be tested without a phone. */
internal interface AlertSender {
    /** Whether an alert would reach you now: the feature is on and Android lets Copper notify. */
    suspend fun canSend(): Boolean

    /** At most one alert per budget; several are shown as one notification. */
    suspend fun send(alerts: List<BudgetAlert>)
}

/**
 * Changes budgets and decides when to alert. It runs only when a payment is saved or a budget is
 * changed, never on a timer, and looks at the current month only, so adding older payments is quiet.
 */
@Singleton
internal class BudgetKeeper(
    private val budgets: BudgetRepository,
    // Lazy: the ledger tells this class about changes, so neither can wait for the other to be built.
    private val ledger: Lazy<LedgerRepository>,
    private val sender: AlertSender,
    private val clock: () -> Clock,
) {
    @Inject
    constructor(budgets: BudgetRepository, ledger: Lazy<LedgerRepository>, sender: BudgetNotifications) :
        this(budgets, ledger, sender, Clock::systemDefaultZone)

    /** One at a time, so two payments saved together can't both give the same alert. */
    private val lock = Mutex()

    /** After a change to the ledger: alerts for every threshold reached for the first time this month. */
    suspend fun ledgerChanged() = lock.withLock {
        if (!sender.canSend()) return@withLock
        val new = recordReached()
        // A payment that jumps past both thresholds gives only the higher alert.
        val highest = new.groupBy { it.categoryId }.map { (_, alerts) -> alerts.maxBy { it.percent } }
        if (highest.isNotEmpty()) sender.send(highest)
    }

    /** Notes what is already reached without alerting, e.g. when you switch the feature back on. */
    suspend fun startQuietly() {
        lock.withLock { recordReached() }
    }

    /**
     * Sets a limit from this month on. What it has already passed is on the screen in front of you,
     * so that gives no alert; a different limit can alert afresh later in the month.
     */
    suspend fun setBudget(categoryId: Long, limit: Money, rollover: Boolean) = lock.withLock {
        val earlier = budgets.all().filter { it.categoryId == categoryId }.maxByOrNull { it.from }
        budgets.put(Budget(categoryId, YearMonth.now(clock()), limit, rollover))
        if (earlier?.limit != limit) budgets.forgetAlerts(categoryId)
        recordReached()
        Unit
    }

    suspend fun removeBudget(categoryId: Long) = lock.withLock { budgets.remove(categoryId) }

    /** Writes down every threshold reached this month and returns the new ones. */
    private suspend fun recordReached(): List<BudgetAlert> {
        val all = budgets.all()
        if (all.isEmpty()) return emptyList()
        val now = clock()
        val month = YearMonth.now(now)
        val items = ledger.get().transactionsBetween(
            MonthRange.of(all.firstMonthNeeded(month), now.zone).start,
            MonthRange.of(month, now.zone).endExclusive,
        )
        return budgets.recordAlerts(month, budgetStatuses(all, items, month, now.zone).flatMap { it.alerts() })
    }
}
