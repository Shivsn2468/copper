package com.copper.feature.transactions

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Direction
import com.copper.core.model.Rule
import com.copper.core.model.categoryKind
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val DATE = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", IndianEnglish)
private val TIME = DateTimeFormatter.ofPattern("h:mm a", IndianEnglish)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditorRoute(navigator: AppNavigator, viewModel: EditorViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val showAmountError by viewModel.showAmountError.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val lendingOn by viewModel.lendingOn.collectAsStateWithLifecycle()

    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val amountFocus = remember { FocusRequester() }

    LaunchedEffect(status) {
        if (status == EditorStatus.Done || status == EditorStatus.Missing) navigator.back()
        (status as? EditorStatus.Mark)?.let {
            navigator.back()
            navigator.open(SharedRoutes.lendingMark(it.transactionId))
        }
    }
    // A new entry opens with the number keyboard ready for the amount.
    LaunchedEffect(Unit) {
        if (form.isNew) amountFocus.requestFocus()
    }
    val asking = status as? EditorStatus.AskAll
    if (status != EditorStatus.Editing && asking == null) return

    Column(Modifier.fillMaxSize().imePadding()) {
        TopAppBar(
            title = { Text(stringResource(if (form.isNew) R.string.editor_add_title else R.string.editor_edit_title)) },
            navigationIcon = {
                IconButton(onClick = navigator::back) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.editor_close))
                }
            },
            actions = {
                if (!form.isNew) {
                    IconButton(onClick = { confirmingDelete = true }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.editor_delete))
                    }
                }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = form.amountText,
                onValueChange = viewModel::setAmount,
                label = { Text(stringResource(R.string.editor_amount)) },
                prefix = { Text("₹", style = AmountType.Medium) },
                textStyle = AmountType.Medium,
                singleLine = true,
                isError = showAmountError,
                supportingText = if (showAmountError) {
                    { Text(stringResource(R.string.editor_amount_error)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .focusRequester(amountFocus),
            )

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(Direction.DEBIT to R.string.editor_spent, Direction.CREDIT to R.string.editor_received)
                    .forEachIndexed { index, (direction, label) ->
                        SegmentedButton(
                            selected = form.direction == direction,
                            onClick = { viewModel.setDirection(direction) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                        ) { Text(stringResource(label)) }
                    }
            }

            Section(R.string.editor_account) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { account ->
                        FilterChip(
                            selected = form.accountId == account.id,
                            onClick = { viewModel.setAccount(account.id) },
                            label = { Text(account.name) },
                        )
                    }
                }
            }

            if (form.needsCategory) Section(R.string.editor_category) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.filter { it.kind == form.direction.categoryKind }.forEach { category ->
                        FilterChip(
                            selected = form.categoryId == category.id,
                            onClick = { viewModel.setCategory(category.id) },
                            label = { Text(categoryName(category)) },
                            leadingIcon = { CategoryIcon(category, Modifier.size(24.dp)) },
                        )
                    }
                }
            }

            LoanLine(form, onOpen = viewModel::saveAndMark.takeIf { lendingOn })

            // Money lent to someone isn't your own money moving.
            if (form.loan == null) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = form.isTransfer, role = Role.Switch, onValueChange = viewModel::setTransfer),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.editor_transfer))
                    Text(
                        stringResource(R.string.editor_transfer_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = form.isTransfer, onCheckedChange = null)
            }

            Section(R.string.editor_when) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickingDate = true }) { Text(DATE.format(form.date)) }
                    OutlinedButton(onClick = { pickingTime = true }) { Text(TIME.format(form.time)) }
                }
            }

            OutlinedTextField(
                value = form.merchant,
                onValueChange = viewModel::setMerchant,
                label = { Text(stringResource(if (form.direction == Direction.DEBIT) R.string.editor_paid_to else R.string.editor_received_from)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.note,
                onValueChange = viewModel::setNote,
                label = { Text(stringResource(R.string.editor_note)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
            )
        }

        Button(
            onClick = viewModel::save,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) { Text(stringResource(R.string.editor_save)) }
    }

    if (pickingDate) {
        // The date picker works in UTC midnights; convert at the edges only.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = form.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        viewModel.setDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    pickingDate = false
                }) { Text(stringResource(R.string.editor_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.editor_cancel)) } },
        ) { DatePicker(state) }
    }

    if (pickingTime) {
        val state = rememberTimePickerState(initialHour = form.time.hour, initialMinute = form.time.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setTime(LocalTime.of(state.hour, state.minute))
                    pickingTime = false
                }) { Text(stringResource(R.string.editor_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.editor_cancel)) } },
            text = { TimePicker(state) },
        )
    }

    if (asking != null) {
        val place = asking.place
        val own = place.target == Rule.OWN_TRANSFER
        val name = categoryName(categories.firstOrNull { it.id == place.target })
        AlertDialog(
            onDismissRequest = viewModel::finish,
            title = {
                Text(
                    when {
                        own -> stringResource(R.string.editor_all_title_own, place.payee)
                        place.direction == Direction.DEBIT -> stringResource(R.string.editor_all_title_to, place.payee, name)
                        else -> stringResource(R.string.editor_all_title_from, place.payee, name)
                    },
                )
            },
            text = { Text(stringResource(if (own) R.string.editor_all_body_own else R.string.editor_all_body)) },
            confirmButton = { TextButton(onClick = { viewModel.moveAll(place) }) { Text(stringResource(R.string.editor_all_yes)) } },
            dismissButton = { TextButton(onClick = viewModel::finish) { Text(stringResource(R.string.editor_all_no)) } },
        )
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.editor_delete_title)) },
            text = { Text(stringResource(R.string.editor_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.editor_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.editor_cancel)) } },
        )
    }
}

/** Whom it is with, once marked, and the way to mark it. Both save what is typed here first. */
@Composable
private fun LoanLine(form: TransactionForm, onOpen: (() -> Unit)?) {
    val loan = form.loan
    // A transfer with a name may be a friend you once called your own account; an ATM withdrawal has none.
    if (loan == null && (onOpen == null || (form.isTransfer && form.merchant.isBlank()))) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (loan == null) {
            OutlinedButton(onClick = onOpen!!) { Text(stringResource(R.string.editor_loan)) }
            return@Row
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.editor_loan_with, loan.people))
            Text(
                stringResource(R.string.editor_loan_counted, form.original!!.counted.format()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onOpen != null) OutlinedButton(onClick = onOpen) { Text(stringResource(R.string.editor_loan_change)) }
    }
}

@Composable
private fun Section(label: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}
