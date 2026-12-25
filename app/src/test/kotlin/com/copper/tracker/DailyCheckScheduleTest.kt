package com.copper.tracker

import android.app.Application
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.copper.core.feature.FeatureCatalog
import com.copper.core.feature.FeatureEntry
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** One job a day, at nine, and only while something needs it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class DailyCheckScheduleTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val ist = ZoneId.of("Asia/Kolkata")
    private var now = ZonedDateTime.of(2030, 1, 1, 20, 0, 0, 0, ist)

    private class Fake(override val id: String, var needs: Boolean = true, val fails: Boolean = false) : FeatureEntry {
        var checks = 0
        override val title = 0
        override val icon = Icons.Rounded.Close
        override val startRoute: String? = null
        override suspend fun needsDailyCheck(context: Context) = needs
        override suspend fun onDailyCheck(context: Context) {
            checks++
            if (fails) error("made-up failure")
        }
    }

    @Before
    fun startWorkManager() = WorkManagerTestInitHelper.initializeTestWorkManager(app)

    private fun TestScope.settings() = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { File(folder.root, "test.preferences_pb") }),
    )

    private fun schedule(settings: SettingsRepository, vararg features: FeatureEntry) =
        DailyCheckSchedule(app, FeatureCatalog(features.toList()), settings) { Clock.fixed(now.toInstant(), ist) }

    private fun waiting(): List<WorkInfo> = WorkManager.getInstance(app).getWorkInfosForUniqueWork(DailyCheckSchedule.NAME).get()
        .filter { it.state == WorkInfo.State.ENQUEUED }

    private fun nextTime(): ZonedDateTime = Instant.ofEpochMilli(waiting().single().nextScheduleTimeMillis).atZone(ist)

    @Test
    fun `the next check is the next nine in the morning`() {
        fun next(hour: Int, minute: Int) = DailyCheckSchedule.nextCheck(now.withHour(hour).withMinute(minute))
        assertEquals(now.withHour(9), next(8, 59))
        assertEquals(now.plusDays(1).withHour(9), next(9, 0))
        assertEquals(now.plusDays(1).withHour(9), next(23, 30))
    }

    @Test
    fun `there is one job while a feature needs it, and none otherwise`() = runTest {
        val settings = settings()
        val feature = Fake("one", needs = false)
        val schedule = schedule(settings, feature)
        schedule.refresh()
        assertTrue(waiting().isEmpty())
        feature.needs = true
        repeat(3) { schedule.refresh() }
        assertEquals(now.plusDays(1).withHour(9), nextTime())
        settings.setFeatureOn("one", false)
        schedule.refresh()
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `opening Copper doesn't push a late check to tomorrow`() = runTest {
        val schedule = schedule(settings(), Fake("one"))
        schedule.refresh()
        val planned = nextTime()
        now = planned.plusHours(2)
        schedule.refresh()
        assertEquals(planned, nextTime())
    }

    @Test
    fun `a run checks every feature that is on, survives a failure, and plans the next morning`() = runTest {
        val settings = settings()
        val failing = Fake("failing", fails = true)
        val on = Fake("on")
        val off = Fake("off")
        val idle = Fake("idle", needs = false)
        settings.setFeatureOn("off", false)
        val schedule = schedule(settings, failing, on, off, idle)
        schedule.refresh()
        now = nextTime().plusHours(3) // it ran late
        schedule.run()
        assertEquals(listOf(1, 1, 0, 0), listOf(failing, on, off, idle).map { it.checks })
        assertEquals(now.plusDays(1).withHour(9), nextTime())
    }
}
