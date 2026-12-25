package com.copper.feature.lending

import com.copper.core.database.LendingRecords
import com.copper.core.database.LendingRepository
import com.copper.core.feature.DailyChecks
import com.copper.core.model.Money
import com.copper.core.model.Person
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Shows the reminder. Kept apart so the rules in [LendingKeeper] can be tested without a phone. */
internal interface SettleReminder {
    /** Whether a reminder could reach you: the switch in Settings, and Android lets Copper notify. */
    suspend fun isOn(): Boolean

    fun send()

    fun cancel()
}

/** People to be reminded of on [today]: the day has come, something is still owed, and it wasn't given yet. */
internal fun LendingRecords.remindersDue(today: LocalDate): List<Person> = people.filter { person ->
    val day = person.remindOn
    day != null && !today.isBefore(day) && !person.reminded && balanceOf(person.id) != Money.ZERO
}

/** Makes changes and keeps reminders in step with them. Reminders are given when the daily job asks, never on a timer. */
@Singleton
internal class LendingKeeper(
    private val lending: LendingRepository,
    private val reminder: SettleReminder,
    private val daily: DailyChecks,
    private val clock: () -> Clock,
) {
    @Inject
    constructor(lending: LendingRepository, reminder: LendingNotifications, daily: DailyChecks) :
        this(lending, reminder, daily, Clock::systemDefaultZone)

    /** One notification, however many people it is about. */
    suspend fun checkReminders() {
        if (!reminder.isOn()) return
        dropSettledReminders()
        val due = lending.records().remindersDue(LocalDate.now(clock()))
        if (due.isEmpty()) return
        reminder.send()
        due.forEach { lending.markReminded(it.id) }
    }

    /** Whether there is a reminder still to give. */
    suspend fun isWaiting(): Boolean = lending.records().people.any { it.remindOn != null && !it.reminded }

    suspend fun <T> change(block: suspend LendingRepository.() -> T): T {
        val result = lending.block()
        dropSettledReminders()
        // The daily job exists only while there is something to look at.
        daily.refresh()
        return result
    }

    /** Once nothing is owed, an old day must not remind you of the next loan. */
    private suspend fun dropSettledReminders() {
        val records = lending.records()
        val (settled, open) = records.people.filter { it.remindOn != null }.partition { records.balanceOf(it.id) == Money.ZERO }
        settled.forEach { lending.setReminder(it.id, null) }
        if (settled.isNotEmpty() && open.none { it.reminded }) reminder.cancel()
    }
}
