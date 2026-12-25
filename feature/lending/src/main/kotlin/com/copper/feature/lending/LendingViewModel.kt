package com.copper.feature.lending

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.LedgerRepository
import com.copper.core.database.LendingRecords
import com.copper.core.database.LendingRepository
import com.copper.core.model.Account
import com.copper.core.model.DebtEntry
import com.copper.core.model.Debts
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Person
import com.copper.core.model.RepaymentQuestion
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import com.copper.core.model.cashAccountId
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

internal data class LendingState(
    val today: LocalDate,
    val zone: ZoneId,
    val records: LendingRecords,
    val questions: List<RepaymentQuestion>,
    val accounts: List<Account>,
    /** Every payment, for picking one on a person's page. */
    val payments: List<Transaction>,
) {
    fun isTaken(name: String, except: Long = 0): Boolean =
        records.people.any { it.id != except && Sorting.payeeKey(it.name) == Sorting.payeeKey(name) }
}

/** Shared by the list of people and one person's page, which each have their own copy. */
@HiltViewModel
internal class LendingViewModel @Inject constructor(
    lending: LendingRepository,
    ledger: LedgerRepository,
    private val keeper: LendingKeeper,
    private val reminder: LendingNotifications,
    @param:ApplicationContext private val context: Context,
    saved: SavedStateHandle,
) : ViewModel() {
    /** The person whose page is open; unused on the list. */
    val personId: Long = saved[LendingFeature.PERSON_ARG] ?: 0

    /** Null until the first read from the database. */
    val state: StateFlow<LendingState?> = combine(
        lending.observe(),
        lending.observeQuestions(),
        ledger.observeAccounts(),
        ledger.observeTransactionsBetween(Instant.EPOCH, Instant.ofEpochMilli(Long.MAX_VALUE)),
    ) { records, questions, accounts, payments ->
        val zone = ZoneId.systemDefault()
        LendingState(LocalDate.now(zone), zone, records, questions, accounts, payments)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun addPerson(name: String) = act { keeper.change { addPerson(name) } }

    fun rename(name: String) = act { keeper.change { rename(personId, name) } }

    fun remove(then: () -> Unit) = act {
        keeper.change { removePerson(personId) }
        then()
    }

    fun bringBack(id: Long) = act { keeper.change { bringBack(id) } }

    /** [choose] opens the marking screen when the payment is more than what was owed, because the rest is yours to decide. */
    fun answer(question: RepaymentQuestion, yes: Boolean, choose: (paymentId: Long, personId: Long) -> Unit) = act {
        val payment = question.transaction
        if (!yes) return@act keeper.change { reject(payment.id) }
        val history = history(question.person.id)
        if (payment.amount > Debts.balance(history).size()) return@act choose(payment.id, question.person.id)
        keeper.change { mark(payment.id, Debts.parts(question.person.id, payment.amount, payment.direction, history)) }
    }

    /** Saves a cash payment and its mark. If they gave more than they owed, [choose] asks about the rest. */
    fun addCash(person: Person, amount: Money, direction: Direction, choose: (paymentId: Long, personId: Long) -> Unit) = act {
        val current = state.value ?: return@act
        val history = history(person.id)
        val part = Debts.suggested(amount, direction, history)
        val cash = Transaction(
            amount = amount,
            direction = direction,
            accountId = current.accounts.cashAccountId(),
            categoryId = null,
            occurredAt = Instant.now(),
            merchant = person.name,
        )
        val id = keeper.change { addMarked(cash, Debts.parts(person.id, part, direction, history)) }
        if (part < amount) choose(id, person.id)
    }

    fun addShare(amount: Money, note: String) = act { keeper.change { addShare(personId, amount, note, Instant.now()) } }

    fun clearBalance() = act { keeper.change { clear(personId, Instant.now()) } }

    fun remove(entry: DebtEntry) = act { keeper.change { remove(entry) } }

    fun setReminder(on: LocalDate?) = act { keeper.change { setReminder(personId, on) } }

    /** Android's permission to notify, asked for only when you set a reminder. */
    fun mayNotify(): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Whether a reminder would show: also false when notifications are blocked in Android's settings. */
    suspend fun canRemind(): Boolean = reminder.isOn()

    private fun history(personId: Long): List<DebtEntry> = state.value?.records?.entriesOf(personId).orEmpty()

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

/** How much, whichever way it goes. */
internal fun Money.size(): Money = if (this < Money.ZERO) Money.ZERO - this else this
