package com.copper.feature.budgets

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.database.CopperDatabase
import com.copper.core.database.LedgerRepository
import com.copper.core.feature.AppLinks
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Budget
import com.copper.core.model.BudgetAlert
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

/** What an alert says, and when Copper may show one at all. */
@RunWith(RobolectricTestRunner::class)
class BudgetNotificationsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val database = Room.inMemoryDatabaseBuilder(app, CopperDatabase::class.java).allowMainThreadQueries().build()

    @Before
    fun addCategories() {
        val db = database.openHelper.writableDatabase
        db.execSQL("INSERT INTO categories VALUES (1, 'SPENDING', 'FOOD', NULL, 0), (1000, 'SPENDING', NULL, 'Cricket', 0)")
    }

    @After
    fun close() = database.close()

    private fun TestScope.settings() = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { File(folder.root, "test.preferences_pb") }),
    )

    private fun TestScope.notifications(settings: SettingsRepository = settings()) =
        BudgetNotifications(app, settings, dagger.Lazy { LedgerRepository(dagger.Lazy { database }, emptySet()) })

    private fun shown(): List<Notification> = manager.activeNotifications.map { it.notification }

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    @Test
    fun `alerts need Android's permission and the feature's switch`() = runTest {
        val settings = settings()
        val notifications = notifications(settings)
        assertFalse(notifications.canSend())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(notifications.canSend())
        settings.setFeatureOn(FeatureIds.BUDGETS, false)
        assertFalse(notifications.canSend())
    }

    @Test
    fun `an alert names the budget, and a locked phone that hides details shows only that there is one`() = runTest {
        val notifications = notifications()
        notifications.send(listOf(BudgetAlert(1, 80)))
        val alert = shown().single()
        assertEquals("Food and dining: 80% of the budget used", alert.title())
        assertEquals(Notification.VISIBILITY_PRIVATE, alert.visibility)
        assertEquals("Budget alert", alert.publicVersion.title())

        // 100% takes the place of 80%.
        notifications.send(listOf(BudgetAlert(1, 100)))
        assertEquals("Food and dining: budget used up", shown().single().title())
    }

    @Test
    fun `tapping an alert opens budgets`() = runTest {
        notifications().send(listOf(BudgetAlert(1, 80)))
        val intent = shadowOf(shown().single().contentIntent).savedIntent
        assertEquals(SharedRoutes.BUDGETS, intent.getStringExtra(AppLinks.EXTRA_SCREEN))
        assertTrue(SharedRoutes.BUDGETS in AppLinks.SCREENS)
    }

    @Test
    fun `several alerts are one notification, and switching off takes them away`() = runTest {
        val notifications = notifications()
        notifications.send(listOf(BudgetAlert(Budget.OVERALL, 80), BudgetAlert(1, 100), BudgetAlert(1000, 80)))
        val alert = shown().single()
        assertEquals("3 budgets need a look", alert.title())
        assertEquals(
            listOf("All spending: 80% of the budget used", "Food and dining: budget used up", "Cricket: 80% of the budget used"),
            alert.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)!!.map { it.toString() },
        )
        notifications.clear()
        assertTrue(shown().isEmpty())
    }
}
