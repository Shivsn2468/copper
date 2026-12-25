package com.copper.tracker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.copper.core.feature.DailyChecks
import com.copper.core.feature.FeatureCatalog
import com.copper.core.feature.FeatureEntry
import com.copper.core.feature.hasAccess
import com.copper.core.settings.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Copper's one daily job (D-100). Android starts it at about 9 in the morning, or later if the phone
 * is off or saving battery. It asks each feature that needs it to look at its dates, sets the next
 * morning, and ends. With nothing to look at, there is no job at all.
 */
@Singleton
class DailyCheckSchedule(
    private val context: Context,
    private val catalog: FeatureCatalog,
    private val settings: SettingsRepository,
    private val clock: () -> Clock,
) : DailyChecks {
    @Inject
    constructor(@ApplicationContext context: Context, catalog: FeatureCatalog, settings: SettingsRepository) :
        this(context, catalog, settings, Clock::systemDefaultZone)

    private val lock = Mutex()

    /** Starts or stops the job. One that is already waiting keeps its time, so a late check isn't skipped. */
    override suspend fun refresh() = schedule(ExistingPeriodicWorkPolicy.KEEP)

    /** The job itself. A feature that fails doesn't stop the others; it is asked again tomorrow. */
    internal suspend fun run() {
        for (feature in featuresToCheck()) {
            try {
                feature.onDailyCheck(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nothing is logged: a message could hold a bill's name.
            }
        }
        schedule(ExistingPeriodicWorkPolicy.UPDATE)
    }

    private suspend fun schedule(policy: ExistingPeriodicWorkPolicy) = lock.withLock {
        val work = WorkManager.getInstance(context)
        if (featuresToCheck().isEmpty()) {
            work.cancelUniqueWork(NAME)
            return@withLock
        }
        // A fixed time each morning; a plain 24 hours would drift later with every late run.
        val next = nextCheck(ZonedDateTime.now(clock())).toInstant().toEpochMilli()
        val request = PeriodicWorkRequestBuilder<DailyCheckWorker>(Duration.ofDays(1)).setNextScheduleTimeOverride(next).build()
        work.enqueueUniquePeriodicWork(NAME, policy, request)
        Unit
    }

    private suspend fun featuresToCheck(): List<FeatureEntry> {
        val off = settings.switchedOffFeatures.first()
        return catalog.features.filter { it.id !in off && it.hasAccess(context) && it.needsDailyCheck(context) }
    }

    internal companion object {
        const val NAME = "daily_check"
        val TIME: LocalTime = LocalTime.of(9, 0)

        /** The next 9 in the morning after [now]. */
        fun nextCheck(now: ZonedDateTime): ZonedDateTime {
            val today = now.toLocalDate().atTime(TIME).atZone(now.zone)
            return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(TIME).atZone(now.zone)
        }
    }
}

/** What Android starts. It is made by WorkManager, not Hilt, so it asks for what it needs here. */
class DailyCheckWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        EntryPointAccessors.fromApplication(applicationContext, DailyCheckDependencies::class.java).dailyCheckSchedule().run()
        return Result.success()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DailyCheckDependencies {
    fun dailyCheckSchedule(): DailyCheckSchedule
}
