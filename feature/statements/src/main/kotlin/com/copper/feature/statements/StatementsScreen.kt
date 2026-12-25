package com.copper.feature.statements

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.designsystem.SignedAmount
import com.copper.core.feature.AppNavigator
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", IndianEnglish)
private val WHEN = DateTimeFormatter.ofPattern("d MMM, h:mm a", IndianEnglish)

private fun Instant.shown(): String = WHEN.format(atZone(INDIA))

@Composable
internal fun StatementsRoute(navigator: AppNavigator, viewModel: StatementsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), viewModel::open)
    StatementsScreen(
        state = state,
        onBack = navigator::back,
        onChoose = {
            try {
                // Every kind of file: phones don't agree on what kind a CSV file is.
                choose.launch(arrayOf("*/*"))
            } catch (e: ActivityNotFoundException) {
                viewModel.noPicker()
            }
        },
        onTick = viewModel::tick,
        onAdd = viewModel::add,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatementsScreen(
    state: StatementsState,
    onBack: () -> Unit,
    onChoose: () -> Unit,
    onTick: (StatementRow, Boolean) -> Unit,
    onAdd: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.statements_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.statements_back))
                }
            },
        )
        when (state) {
            is StatementsState.Choose -> Page {
                state.problem?.let { Status(stringResource(it)) }
                Text(stringResource(R.string.statements_intro))
                Detail(stringResource(R.string.statements_how))
                Button(onClick = onChoose) { Text(stringResource(R.string.statements_choose)) }
                Detail(stringResource(R.string.statements_private))
            }
            StatementsState.Reading -> Page { Status(stringResource(R.string.statements_reading), busy = true) }
            StatementsState.Adding -> Page { Status(stringResource(R.string.statements_adding), busy = true) }
            is StatementsState.Added -> Page {
                Status(pluralStringResource(R.plurals.statements_added, state.count, state.count))
                Detail(stringResource(R.string.statements_added_detail))
                OutlinedButton(onClick = onChoose) { Text(stringResource(R.string.statements_choose_another)) }
            }
            is StatementsState.Review -> Review(state, onChoose, onTick, onAdd)
        }
    }
}

@Composable
private fun Review(state: StatementsState.Review, onChoose: () -> Unit, onTick: (StatementRow, Boolean) -> Unit, onAdd: () -> Unit) {
    val found = state.found
    val nothing = found.new.isEmpty() && found.doubtful.isEmpty()
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.statements_period, DAY.format(state.first), DAY.format(state.last)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(pluralStringResource(R.plurals.statements_saved, found.saved.size, found.saved.size))
                    if (nothing) Status(stringResource(R.string.statements_nothing_new))
                }
            }
            if (found.new.isNotEmpty()) {
                item { Section(stringResource(R.string.statements_new, found.new.size), stringResource(R.string.statements_new_detail)) }
                items(found.new, key = { it.number }) { row -> PaymentRow(row, row in state.chosen, null) { onTick(row, it) } }
            }
            if (found.doubtful.isNotEmpty()) {
                item { Section(stringResource(R.string.statements_doubtful, found.doubtful.size), stringResource(R.string.statements_doubtful_detail)) }
                items(found.doubtful, key = { it.row.number }) { doubtful ->
                    PaymentRow(doubtful.row, doubtful.row in state.chosen, doubtful.reason()) { onTick(doubtful.row, it) }
                }
            }
        }
        Surface(tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                if (nothing) {
                    OutlinedButton(onClick = onChoose) { Text(stringResource(R.string.statements_choose_another)) }
                } else {
                    Button(onClick = onAdd, enabled = state.chosen.isNotEmpty()) {
                        Text(pluralStringResource(R.plurals.statements_add, state.chosen.size, state.chosen.size))
                    }
                }
            }
        }
    }
}

@Composable
private fun Doubtful.reason(): String {
    val entry = maybe ?: return stringResource(R.string.statements_unknown_wording)
    val name = entry.merchant ?: entry.note
    val time = entry.occurredAt.shown()
    return if (name == null) stringResource(R.string.statements_maybe, time) else stringResource(R.string.statements_maybe_named, name, time)
}

@Composable
private fun PaymentRow(row: StatementRow, ticked: Boolean, reason: String?, onTick: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = ticked, role = Role.Checkbox, onValueChange = onTick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Checkbox(checked = ticked, onCheckedChange = null)
        Column(Modifier.weight(1f)) {
            Text(row.payee, style = MaterialTheme.typography.bodyLarge)
            Detail(row.paidAt.shown())
            if (reason != null) Detail(reason)
        }
        SignedAmount(row.amount, row.direction)
    }
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
        }
    }
}

@Composable
private fun Status(text: String, busy: Boolean = false) {
    Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Section(title: String, detail: String) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp)) {
        Text(title, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
        Detail(detail)
    }
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val previewRow = StatementRow(1, Instant.parse("2026-12-05T06:30:00Z"), Direction.DEBIT, Money(420_00), "TEST SHOP", true, null)
private val previewReview = StatementsState.Review(
    first = LocalDate.of(2026, 9, 1),
    last = LocalDate.of(2026, 12, 25),
    found = Comparison(
        saved = List(120) { previewRow },
        new = listOf(previewRow, previewRow.copy(number = 2, payee = "PERSON A", direction = Direction.CREDIT)),
        doubtful = listOf(
            Doubtful(
                previewRow.copy(number = 3),
                Transaction(amount = Money(420_00), direction = Direction.DEBIT, accountId = 1, categoryId = null, occurredAt = previewRow.paidAt, merchant = "Lunch"),
            ),
            Doubtful(previewRow.copy(number = 4, payee = "SOMETHING NEW"), null),
        ),
    ),
    chosen = setOf(previewRow),
)

@Preview
@Composable
private fun ReviewPreview() = CopperTheme(darkTheme = false) {
    Surface { StatementsScreen(previewReview, {}, {}, { _, _ -> }, {}) }
}

@Preview
@Composable
private fun ChoosePreview() = CopperTheme(darkTheme = true) {
    Surface { StatementsScreen(StatementsState.Choose(R.string.statements_problem_not_csv), {}, {}, { _, _ -> }, {}) }
}
