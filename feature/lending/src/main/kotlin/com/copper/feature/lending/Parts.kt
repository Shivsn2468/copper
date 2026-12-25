package com.copper.feature.lending

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Small pieces the three screens share.

private val DAY = DateTimeFormatter.ofPattern("d MMMM", IndianEnglish)
private val DAY_AND_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", IndianEnglish)

/** "5 January", with the year when it isn't this one. */
internal fun LocalDate.shown(today: LocalDate): String = (if (year == today.year) DAY else DAY_AND_YEAR).format(this)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.lending_back))
            }
        },
        actions = { actions() },
    )
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
internal fun Detail(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
internal fun AmountField(value: String, onChange: (String) -> Unit, label: String, error: String?, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> if (text.length <= 16 && text.all { it.isDigit() || it == '.' || it == ',' }) onChange(text) },
        label = { Text(label) },
        prefix = { Text("₹", style = AmountType.Medium) },
        textStyle = AmountType.Medium,
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Asks for a person's name. The same name twice would be hard to tell apart, so it is refused. */
@Composable
internal fun NameDialog(title: String, start: String, isTaken: (String) -> Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(start) }
    val taken = name.isNotBlank() && isTaken(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.lending_name)) },
                singleLine = true,
                isError = taken,
                supportingText = if (taken) ({ Text(stringResource(R.string.lending_name_taken)) }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank() && !taken) { Text(stringResource(R.string.lending_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lending_cancel)) } },
    )
}

@Composable
internal fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, dismiss: String? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss ?: stringResource(R.string.lending_cancel)) } },
    )
}

/** "₹500 · Test Shop" */
@Composable
internal fun paymentText(payment: Transaction): String = stringResource(
    R.string.lending_payment,
    payment.amount.format(),
    payment.merchant ?: payment.note ?: stringResource(R.string.lending_no_name),
)

@Composable
internal fun balanceText(balance: Money): String = when {
    balance > Money.ZERO -> stringResource(R.string.lending_owes_you, balance.format())
    balance < Money.ZERO -> stringResource(R.string.lending_you_owe_amount, balance.size().format())
    else -> stringResource(R.string.lending_settled)
}

/** Keeps a dialog's text apart from its fields. */
@Composable
internal fun DialogColumn(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}
