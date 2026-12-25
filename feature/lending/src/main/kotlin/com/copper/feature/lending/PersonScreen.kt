package com.copper.feature.lending

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.SignedAmount
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.DebtEntry
import com.copper.core.model.DebtKind
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Person
import com.copper.core.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class Open { NOTHING, NAME, REMOVE, PICK, CASH, SHARE, CLEAR, REMINDER }

/** What the page can do, so the screen itself stays free of the database. */
internal class PersonActions(
    val back: () -> Unit = {},
    val rename: (String) -> Unit = {},
    val remove: () -> Unit = {},
    val openPayment: (Long) -> Unit = {},
    val addCash: (Money, Direction) -> Unit = { _, _ -> },
    val addShare: (Money, String) -> Unit = { _, _ -> },
    val clear: () -> Unit = {},
    val removeEntry: (DebtEntry) -> Unit = {},
    val setReminder: (LocalDate?) -> Unit = {},
)

@Composable
internal fun PersonRoute(navigator: AppNavigator, viewModel: LendingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val loaded = state ?: return
    // Removed: the page is closing.
    val person = loaded.records.people.firstOrNull { it.id == viewModel.personId } ?: return
    val mark = { payment: Long, id: Long -> navigator.open(SharedRoutes.lendingMark(payment, id)) }

    var canRemind by remember { mutableStateOf(true) }
    LaunchedEffect(person.remindOn) { canRemind = viewModel.canRemind() }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canRemind = it }

    PersonScreen(
        person = person,
        state = loaded,
        canRemind = canRemind,
        actions = PersonActions(
            back = navigator::back,
            rename = viewModel::rename,
            remove = { viewModel.remove(navigator::back) },
            openPayment = { mark(it, person.id) },
            addCash = { amount, direction -> viewModel.addCash(person, amount, direction, mark) },
            addShare = viewModel::addShare,
            clear = viewModel::clearBalance,
            removeEntry = viewModel::remove,
            setReminder = { day ->
                viewModel.setReminder(day)
                if (day != null && !viewModel.mayNotify()) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonScreen(person: Person, state: LendingState, canRemind: Boolean, actions: PersonActions) {
    val entries = state.records.entriesOf(person.id)
    val balance = state.records.balanceOf(person.id)
    var open by rememberSaveable { mutableStateOf(Open.NOTHING) }
    var removing by remember { mutableStateOf<DebtEntry?>(null) }
    val close = { open = Open.NOTHING }

    Column(Modifier.fillMaxSize()) {
        TopBar(person.name, actions.back) {
            IconButton(onClick = { open = Open.NAME }) {
                Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.lending_edit_name))
            }
            IconButton(onClick = { open = Open.REMOVE }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.lending_remove))
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "balance") {
                Text(balanceText(balance), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            }
            item(key = "actions") {
                FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { open = Open.PICK }) { Text(stringResource(R.string.lending_pick_payment)) }
                    OutlinedButton(onClick = { open = Open.CASH }) { Text(stringResource(R.string.lending_cash)) }
                    OutlinedButton(onClick = { open = Open.SHARE }) { Text(stringResource(R.string.lending_share)) }
                    if (balance != Money.ZERO) {
                        OutlinedButton(onClick = { open = Open.CLEAR }) { Text(stringResource(R.string.lending_clear)) }
                    }
                }
            }
            if (balance != Money.ZERO) {
                item(key = "reminder") { Reminder(person, state.today, canRemind, onSet = { open = Open.REMINDER }, onRemove = { actions.setReminder(null) }) }
            }
            item(key = "history") { SectionTitle(stringResource(R.string.lending_history)) }
            if (entries.isEmpty()) {
                item(key = "none") { Detail(stringResource(R.string.lending_history_empty), Modifier.padding(horizontal = 24.dp)) }
            }
            items(entries, key = { it.id }) { entry ->
                EntryLine(entry, state) {
                    val payment = entry.transactionId
                    if (payment != null) actions.openPayment(payment) else removing = entry
                }
            }
        }
    }

    when (open) {
        Open.NOTHING -> Unit
        Open.NAME -> NameDialog(
            title = stringResource(R.string.lending_edit_name),
            start = person.name,
            isTaken = { state.isTaken(it, except = person.id) },
            onSave = {
                close()
                actions.rename(it)
            },
            onDismiss = close,
        )
        Open.REMOVE -> if (balance != Money.ZERO) {
            AlertDialog(
                onDismissRequest = close,
                text = { Text(stringResource(R.string.lending_remove_open)) },
                confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.lending_ok)) } },
            )
        } else {
            ConfirmDialog(
                title = stringResource(R.string.lending_remove_title, person.name),
                body = stringResource(R.string.lending_remove_body),
                confirm = stringResource(R.string.lending_remove),
                onConfirm = {
                    close()
                    actions.remove()
                },
                onDismiss = close,
            )
        }
        Open.PICK -> PickDialog(person, state, balance, onDismiss = close) {
            close()
            actions.openPayment(it)
        }
        Open.CASH -> CashDialog(person, balance, onDismiss = close) { amount, direction ->
            close()
            actions.addCash(amount, direction)
        }
        Open.SHARE -> ShareDialog(person, balance, onDismiss = close) { amount, note ->
            close()
            actions.addShare(amount, note)
        }
        Open.CLEAR -> ConfirmDialog(
            title = stringResource(R.string.lending_clear_title, person.name),
            body = stringResource(R.string.lending_clear_body),
            confirm = stringResource(R.string.lending_clear),
            onConfirm = {
                close()
                actions.clear()
            },
            onDismiss = close,
        )
        Open.REMINDER -> ReminderDialog(state.today, onDismiss = close) {
            close()
            actions.setReminder(it)
        }
    }
    removing?.let { entry ->
        ConfirmDialog(
            title = stringResource(R.string.lending_entry_remove_title),
            body = stringResource(R.string.lending_entry_remove_body),
            confirm = stringResource(R.string.lending_remove),
            onConfirm = {
                removing = null
                actions.removeEntry(entry)
            },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun Reminder(person: Person, today: LocalDate, canRemind: Boolean, onSet: () -> Unit, onRemove: () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        val day = person.remindOn
        if (day == null || person.reminded) {
            if (day != null) Detail(stringResource(R.string.lending_reminder_given, day.shown(today)))
            TextButton(onClick = onSet, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.lending_remind)) }
            return@Column
        }
        Text(stringResource(R.string.lending_reminder_set, day.shown(today)))
        Detail(stringResource(if (canRemind) R.string.lending_reminder_detail else R.string.lending_reminder_off))
        TextButton(onClick = onRemove, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.lending_reminder_remove)) }
    }
}

@Composable
private fun EntryLine(entry: DebtEntry, state: LendingState, onClick: () -> Unit) {
    val title = when (entry.kind) {
        DebtKind.THEY_PAID -> R.string.lending_entry_share
        DebtKind.CLEARED -> R.string.lending_entry_cleared
        DebtKind.PAYMENT -> when {
            entry.isSpending -> R.string.lending_entry_paid_share
            entry.direction == Direction.DEBIT -> R.string.lending_entry_gave
            else -> R.string.lending_entry_got
        }
    }
    val date = entry.at.atZone(state.zone).toLocalDate().shown(state.today)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                entry.note?.let { stringResource(R.string.lending_entry_detail, it, date) } ?: date,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Green with a "+" only for money that really came in, as everywhere in Copper.
        if (entry.kind == DebtKind.PAYMENT) SignedAmount(entry.amount, entry.direction) else Text(entry.amount.format(), style = AmountType.Small)
    }
}

@Composable
private fun PickDialog(person: Person, state: LendingState, balance: Money, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val payments = remember(state, person) { paymentsToPick(state.payments, person.id, person.name, balance, state.records.links).take(MAX_CHOICES) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lending_pick_title, person.name)) },
        text = {
            if (payments.isEmpty()) Text(stringResource(R.string.lending_pick_none))
            LazyColumn {
                items(payments, key = { it.id }) { payment -> PickLine(payment, state) { onPick(payment.id) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lending_cancel)) } },
    )
}

@Composable
private fun PickLine(payment: Transaction, state: LendingState, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                payment.merchant ?: payment.note ?: stringResource(R.string.lending_no_name),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Detail(
                stringResource(
                    R.string.lending_entry_detail,
                    state.accounts.firstOrNull { it.id == payment.accountId }?.name.orEmpty(),
                    payment.occurredAt.atZone(state.zone).toLocalDate().shown(state.today),
                ),
            )
        }
        SignedAmount(payment.amount, payment.direction)
    }
}

@Composable
private fun CashDialog(person: Person, balance: Money, onDismiss: () -> Unit, onSave: (Money, Direction) -> Unit) {
    // Settling up is the likelier way: they give when they owe, you give otherwise.
    var direction by rememberSaveable { mutableStateOf(if (balance > Money.ZERO) Direction.CREDIT else Direction.DEBIT) }
    AmountDialog(
        title = stringResource(R.string.lending_cash_title, person.name),
        start = if (balance == Money.ZERO) "" else balance.size().toInput(),
        onDismiss = onDismiss,
        onSave = { onSave(it, direction) },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Direction.CREDIT to R.string.lending_they_gave, Direction.DEBIT to R.string.lending_i_gave).forEach { (which, label) ->
                FilterChip(selected = direction == which, onClick = { direction = which }, label = { Text(stringResource(label)) })
            }
        }
        Detail(stringResource(R.string.lending_cash_detail))
    }
}

@Composable
private fun ShareDialog(person: Person, balance: Money, onDismiss: () -> Unit, onSave: (Money, String) -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    AmountDialog(
        title = stringResource(R.string.lending_share_title, person.name),
        start = "",
        onDismiss = onDismiss,
        onSave = { onSave(it, note) },
    ) {
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(80) },
            label = { Text(stringResource(R.string.lending_share_for)) },
            singleLine = true,
        )
        Detail(stringResource(if (balance > Money.ZERO) R.string.lending_share_offset else R.string.lending_share_later))
    }
}

@Composable
private fun AmountDialog(title: String, start: String, onDismiss: () -> Unit, onSave: (Money) -> Unit, more: @Composable () -> Unit) {
    var text by rememberSaveable { mutableStateOf(start) }
    var showError by rememberSaveable { mutableStateOf(false) }
    val amount = Money.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            DialogColumn {
                AmountField(
                    value = text,
                    onChange = { text = it },
                    label = stringResource(R.string.lending_amount),
                    error = if (showError && amount == null) stringResource(R.string.lending_amount_error) else null,
                )
                more()
            }
        },
        confirmButton = {
            TextButton(onClick = { if (amount == null) showError = true else onSave(amount) }) { Text(stringResource(R.string.lending_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lending_cancel)) } },
    )
}

/** From tomorrow on: today's check, at about 9 in the morning, may be over. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDialog(today: LocalDate, onDismiss: () -> Unit, onChosen: (LocalDate) -> Unit) {
    val first = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    // The date picker works in UTC midnights; convert at the edges only.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = today.plusDays(7).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= first
            override fun isSelectableYear(year: Int) = year >= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onChosen(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.lending_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lending_cancel)) } },
    ) { DatePicker(state) }
}

private const val MAX_CHOICES = 60

@Preview(heightDp = 900)
@Composable
private fun PersonLight() = CopperTheme(darkTheme = false) {
    Surface { PersonScreen(previewState.records.people.first(), previewState, canRemind = true, PersonActions()) }
}

@Preview(heightDp = 900)
@Composable
private fun PersonDark() = CopperTheme(darkTheme = true) {
    Surface { PersonScreen(previewState.records.people.first().copy(remindOn = LocalDate.of(2027, 1, 20)), previewState, canRemind = false, PersonActions()) }
}
