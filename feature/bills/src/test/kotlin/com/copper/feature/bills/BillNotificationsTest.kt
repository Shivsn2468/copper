package com.copper.feature.bills

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.copper.core.feature.AppLinks
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Bill
import com.copper.core.model.Money
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** What a reminder says, and when Copper may show one at all. */
@RunWith(RobolectricTestRunner::class)
class BillNotificationsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val due = LocalDate.of(2027, 1, 5)
    private val rent = Bill(1, "Rent", Money(12_345_00), from = YearMonth.of(2027, 1), dueDay = 5)

    private fun TestScope.settings() = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { File(folder.root, "test.preferences_pb") }),
    )

    private fun shown(): List<Notification> = manager.activeNotifications.map { it.notification }

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    @Test
    fun `reminders need Android's permission and the feature's switch`() = runTest {
        val settings = settings()
        val notifications = BillNotifications(app, settings)
        assertFalse(notifications.isOn())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(notifications.isOn())
        settings.setFeatureOn(FeatureIds.BILLS, false)
        assertFalse(notifications.isOn())
    }

    @Test
    fun `a reminder says the name and the day in plain words`() = runTest {
        val notifications = BillNotifications(app, settings())
        fun title(today: LocalDate): String {
            notifications.send(Reminder(rent, rent.from, due), today)
            return shown().single().title()
        }
        assertEquals("Rent is due on 5 January", title(due.minusDays(3)))
        assertEquals("Rent is due tomorrow", title(due.minusDays(1)))
        assertEquals("Rent is due today", title(due))
        assertEquals("Rent was due on 5 January", title(due.plusDays(1)))
    }

    @Test
    fun `no reminder holds an amount, and a locked phone that hides details shows no name`() = runTest {
        BillNotifications(app, settings()).send(Reminder(rent, rent.from, due), due)
        val reminder = shown().single()
        val words = reminder.extras.keySet().map { reminder.extras.get(it).toString() }
        assertTrue(words.none { "12,345" in it || "12345" in it || "₹" in it })
        assertEquals(Notification.VISIBILITY_PRIVATE, reminder.visibility)
        assertEquals("Bill reminder", reminder.publicVersion.title())
    }

    @Test
    fun `tapping opens bills, each bill has its own reminder, and paid or off takes it away`() = runTest {
        val notifications = BillNotifications(app, settings())
        listOf(rent, rent.copy(id = 2, name = "Phone"), rent.copy(id = 3, name = "Power")).forEach { notifications.send(Reminder(it, it.from, due), due) }
        assertEquals(3, shown().size)
        val intent = shadowOf(shown().first().contentIntent).savedIntent
        assertEquals(SharedRoutes.BILLS, intent.getStringExtra(AppLinks.EXTRA_SCREEN))
        assertTrue(SharedRoutes.BILLS in AppLinks.SCREENS)
        notifications.cancel(2)
        assertEquals(setOf("Rent", "Power"), shown().map { it.title().substringBefore(" is") }.toSet())
        notifications.clear()
        assertTrue(shown().isEmpty())
    }
}
