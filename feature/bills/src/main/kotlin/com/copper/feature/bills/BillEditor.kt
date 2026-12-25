package com.copper.feature.bills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.CategoryIcon
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.designsystem.categoryName
import com.copper.core.feature.AppNavigator
import com.copper.core.model.Category
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Repeats
import com.copper.core.model.Transaction
import java.time.Month
import java.time.format.TextStyle

private val REMIND_DAYS = listOf(0, 1, 3, 5, 7)

/** Keeps what you typed through a rotation. */
private val FORM_SAVER = listSaver<BillForm, Any?>(
    save = { listOf(it.name, it.amount, it.amountChanges, it.repeats.name, it.day, it.month, it.remindDays, it.categoryId, it.payee) },
    restore = {
        BillForm(
            it[0] as String, it[1] as String, it[2] as Boolean, Repeats.valueOf(it[3] as String), it[4] as String,
            it[5] as Int, it[6] as Int, it[7] as Long?, it[8] as String?,
        )
    },
)

@Composable
internal fun BillEditorRoute(navigator: AppNavigator, viewModel: BillsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val loaded = state ?: return
    val isNew = viewModel.billId == BillsFeature.NEW_BILL
    val line = loaded.bills.firstOrNull { it.status.bill.id == viewModel.billId }
    // Removed while it was open: there is nothing left to edit.
    if (!isNew && line == null) return
    BillEditor(
        state = loaded,
        line = line,
        onClose = navigator::back,
        onSave = { form -> form.toBill(if (isNew) 0 else viewModel.billId, loaded.today)?.let { viewModel.save(it, form.month, navigator::back) } },
        onRemove = { viewModel.remove(viewModel.billId, navigator::back) },
        onMarkPaid = { payment -> line?.let { viewModel.markPaid(it.status, payment) } },
        onMarkUnpaid = { line?.let { viewModel.markUnpaid(it.status, it.payment) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BillEditor(
    state: BillsState,
    line: BillLine?,
    onClose: () -> Unit,
    onSave: (BillForm) -> Unit,
    onRemove: () -> Unit,
    onMarkPaid: (Transaction?) -> Unit,
    onMarkUnpaid: () -> Unit,
) {
    val bill = line?.status?.bill
    // Marking it paid or not can change the amount and name, so the form then starts again from the bill.
    var form by rememberSaveable(bill?.amount?.paise, bill?.payee, stateSaver = FORM_SAVER) {
        mutableStateOf(bill?.let(BillForm::of) ?: BillForm(month = state.today.monthValue, categoryId = DefaultCategory.BILLS.id))
    }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var paying by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopAppBar(
            title = { Text(stringResource(if (line == null) R.string.bills_add else R.string.bills_edit_title)) },
            navigationIcon = {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.bills_close)) }
            },
            actions = {
                if (line != null) {
                    IconButton(onClick = { removing = true }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.bills_remove))
                    }
                }
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (line != null) PaidCard(line, state, onMarkPaid = { paying = true }, onMarkUnpaid = onMarkUnpaid)

            OutlinedTextField(
                value = form.name,
                onValueChange = { form = form.copy(name = it.take(60)) },
                label = { Text(stringResource(R.string.bills_name)) },
                singleLine = true,
                isError = showErrors && form.nameError,
                supportingText = errorText(showErrors && form.nameError, R.string.bills_name_error),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.amount,
                onValueChange = { form = form.copy(amount = it) },
                label = { Text(stringResource(if (form.amountChanges) R.string.bills_amount_usual else R.string.bills_amount)) },
                prefix = { Text("₹", style = AmountType.Medium) },
                textStyle = AmountType.Medium,
                singleLine = true,
                isError = showErrors && form.amountError,
                supportingText = errorText(showErrors && form.amountError, R.string.bills_amount_error),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = form.amountChanges, role = Role.Switch, onValueChange = { form = form.copy(amountChanges = it) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.bills_changes))
                    Detail(R.string.bills_changes_detail)
                }
                Switch(checked = form.amountChanges, onCheckedChange = null)
            }

            Section(R.string.bills_repeats) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Repeats.MONTHLY to R.string.bills_monthly, Repeats.YEARLY to R.string.bills_yearly).forEach { (repeats, label) ->
                        FilterChip(
                            selected = form.repeats == repeats,
                            onClick = { form = form.copy(repeats = repeats) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
            }
            if (form.repeats == Repeats.YEARLY) {
                Section(R.string.bills_month) { MonthMenu(form.month, onChosen = { form = form.copy(month = it) }) }
            }
            OutlinedTextField(
                value = form.day,
                onValueChange = { typed -> form = form.copy(day = typed.filter(Char::isDigit).take(2)) },
                label = { Text(stringResource(R.string.bills_day)) },
                singleLine = true,
                isError = showErrors && form.dayError,
                supportingText = {
                    Text(stringResource(if (showErrors && form.dayError) R.string.bills_day_error else R.string.bills_day_detail))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )

            Section(R.string.bills_remind) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    REMIND_DAYS.forEach { days ->
                        FilterChip(
                            selected = form.remindDays == days,
                            onClick = { form = form.copy(remindDays = days) },
                            label = {
                                Text(
                                    if (days == 0) {
                                        stringResource(R.string.bills_remind_same_day)
                                    } else {
                                        pluralStringResource(R.plurals.bills_remind_before, days, days)
                                    },
                                )
                            },
                        )
                    }
                }
            }

            if (line != null) {
                val payee = form.payee
                if (payee == null) {
                    Detail(R.string.bills_payee_none)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.bills_payee, payee), Modifier.weight(1f))
                        TextButton(onClick = { form = form.copy(payee = null) }) { Text(stringResource(R.string.bills_payee_forget)) }
                    }
                }
            }

            Section(R.string.bills_category) { Categories(state.categories.values, form.categoryId) { form = form.copy(categoryId = it) } }
        }
        Button(
            onClick = { if (form.nameError || form.amountError || form.dayError) showErrors = true else onSave(form) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        ) { Text(stringResource(R.string.bills_save)) }
    }

    if (paying && line != null) {
        PaidDialog(
            line = line,
            state = state,
            onChosen = {
                paying = false
                onMarkPaid(it)
            },
            onDismiss = { paying = false },
        )
    }
    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text(stringResource(R.string.bills_remove_title)) },
            text = { Text(stringResource(R.string.bills_remove_body)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = false
                    onRemove()
                }) { Text(stringResource(R.string.bills_remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { removing = false }) { Text(stringResource(R.string.bills_cancel)) } },
        )
    }
}

/** Whether this due date is paid, by what, and the way to change that. */
@Composable
private fun PaidCard(line: BillLine, state: BillsState, onMarkPaid: () -> Unit, onMarkUnpaid: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(dueText(line.status, state.today), style = MaterialTheme.typography.titleMedium)
            if (!line.status.isPaid) {
                TextButton(onClick = onMarkPaid) { Text(stringResource(R.string.bills_mark_paid)) }
                return@Column
            }
            val payment = line.payment
            Text(if (payment == null) stringResource(R.string.bills_paid_by_hand) else paymentText(payment))
            OutlinedButton(onClick = onMarkUnpaid) {
                Text(stringResource(if (payment == null) R.string.bills_not_paid else R.string.bills_not_this))
            }
        }
    }
}

@Composable
private fun MonthMenu(month: Int, onChosen: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(monthName(month)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (1..12).forEach {
                DropdownMenuItem(
                    text = { Text(monthName(it)) },
                    onClick = {
                        open = false
                        onChosen(it)
                    },
                )
            }
        }
    }
}

private fun monthName(month: Int): String = Month.of(month).getDisplayName(TextStyle.FULL, IndianEnglish)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Categories(categories: Collection<Category>, chosen: Long?, onChosen: (Long) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { category ->
            FilterChip(
                selected = chosen == category.id,
                onClick = { onChosen(category.id) },
                label = { Text(categoryName(category)) },
                leadingIcon = { CategoryIcon(category, Modifier.size(24.dp)) },
            )
        }
    }
}

private fun errorText(show: Boolean, text: Int): (@Composable () -> Unit)? = if (show) ({ Text(stringResource(text)) }) else null

@Composable
private fun Detail(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Section(label: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}
