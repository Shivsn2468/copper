package com.copper.feature.bills

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.CategoryIcon
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.feature.AppNavigator
import com.copper.core.model.Bill
import com.copper.core.model.BillMonth
import com.copper.core.model.BillStatus
import com.copper.core.model.Category
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Repeats
import com.copper.core.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMMM", IndianEnglish)
private val DAY_AND_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", IndianEnglish)

/** "5 January", with the year when it isn't this one. */
internal fun LocalDate.shown(today: LocalDate): String = (if (year == today.year) DAY else DAY_AND_YEAR).format(this)

@Composable
internal fun BillsRoute(navigator: AppNavigator, viewModel: BillsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val checked by viewModel.checked.collectAsStateWithLifecycle()
    state?.let {
        BillsScreen(
            state = it,
            checked = checked,
            onBack = navigator::back,
            onAdd = { navigator.open(BillsFeature.editor()) },
            onOpen = { id -> navigator.open(BillsFeature.editor(id)) },
            onConfirm = viewModel::confirm,
            onDismiss = viewModel::dismiss,
            onBringBack = viewModel::bringBack,
            onAnswer = viewModel::answer,
            onMarkPaid = viewModel::markPaid,
            onCheckNow = viewModel::checkNow,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BillsScreen(
    state: BillsState,
    checked: CheckResult?,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onConfirm: (Suggestion) -> Unit,
    onDismiss: (Suggestion) -> Unit,
    onBringBack: (String) -> Unit,
    onAnswer: (Match, Boolean) -> Unit,
    onMarkPaid: (BillStatus, Transaction?) -> Unit,
    onCheckNow: () -> Unit,
) {
    var paying by rememberSaveable { mutableStateOf(BillsFeature.NEW_BILL) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.bills_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.bills_back))
                }
            },
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(state.questions, key = { "question-${it.bill.id}" }) { Question(it, state, onAnswer) }

            if (state.bills.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.bills_empty_title), style = MaterialTheme.typography.titleMedium)
                        Detail(stringResource(R.string.bills_empty_body))
                    }
                }
            } else {
                item(key = "yours") { SectionTitle(stringResource(R.string.bills_yours)) }
            }
            items(state.bills, key = { "bill-${it.status.bill.id}" }) { line ->
                BillRow(line, state, onClick = { onOpen(line.status.bill.id) }, onMarkPaid = { paying = line.status.bill.id })
            }
            item(key = "add") {
                Button(onClick = onAdd, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    Text(stringResource(R.string.bills_add))
                }
            }

            if (state.suggestions.isNotEmpty()) {
                item(key = "suggested") {
                    SectionTitle(stringResource(R.string.bills_suggested))
                    Detail(stringResource(R.string.bills_suggested_detail), Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp))
                }
                items(state.suggestions, key = { "suggestion-${it.key}-${it.amount.paise}" }) {
                    SuggestionCard(it, state, onConfirm, onDismiss)
                }
            }

            if (state.dismissed.isNotEmpty()) {
                item(key = "dismissed") { SectionTitle(stringResource(R.string.bills_dismissed)) }
                items(state.dismissed.entries.toList(), key = { "dismissed-${it.key}" }) { (key, name) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onBringBack(key) }) { Text(stringResource(R.string.bills_bring_back)) }
                    }
                }
            }

            if (state.bills.isNotEmpty()) {
                item(key = "check") { CheckNow(checked, onCheckNow) }
            }
        }
    }

    state.bills.firstOrNull { it.status.bill.id == paying }?.let { line ->
        PaidDialog(
            line = line,
            state = state,
            onChosen = {
                paying = BillsFeature.NEW_BILL
                onMarkPaid(line.status, it)
            },
            onDismiss = { paying = BillsFeature.NEW_BILL },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun Detail(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
private fun BillRow(line: BillLine, state: BillsState, onClick: () -> Unit, onMarkPaid: () -> Unit) {
    val bill = line.status.bill
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CategoryIcon(bill.categoryId?.let(state.categories::get))
        Column(Modifier.weight(1f)) {
            Text(bill.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = dueText(line.status, state.today),
                style = MaterialTheme.typography.bodyMedium,
                color = if (line.status.isLate(state.today)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!line.status.isPaid) {
                TextButton(onClick = onMarkPaid, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.bills_mark_paid)) }
            }
        }
        Text(bill.amount?.format() ?: stringResource(R.string.bills_amount_varies), style = AmountType.Small)
    }
}

private fun BillStatus.isLate(today: LocalDate) = !isPaid && nextDue.isBefore(today)

@Composable
internal fun dueText(status: BillStatus, today: LocalDate): String {
    val due = status.nextDue
    val paidOn = status.record?.paidOn
    return when {
        paidOn != null -> stringResource(R.string.bills_paid_next, paidOn.shown(today), due.shown(today))
        due.isBefore(today) -> stringResource(R.string.bills_was_due, due.shown(today))
        due == today -> stringResource(R.string.bills_due_today)
        due == today.plusDays(1) -> stringResource(R.string.bills_due_tomorrow)
        else -> stringResource(R.string.bills_due, due.shown(today))
    }
}

@Composable
private fun SuggestionCard(suggestion: Suggestion, state: BillsState, onConfirm: (Suggestion) -> Unit, onDismiss: (Suggestion) -> Unit) {
    val every = if (suggestion.repeats == Repeats.MONTHLY) R.string.bills_every_month else R.string.bills_every_year
    val confirmLabel = stringResource(R.string.bills_confirm_label, suggestion.name)
    val dismissLabel = stringResource(R.string.bills_dismiss_label, suggestion.name)
    AskCard(
        category = suggestion.latest.categoryId?.let(state.categories::get),
        title = suggestion.name,
        detail = stringResource(every, suggestion.amount.format()) + "\n" + pluralStringResource(
            R.plurals.bills_seen,
            suggestion.payments,
            suggestion.payments,
            suggestion.latestOn.shown(state.today),
        ),
    ) {
        OutlinedButton(onClick = { onDismiss(suggestion) }, Modifier.semantics { contentDescription = dismissLabel }) {
            Text(stringResource(R.string.bills_dismiss))
        }
        Button(onClick = { onConfirm(suggestion) }, Modifier.semantics { contentDescription = confirmLabel }) {
            Text(stringResource(R.string.bills_confirm))
        }
    }
}

@Composable
private fun Question(question: Match, state: BillsState, onAnswer: (Match, Boolean) -> Unit) {
    val payment = question.transaction
    AskCard(
        category = question.bill.categoryId?.let(state.categories::get),
        title = stringResource(R.string.bills_question, question.bill.name),
        detail = stringResource(
            R.string.bills_question_detail,
            payment.amount.format(),
            payment.merchant.orEmpty(),
            payment.occurredAt.atZone(state.zone).toLocalDate().shown(state.today),
        ),
    ) {
        OutlinedButton(onClick = { onAnswer(question, false) }) { Text(stringResource(R.string.bills_no)) }
        Button(onClick = { onAnswer(question, true) }) { Text(stringResource(R.string.bills_yes)) }
    }
}

@Composable
private fun AskCard(category: Category?, title: String, detail: String, buttons: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CategoryIcon(category)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Detail(detail)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { buttons() }
        }
    }
}

@Composable
private fun CheckNow(checked: CheckResult?, onCheckNow: () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = onCheckNow) { Text(stringResource(R.string.bills_check_now)) }
        Detail(
            when (checked) {
                null -> stringResource(R.string.bills_check_detail)
                CheckResult.NotAllowed -> stringResource(R.string.bills_check_off)
                is CheckResult.Shown -> if (checked.count == 0) {
                    stringResource(R.string.bills_check_none)
                } else {
                    pluralStringResource(R.plurals.bills_check_shown, checked.count, checked.count)
                }
            },
        )
    }
}

/** Which payment settled the bill? Picking one also teaches Copper whom this bill is paid to. */
@Composable
internal fun PaidDialog(line: BillLine, state: BillsState, onChosen: (Transaction?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bills_paid_how)) },
        text = {
            LazyColumn {
                item(key = "other") {
                    Text(
                        text = stringResource(R.string.bills_paid_other),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClick = { onChosen(null) })
                            .padding(vertical = 12.dp),
                    )
                }
                items(line.choices, key = { it.id }) { payment ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClick = { onChosen(payment) })
                            .padding(vertical = 12.dp),
                    ) {
                        Text(paymentText(payment), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Detail(payment.occurredAt.atZone(state.zone).toLocalDate().shown(state.today))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.bills_cancel)) } },
    )
}

@Composable
internal fun paymentText(payment: Transaction): String = stringResource(
    R.string.bills_paid_choice,
    payment.amount.format(),
    payment.merchant ?: payment.note ?: stringResource(R.string.bills_no_name),
)

private val previewState = run {
    val today = LocalDate.of(2027, 1, 3)
    val january = YearMonth.of(2027, 1)
    val rent = Bill(1, "Rent", Money(10_000_00), from = january, dueDay = 5, categoryId = DefaultCategory.RENT.id)
    val power = Bill(2, "Electricity", null, amountChanges = true, from = january, dueDay = 2, categoryId = DefaultCategory.BILLS.id)
    val music = Bill(3, "Test Music", Money(119_00), from = january, dueDay = 1, categoryId = DefaultCategory.ENTERTAINMENT.id)
    val payment = Transaction(9, Money(299_00), Direction.DEBIT, 1, DefaultCategory.HEALTH.id, Instant.parse("2027-01-02T06:00:00Z"), "Test Gym")
    BillsState(
        today = today,
        zone = ZoneId.of("Asia/Kolkata"),
        bills = listOf(
            BillLine(BillStatus(power, january, null), null, emptyList()),
            BillLine(BillStatus(rent, january, null), null, emptyList()),
            BillLine(BillStatus(music, january, BillMonth(3, january, paidOn = LocalDate.of(2027, 1, 1))), null, emptyList()),
        ),
        suggestions = listOf(Suggestion("test gym", "Test Gym", Money(299_00), Repeats.MONTHLY, 2, 3, payment, LocalDate.of(2027, 1, 2))),
        questions = listOf(Match(rent, january, payment)),
        dismissed = mapOf("test shop" to "Test Shop"),
        categories = DefaultCategory.entries.map { it.toCategory() }.associateBy { it.id },
    )
}

@Composable
private fun PreviewScreen() = Surface { BillsScreen(previewState, null, {}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}) }

@Preview(heightDp = 1100)
@Composable
private fun BillsLight() = CopperTheme(darkTheme = false) { PreviewScreen() }

@Preview(heightDp = 1100)
@Composable
private fun BillsDark() = CopperTheme(darkTheme = true) { PreviewScreen() }
