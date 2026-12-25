package com.copper.capture.sms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.IndianEnglish
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", IndianEnglish)

internal sealed interface OlderState {
    data object Reading : OlderState
    data class Found(val count: Int) : OlderState
    data object Adding : OlderState
    data class Added(val count: Int) : OlderState
    data object Failed : OlderState
}

/** Counts the payments first; adds them only when you tap the button. */
@Composable
internal fun OlderPaymentsRoute(capture: SmsCapture, onBack: () -> Unit) {
    val period = remember { OlderPayments.period(LocalDate.now()) }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<OlderState>(OlderState.Reading) }

    LaunchedEffect(period) { state = orFailed { OlderState.Found(capture.countOlder(period)) } }

    OlderPaymentsScreen(
        state = state,
        period = period,
        onAdd = {
            if (state is OlderState.Found) {
                state = OlderState.Adding
                scope.launch { state = orFailed { OlderState.Added(capture.addOlder(period)) } }
            }
        },
        onBack = onBack,
    )
}

/** The reason isn't shown or logged, because it could hold message details. */
private suspend fun orFailed(work: suspend () -> OlderState): OlderState =
    try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        OlderState.Failed
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OlderPaymentsScreen(
    state: OlderState,
    period: OlderPayments.Period,
    onAdd: () -> Unit,
    onBack: () -> Unit,
) {
    val from = DAY.format(period.first)
    val to = DAY.format(period.last)
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.sms_older_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.sms_back))
                }
            },
        )
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = when (state) {
                    OlderState.Reading -> stringResource(R.string.sms_older_reading)
                    is OlderState.Found ->
                        if (state.count == 0) {
                            stringResource(R.string.sms_older_none, from, to)
                        } else {
                            pluralStringResource(R.plurals.sms_older_found, state.count, state.count, from, to)
                        }
                    OlderState.Adding -> stringResource(R.string.sms_older_adding)
                    is OlderState.Added -> pluralStringResource(R.plurals.sms_older_added, state.count, state.count)
                    OlderState.Failed -> stringResource(R.string.sms_older_failed)
                },
                style = MaterialTheme.typography.titleMedium,
            )
            if (state is OlderState.Found && state.count > 0) {
                Text(
                    text = stringResource(R.string.sms_older_explainer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onAdd) {
                    Text(pluralStringResource(R.plurals.sms_older_button, state.count, state.count))
                }
            }
            if (state is OlderState.Added) {
                Text(
                    text = stringResource(R.string.sms_older_added_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val previewPeriod = OlderPayments.period(LocalDate.of(2026, 12, 25))

@Preview
@Composable
private fun FoundPreview() = CopperTheme(darkTheme = false) {
    Surface { OlderPaymentsScreen(OlderState.Found(540), previewPeriod, onAdd = {}, onBack = {}) }
}

@Preview
@Composable
private fun AddedPreview() = CopperTheme(darkTheme = true) {
    Surface { OlderPaymentsScreen(OlderState.Added(540), previewPeriod, onAdd = {}, onBack = {}) }
}
