package com.copper.core.database

import androidx.room.withTransaction
import com.copper.core.model.Budget
import com.copper.core.model.BudgetAlert
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** Your monthly limits, and which alerts were already given. It never reads or changes payments. */
@Singleton
class BudgetRepository @Inject constructor(private val database: Lazy<CopperDatabase>) {

    private suspend fun <T> run(block: suspend (CopperDatabase) -> T): T =
        withContext(Dispatchers.IO) { block(database.get()) }

    /** Every limit, earlier ones included. */
    fun observeAll(): Flow<List<Budget>> =
        flow { emitAll(database.get().budgetDao().observeAll()) }
            .flowOn(Dispatchers.IO)
            .map { rows -> rows.map { it.toModel() } }

    suspend fun all(): List<Budget> = run { db -> db.budgetDao().all().map { it.toModel() } }

    /** Sets the limit from [Budget.from] on. Limits of earlier months stay as they were. */
    suspend fun put(budget: Budget) = run { it.budgetDao().put(budget.toEntity()) }

    /** Removes a category's budget, with its earlier limits and its record of alerts. */
    suspend fun remove(categoryId: Long) = run { db ->
        db.withTransaction {
            db.budgetDao().delete(categoryId)
            db.budgetDao().deleteAlerts(categoryId)
        }
    }

    /** Writes these alerts down for [month] and returns only those that weren't there yet. */
    suspend fun recordAlerts(month: YearMonth, alerts: List<BudgetAlert>): List<BudgetAlert> = run { db ->
        db.withTransaction {
            alerts.filter { db.budgetDao().addAlert(BudgetAlertEntity(it.categoryId, month.toStored(), it.percent)) != -1L }
        }
    }

    /** Forgets a category's alerts, so a new limit can alert afresh. */
    suspend fun forgetAlerts(categoryId: Long) = run { it.budgetDao().deleteAlerts(categoryId) }
}
