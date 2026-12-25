package com.copper.feature.backup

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
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.settings.BackupTimes
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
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
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** Lets days pass and counts the reminders. */
@RunWith(RobolectricTestRunner::class)
class BackupReminderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val ist = ZoneId.of("Asia/Kolkata")
    private var today = LocalDate.parse("2027-01-31")
    private val database = Room.inMemoryDatabaseBuilder(app, CopperDatabase::class.java).allowMainThreadQueries().build()
    private val ledger = LedgerRepository(dagger.Lazy { database }, emptySet())

    @After
    fun close() = database.close()

    private fun millis(day: String, hour: Int = 9) = LocalDate.parse(day).atTime(hour, 0).atZone(ist).toInstant().toEpochMilli()

    private fun texts() = manager.activeNotifications.map { it.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString() }

    @Test
    fun `due a month after the last backup and the last reminder`() {
        fun due(made: String?, reminded: String?, on: String) =
            isBackupDue(BackupTimes(made?.let { millis(it, 23) }, reminded?.let { millis(it) }), LocalDate.parse(on), ist)
        assertTrue(due(null, null, "2027-01-31"))
        assertFalse(due("2027-01-05", null, "2027-02-04"))
        assertTrue(due("2027-01-05", null, "2027-02-05"))
        // Made on the 31st: the last day of a shorter month counts.
        assertTrue(due("2027-01-31", null, "2027-02-28"))
        assertFalse(due("2027-01-05", "2027-02-05", "2027-02-06"))
        assertTrue(due("2027-01-05", "2027-02-05", "2027-03-05"))
        assertFalse(due(null, "2027-02-05", "2027-03-04"))
        // A new backup after the reminder starts the month again.
        assertFalse(due("2027-02-10", "2027-02-05", "2027-03-05"))
        assertTrue(due("2027-02-10", "2027-02-05", "2027-03-10"))
    }

    @Test
    fun `one reminder a month until there is a backup, and it opens the backup screen`() = runTest {
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { File(folder.root, "test.preferences_pb") }),
        )
        val reminder = BackupReminder(app, settings, ledger) { Clock.fixed(today.atTime(9, 0).atZone(ist).toInstant(), ist) }
        suspend fun remindedAfter(days: Long): List<String> {
            today = today.plusDays(days)
            manager.cancelAll()
            reminder.check()
            return texts()
        }

        ledger.save(Transaction(amount = Money(100), direction = Direction.DEBIT, accountId = 1, categoryId = null, occurredAt = today.atStartOfDay(ist).toInstant()))
        assertFalse("Notifications aren't allowed yet", reminder.isNeeded())
        assertEquals(emptyList<String>(), remindedAfter(0))

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(reminder.isNeeded())
        assertEquals(listOf(app.getString(R.string.backup_notification_never)), remindedAfter(0))
        val opens = shadowOf(manager.activeNotifications.single().notification.contentIntent).savedIntent
        assertEquals(SharedRoutes.BACKUP, opens.getStringExtra(AppLinks.EXTRA_SCREEN))
        assertTrue(SharedRoutes.BACKUP in AppLinks.SCREENS)
        assertEquals(emptyList<String>(), remindedAfter(1))

        settings.setBackedUpAt(today.atTime(20, 0).atZone(ist).toInstant().toEpochMilli())
        assertEquals(emptyList<String>(), remindedAfter(20))
        assertEquals(listOf(app.getString(R.string.backup_notification_last, "1 February 2027")), remindedAfter(8))
        assertEquals(emptyList<String>(), remindedAfter(1))
    }

    @Test
    fun `an empty Copper has nothing to back up`() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { File(folder.root, "empty.preferences_pb") }),
        )
        val reminder = BackupReminder(app, settings, ledger, Clock::systemDefaultZone)
        assertFalse(reminder.isNeeded())
        reminder.check()
        assertEquals(emptyList<String>(), texts())
    }
}
