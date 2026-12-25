package com.copper.feature.backup

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.feature.AppNavigator
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Short enough to type on a phone, long enough that Argon2id makes guessing hopeless for ordinary words together. */
internal const val MIN_PASSWORD = 10

private val WHEN = DateTimeFormatter.ofPattern("d MMMM yyyy, h:mm a", IndianEnglish)

private fun Instant.shown(): String = WHEN.format(atZone(ZoneId.systemDefault()))

@Composable
internal fun BackupRoute(navigator: AppNavigator, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val chooseNew = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream"), viewModel::saveTo)
    val chooseExisting = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), viewModel::openFile)
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        viewModel.refresh()
        // Android doesn't ask again after "Don't allow" twice, so this opens its page instead.
        if (!allowed) {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    BackupScreen(
        state = state,
        onBack = navigator::back,
        onSave = { password ->
            viewModel.prepareSave(password)
            try {
                chooseNew.launch(viewModel.suggestedFileName())
            } catch (e: ActivityNotFoundException) {
                viewModel.noPicker()
            }
        },
        onChooseBackup = {
            viewModel.messageShown()
            try {
                // Every kind of file: phones and cloud apps don't agree on what kind this one is.
                chooseExisting.launch(arrayOf("*/*"))
            } catch (e: ActivityNotFoundException) {
                viewModel.noPicker()
            }
        },
        onUnlock = viewModel::unlock,
        onConfirm = viewModel::confirmRestore,
        onCancelRestore = viewModel::cancelRestore,
        onUndo = viewModel::undo,
        onAllowReminder = { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupScreen(
    state: BackupState,
    onBack: () -> Unit,
    onSave: (String) -> Unit,
    onChooseBackup: () -> Unit,
    onUnlock: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancelRestore: () -> Unit,
    onUndo: () -> Unit,
    onAllowReminder: () -> Unit,
) {
    var choosingPassword by remember { mutableStateOf(false) }
    var undoing by remember { mutableStateOf(false) }
    val idle = state.busy == null

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.backup_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.backup_back))
                }
            },
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // At the top, where you look after coming back from Android's file screen; it stays until the next step.
            val status = state.busy ?: state.message
            if (status != null) {
                Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(status), style = MaterialTheme.typography.bodyLarge)
                        if (!idle) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }

            SectionTitle(stringResource(R.string.backup_make_title))
            Detail(stringResource(R.string.backup_make_detail))
            Text(state.lastBackup?.let { stringResource(R.string.backup_last, it.shown()) } ?: stringResource(R.string.backup_never))
            Button(onClick = { choosingPassword = true }, enabled = idle) { Text(stringResource(R.string.backup_make)) }

            SectionTitle(stringResource(R.string.backup_reminder_title))
            Detail(stringResource(if (state.canRemind) R.string.backup_reminder_on else R.string.backup_reminder_off))
            if (!state.canRemind) OutlinedButton(onClick = onAllowReminder) { Text(stringResource(R.string.backup_reminder_allow)) }

            SectionTitle(stringResource(R.string.backup_restore_title))
            Detail(stringResource(R.string.backup_restore_detail))
            OutlinedButton(onClick = onChooseBackup, enabled = idle) { Text(stringResource(R.string.backup_restore)) }

            state.undoFrom?.let { from ->
                SectionTitle(stringResource(R.string.backup_undo_title))
                Detail(stringResource(R.string.backup_undo_detail, from.shown()))
                OutlinedButton(onClick = { undoing = true }, enabled = idle) { Text(stringResource(R.string.backup_undo)) }
            }
        }
    }

    if (choosingPassword) {
        NewPasswordDialog(
            onChosen = {
                choosingPassword = false
                onSave(it)
            },
            onDismiss = { choosingPassword = false },
        )
    }
    if (undoing) {
        AlertDialog(
            onDismissRequest = { undoing = false },
            title = { Text(stringResource(R.string.backup_undo_title)) },
            text = { Text(stringResource(R.string.backup_undo_confirm)) },
            confirmButton = {
                TextButton(onClick = { undoing = false; onUndo() }) { Text(stringResource(R.string.backup_undo)) }
            },
            dismissButton = { TextButton(onClick = { undoing = false }) { Text(stringResource(R.string.backup_cancel)) } },
        )
    }
    // While Copper works on a step, its dialog gives way to the progress line.
    if (idle) {
        when (val step = state.restore) {
            is Restore.AskPassword -> OpenPasswordDialog(step.wrong, onUnlock, onCancelRestore)
            is Restore.Confirm -> ConfirmDialog(step, onConfirm, onCancelRestore)
            null -> Unit
        }
    }
}

@Composable
private fun NewPasswordDialog(onChosen: (String) -> Unit, onDismiss: () -> Unit) {
    // Not saved across a restart of the screen: a password is never written anywhere.
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val longEnough = password.length >= MIN_PASSWORD
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_password_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_password_warning))
                PasswordField(
                    value = password,
                    onChange = { password = it },
                    label = stringResource(R.string.backup_password),
                    visible = visible,
                    help = if (longEnough) null else stringResource(R.string.backup_password_short, MIN_PASSWORD),
                )
                PasswordField(
                    value = again,
                    onChange = { again = it },
                    label = stringResource(R.string.backup_password_again),
                    visible = visible,
                    help = if (again.isEmpty() || again == password) null else stringResource(R.string.backup_password_differs),
                )
                ShowPassword(visible) { visible = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onChosen(password) }, enabled = longEnough && again == password) {
                Text(stringResource(R.string.backup_choose_place))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_cancel)) } },
    )
}

@Composable
private fun OpenPasswordDialog(wrong: Boolean, onUnlock: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_open_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordField(
                    value = password,
                    onChange = { password = it },
                    label = stringResource(R.string.backup_password),
                    visible = visible,
                    help = if (wrong && password.isEmpty()) stringResource(R.string.backup_problem_password) else null,
                    isError = wrong && password.isEmpty(),
                )
                ShowPassword(visible) { visible = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onUnlock(password) }, enabled = password.isNotEmpty()) { Text(stringResource(R.string.backup_open)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_cancel)) } },
    )
}

@Composable
private fun ConfirmDialog(step: Restore.Confirm, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_confirm_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_confirm_made, step.madeAt.shown()))
                Text(step.backup.shown(), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.backup_confirm_now))
                Text(step.now.shown(), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.backup_confirm_detail))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.backup_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_cancel)) } },
    )
}

@Composable
private fun Amounts.shown(): String = stringResource(
    R.string.backup_contents,
    pluralStringResource(R.plurals.backup_payments, payments, payments),
    pluralStringResource(R.plurals.backup_bills, bills, bills),
    pluralStringResource(R.plurals.backup_people, people, people),
)

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, visible: Boolean, help: String?, isError: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = help?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        // The password keyboard doesn't learn or suggest what you type.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ShowPassword(visible: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(value = visible, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = visible, onCheckedChange = null)
        Text(stringResource(R.string.backup_password_show))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp))
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Preview
@Composable
private fun BackupPreview() = CopperTheme(darkTheme = false) {
    Surface {
        BackupScreen(BackupState(undoFrom = Instant.EPOCH, canRemind = false, message = R.string.backup_done_saved), {}, {}, {}, {}, {}, {}, {}, {})
    }
}
