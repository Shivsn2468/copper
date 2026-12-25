package com.copper.feature.lending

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.copper.core.database.LendingRecords
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.CopperTheme
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.DebtEntry
import com.copper.core.model.DebtKind
import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Person
import com.copper.core.model.RepaymentQuestion
import com.copper.core.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun PeopleRoute(navigator: AppNavigator, viewModel: LendingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let {
        PeopleScreen(
            state = it,
            onBack = navigator::back,
            onOpen = { id -> navigator.open(LendingFeature.person(id)) },
            onAdd = viewModel::addPerson,
            onBringBack = viewModel::bringBack,
            onAnswer = { question, yes ->
                viewModel.answer(question, yes) { payment, person -> navigator.open(SharedRoutes.lendingMark(payment, person)) }
            },
        )
    }
}

@Composable
internal fun PeopleScreen(
    state: LendingState,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: (String) -> Unit,
    onBringBack: (Long) -> Unit,
    onAnswer: (RepaymentQuestion, Boolean) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val (hidden, shown) = state.records.people.partition { it.hidden }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.lending_title), onBack)
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(state.questions, key = { "question-${it.transaction.id}" }) { QuestionCard(it, state, onAnswer) }

            if (shown.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.lending_empty_title), style = MaterialTheme.typography.titleMedium)
                        Detail(stringResource(R.string.lending_empty_body))
                    }
                }
            } else {
                item(key = "totals") { Totals(state.records) }
                item(key = "people") { SectionTitle(stringResource(R.string.lending_people)) }
            }
            items(shown, key = { "person-${it.id}" }) { PersonLine(it, state.records.balanceOf(it.id), onOpen) }
            item(key = "add") {
                Button(onClick = { adding = true }, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    Text(stringResource(R.string.lending_add_person))
                }
            }

            if (hidden.isNotEmpty()) {
                item(key = "hidden") { SectionTitle(stringResource(R.string.lending_hidden)) }
                items(hidden, key = { "hidden-${it.id}" }) { person ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(person.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onBringBack(person.id) }) { Text(stringResource(R.string.lending_bring_back)) }
                    }
                }
            }
        }
    }

    if (adding) {
        NameDialog(
            title = stringResource(R.string.lending_add_person),
            start = "",
            isTaken = state::isTaken,
            onSave = {
                adding = false
                onAdd(it)
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun Totals(records: LendingRecords) {
    val (owed, owing) = records.totals()
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(R.string.lending_owed_to_you to owed, R.string.lending_you_owe to owing).forEach { (label, amount) ->
            Column(Modifier.weight(1f)) {
                Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(amount.format(), style = AmountType.Medium)
            }
        }
    }
}

@Composable
private fun PersonLine(person: Person, balance: Money, onOpen: (Long) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpen(person.id) }
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Text(person.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Detail(balanceText(balance))
    }
}

/** Copper asks; nothing changes until you answer (the owner's choice, D-105). */
@Composable
internal fun QuestionCard(question: RepaymentQuestion, state: LendingState, onAnswer: (RepaymentQuestion, Boolean) -> Unit) {
    val payment = question.transaction
    val received = payment.direction == Direction.CREDIT
    val date = payment.occurredAt.atZone(state.zone).toLocalDate().shown(state.today)
    val name = payment.merchant
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (received) R.string.lending_question_in else R.string.lending_question_out, question.person.name),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                when {
                    name == null -> stringResource(
                        R.string.lending_question_no_name,
                        payment.amount.format(),
                        state.accounts.firstOrNull { it.id == payment.accountId }?.name.orEmpty(),
                        date,
                    )
                    received -> stringResource(R.string.lending_question_from, payment.amount.format(), name, date)
                    else -> stringResource(R.string.lending_question_to, payment.amount.format(), name, date)
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = { onAnswer(question, false) }) { Text(stringResource(R.string.lending_no)) }
                Button(onClick = { onAnswer(question, true) }) { Text(stringResource(R.string.lending_yes)) }
            }
        }
    }
}

internal val previewState = run {
    val at = Instant.parse("2027-01-02T06:00:00Z")
    val people = listOf(Person(1, "Asha"), Person(2, "Ravi"), Person(3, "Meera"), Person(4, "Old Friend", hidden = true))
    val payment = Transaction(9, Money(500_00), Direction.CREDIT, DefaultAccount.KOTAK.id, null, at.plusSeconds(86_400), "ASHA TEST")
    LendingState(
        today = LocalDate.of(2027, 1, 5),
        zone = ZoneId.of("Asia/Kolkata"),
        records = LendingRecords(
            people = people,
            entries = listOf(
                DebtEntry(4, 1, DebtKind.PAYMENT, Money(300_00), Direction.DEBIT, at.plusSeconds(60), 8, note = "Test Dhaba"),
                DebtEntry(3, 1, DebtKind.PAYMENT, Money(1_200_00), Direction.DEBIT, at, 7, note = "ASHA TEST"),
                DebtEntry(2, 2, DebtKind.THEY_PAID, Money(250_00), Direction.CREDIT, at, note = "Cinema"),
            ),
            links = emptyMap(),
            rejected = emptySet(),
        ),
        questions = listOf(RepaymentQuestion(people.first(), payment)),
        accounts = DefaultAccount.entries.map { it.toAccount() },
        payments = listOf(payment),
    )
}

@Preview(heightDp = 900)
@Composable
private fun PeopleLight() = CopperTheme(darkTheme = false) { Surface { PeopleScreen(previewState, {}, {}, {}, {}, { _, _ -> }) } }

@Preview(heightDp = 900)
@Composable
private fun PeopleDark() = CopperTheme(darkTheme = true) { Surface { PeopleScreen(previewState, {}, {}, {}, {}, { _, _ -> }) } }
