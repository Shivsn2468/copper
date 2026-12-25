package com.copper.feature.lending

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.database.CopperDatabase
import com.copper.core.database.LedgerRepository
import com.copper.core.database.LendingRepository
import com.copper.core.feature.AppLinks
import com.copper.core.feature.DailyChecks
import com.copper.core.feature.FeatureIds
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Money
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Reminders as days pass, and what the notification says. */
@RunWith(RobolectricTestRunner::class)
class LendingKeeperTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val ist = ZoneId.of("Asia/Kolkata")
    private var today = LocalDate.parse("2027-01-05")
    private val reminder = object : SettleReminder {
        var on = true
        var sent = 0
        var cancelled = 0
        override suspend fun isOn() = on
        override fun send() {
            sent++
        }
        override fun cancel() {
            cancelled++
        }
    }
    private var refreshed = 0
    private val daily = object : DailyChecks {
        override suspend fun refresh() {
            refreshed++
        }
    }
    private val database = Room.inMemoryDatabaseBuilder(app, CopperDatabase::class.java).allowMainThreadQueries().build()
    private val lending = LendingRepository(dagger.Lazy { database }, LedgerRepository(dagger.Lazy { database }, emptySet()))
    private val keeper = LendingKeeper(lending, reminder, daily) { Clock.fixed(today.atTime(9, 0).atZone(ist).toInstant(), ist) }

    @After
    fun close() = database.close()

    /** Someone you owe ₹100, to be reminded of on [day]. */
    private suspend fun owing(name: String, day: LocalDate): Long = keeper.change {
        addPerson(name).also {
            addShare(it, Money(100_00), null, Instant.EPOCH)
            setReminder(it, day)
        }
    }

    @Test
    fun `a reminder comes once, on its day or at the next check after it`() = runTest {
        owing("Asha", today.plusDays(2))
        assertTrue(keeper.isWaiting())
        keeper.checkReminders()
        assertEquals(0, reminder.sent)
        // The phone was off on the day itself.
        today = today.plusDays(3)
        keeper.checkReminders()
        keeper.checkReminders()
        assertEquals(1, reminder.sent)
        assertFalse("nothing left for the daily job", keeper.isWaiting())
    }

    @Test
    fun `two people on one day are one notification`() = runTest {
        owing("Asha", today)
        owing("Ravi", today)
        keeper.checkReminders()
        assertEquals(1, reminder.sent)
    }

    @Test
    fun `settling up takes the reminder away, so it can't surprise you at the next loan`() = runTest {
        val asha = owing("Asha", today.plusDays(2))
        keeper.change { clear(asha, Instant.EPOCH.plusSeconds(1)) }
        assertNull(lending.records().people.single().remindOn)
        assertFalse(keeper.isWaiting())
        assertEquals(1, reminder.cancelled)
        keeper.change { addShare(asha, Money(50_00), null, Instant.EPOCH.plusSeconds(2)) }
        today = today.plusDays(5)
        keeper.checkReminders()
        assertEquals(0, reminder.sent)
    }

    @Test
    fun `with notifications off nothing is marked as given`() = runTest {
        owing("Asha", today)
        reminder.on = false
        keeper.checkReminders()
        assertTrue(keeper.isWaiting())
        reminder.on = true
        keeper.checkReminders()
        assertEquals(1, reminder.sent)
    }

    @Test
    fun `every change lets the daily job start or stop`() = runTest {
        owing("Asha", today)
        assertEquals(1, refreshed)
    }

    @Test
    fun `the notification names nobody and holds no amount, and a tap opens the screen`() = runTest {
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { File(folder.root, "test.preferences_pb") }),
        )
        val notifications = LendingNotifications(app, settings)
        assertFalse(notifications.isOn())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(notifications.isOn())

        notifications.send()
        val manager = app.getSystemService(NotificationManager::class.java)
        val shown = manager.activeNotifications.single().notification
        assertEquals("Lend and borrow reminder", shown.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Tap to see it in Copper.", shown.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(SharedRoutes.LENDING, shadowOf(shown.contentIntent).savedIntent.getStringExtra(AppLinks.EXTRA_SCREEN))
        assertTrue(SharedRoutes.LENDING in AppLinks.SCREENS)
        notifications.cancel()
        assertTrue(manager.activeNotifications.isEmpty())

        settings.setFeatureOn(FeatureIds.LENDING, false)
        assertFalse(notifications.isOn())
    }
}
