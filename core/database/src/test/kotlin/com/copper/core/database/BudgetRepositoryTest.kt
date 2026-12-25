package com.copper.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.model.Budget
import com.copper.core.model.BudgetAlert
import com.copper.core.model.Money
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class BudgetRepositoryTest {
    private val november = YearMonth.of(2026, 11)
    private val december = YearMonth.of(2026, 12)
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        CopperDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val repository = BudgetRepository(dagger.Lazy { database })

    @After
    fun close() = database.close()

    @Test
    fun `a new limit in the same month replaces it, and in a later month keeps the earlier one`() = runTest {
        repository.put(Budget(1, november, Money(100_00)))
        repository.put(Budget(1, november, Money(200_00)))
        repository.put(Budget(1, december, Money(300_00), rollover = true))
        val expected = listOf(Budget(1, november, Money(200_00)), Budget(1, december, Money(300_00), rollover = true))
        assertEquals(expected, repository.observeAll().first())
        assertEquals(expected, repository.all())
    }

    @Test
    fun `an alert is new only once a month for each budget`() = runTest {
        val food = BudgetAlert(1, 80)
        assertEquals(listOf(food), repository.recordAlerts(december, listOf(food)))
        val more = listOf(food, BudgetAlert(1, 100), BudgetAlert(2, 80))
        assertEquals(more.drop(1), repository.recordAlerts(december, more))
        assertEquals(emptyList<BudgetAlert>(), repository.recordAlerts(december, more))
        assertEquals(listOf(food), repository.recordAlerts(december.plusMonths(1), listOf(food)))
    }

    @Test
    fun `removing a budget forgets its limits and alerts, and no other's`() = runTest {
        val alerts = listOf(BudgetAlert(1, 80), BudgetAlert(2, 80))
        repository.put(Budget(1, november, Money(100_00)))
        repository.put(Budget(2, november, Money(100_00)))
        repository.recordAlerts(december, alerts)
        repository.remove(1)
        assertEquals(listOf(2L), repository.all().map { it.categoryId })
        assertEquals(alerts.take(1), repository.recordAlerts(december, alerts))
    }
}
