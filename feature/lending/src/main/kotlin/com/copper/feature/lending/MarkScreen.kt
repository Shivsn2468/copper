package com.copper.feature.lending

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.CopperTheme
import com.copper.core.feature.AppNavigator
import com.copper.core.model.Debts
import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Sorting
import com.copper.core.model.Transaction
import java.time.Instant

@Composable
internal fun MarkRoute(navigator: AppNavigator, viewModel: MarkViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val step by viewModel.step.collectAsStateWithLifecycle()

    LaunchedEffect(step) {
        if (step == MarkStep.Done) navigator.back()
    }
    if (step == MarkStep.Missing) {
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.lending_mark_title), navigator::back)
            Text(stringResource(R.string.lending_mark_missing), Modifier.padding(24.dp))
        }
        return
    }
    state?.let {
        MarkScreen(
            state = it,
            onBack = navigator::back,
            onChange = viewModel::change,
            onAddPerson = viewModel::addPerson,
            onSave = viewModel::save,
            onTakeOff = viewModel::takeOff,
        )
    }
    (step as? MarkStep.AskOwnAccount)?.let { ask ->
        ConfirmDialog(
            title = stringResource(R.string.lending_own_title, ask.payee),
            body = stringResource(R.string.lending_own_body),
            confirm = stringResource(R.string.lending_own_yes),
            onConfirm = { viewModel.answerOwnAccount(ask.payee, stop = true) },
            onDismiss = { viewModel.answerOwnAccount(ask.payee, stop = false) },
            dismiss = stringResource(R.string.lending_own_no),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MarkScreen(
    state: MarkState,
    onBack: () -> Unit,
    onChange: ((MarkForm) -> MarkForm) -> Unit,
    onAddPerson: (String) -> Unit,
    onSave: () -> Unit,
    onTakeOff: () -> Unit,
) {
    val form = state.form
    val histories = state.histories
    // Someone hidden is shown only if this payment is marked with them already.
    val people = state.records.people.filter { !it.hidden || it.id in form.chosen }
    val received = form.direction == Direction.CREDIT
    var adding by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(stringResource(R.string.lending_mark_title), onBack)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(paymentText(state.payment), style = MaterialTheme.typography.titleLarge)

            Section(R.string.lending_mark_who) {
                people.forEach { person ->
                    FilterChip(
                        selected = person.id in form.chosen,
                        onClick = { onChange { it.toggle(person.id, histories[person.id].orEmpty()) } },
                        label = { Text(person.name) },
                    )
                }
                AssistChip(
                    onClick = { adding = true },
                    label = { Text(stringResource(R.string.lending_mark_new)) },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                )
            }

            if (form.chosen.isNotEmpty()) {
                if (received) ReceivedChoice(form, histories[form.chosen.single()].orEmpty().let(Debts::balance), onChange) else SplitChoice(form, onChange)

                form.chosen.forEach { id ->
                    val name = people.firstOrNull { it.id == id }?.name.orEmpty()
                    AmountField(
                        value = form.typed[id].orEmpty(),
                        onChange = { text -> onChange { it.type(id, text) } },
                        label = stringResource(R.string.lending_mark_part, name),
                        error = if (form.partOf(id) == null) stringResource(R.string.lending_amount_error) else null,
                    )
                }

                val share = form.shareIn(histories)
                if (share > Money.ZERO) CountShare(form, share, onChange)
                if (form.tooMuch) {
                    Text(stringResource(R.string.lending_mark_too_much), color = MaterialTheme.colorScheme.error)
                } else if (form.isValid) {
                    Outcome(state, people.associate { it.id to it.name }, share)
                }
            }
            if (state.isMarked) OutlinedButton(onClick = onTakeOff) { Text(stringResource(R.string.lending_mark_off)) }
        }
        Button(
            onClick = onSave,
            enabled = form.isValid,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        ) { Text(stringResource(R.string.lending_save)) }
    }

    if (adding) {
        NameDialog(
            title = stringResource(R.string.lending_add_person),
            start = "",
            isTaken = { name -> state.records.people.any { Sorting.payeeKey(it.name) == Sorting.payeeKey(name) } },
            onSave = {
                adding = false
                onAddPerson(it)
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun SplitChoice(form: MarkForm, onChange: ((MarkForm) -> MarkForm) -> Unit) = Section(R.string.lending_mark_how) {
    listOf(false to R.string.lending_mark_all, true to R.string.lending_mark_split).forEach { (withMe, label) ->
        FilterChip(selected = form.withMe == withMe, onClick = { onChange { it.withMe(withMe) } }, label = { Text(stringResource(label)) })
    }
}

/** They sent more than they owed: is the rest yours, or do you owe it back now? */
@Composable
private fun ReceivedChoice(form: MarkForm, owed: Money, onChange: ((MarkForm) -> MarkForm) -> Unit) {
    if (owed <= Money.ZERO || form.amount <= owed) return
    val person = form.chosen.single()
    Section(R.string.lending_mark_how) {
        listOf(owed to R.string.lending_mark_only_owed, form.amount to R.string.lending_mark_whole).forEach { (part, label) ->
            FilterChip(
                selected = form.partOf(person) == part,
                onClick = { onChange { it.type(person, part.toInput()) } },
                label = { Text(stringResource(label, part.format())) },
            )
        }
    }
}

@Composable
private fun CountShare(form: MarkForm, share: Money, onChange: ((MarkForm) -> MarkForm) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = form.countShare, role = Role.Switch, onValueChange = { on -> onChange { it.copy(countShare = on) } }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.lending_mark_count_share, share.format()))
            Detail(stringResource(R.string.lending_mark_count_share_detail))
        }
        Switch(checked = form.countShare, onCheckedChange = null)
    }
}

/** In plain words: what still counts, and where it leaves you with each person. */
@Composable
private fun Outcome(state: MarkState, names: Map<Long, String>, share: Money) {
    val form = state.form
    val counts = form.left > Money.ZERO
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            form.direction == Direction.CREDIT && counts -> Text(stringResource(R.string.lending_mark_rest_income, form.left.format()))
            form.direction == Direction.CREDIT -> Text(stringResource(R.string.lending_mark_none_income))
            counts -> Text(stringResource(R.string.lending_mark_your_share, form.left.format()))
            // The switch above already says what counts.
            share > Money.ZERO && form.countShare -> Unit
            else -> Text(stringResource(R.string.lending_mark_none_yours))
        }
        form.chosen.forEach { id ->
            val after = form.balanceAfter(id, state.histories[id].orEmpty())
            val name = names[id].orEmpty()
            Detail(
                when {
                    after > Money.ZERO -> stringResource(R.string.lending_after_owes, name, after.format())
                    after < Money.ZERO -> stringResource(R.string.lending_after_you_owe, name, after.size().format())
                    else -> stringResource(R.string.lending_after_settled, name)
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(label: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

private val previewMark = run {
    val payment = Transaction(20, Money(1_200_00), Direction.DEBIT, DefaultAccount.KOTAK.id, null, Instant.parse("2027-01-05T06:00:00Z"), "Test Dhaba")
    val form = MarkForm(payment.amount, payment.direction).toggle(1, emptyList()).toggle(2, emptyList())
    MarkState(payment, form, previewState.records, isMarked = true)
}

@Preview(heightDp = 900)
@Composable
private fun MarkLight() = CopperTheme(darkTheme = false) { Surface { MarkScreen(previewMark, {}, {}, {}, {}, {}) } }

@Preview(heightDp = 900)
@Composable
private fun MarkDark() = CopperTheme(darkTheme = true) { Surface { MarkScreen(previewMark, {}, {}, {}, {}, {}) } }
