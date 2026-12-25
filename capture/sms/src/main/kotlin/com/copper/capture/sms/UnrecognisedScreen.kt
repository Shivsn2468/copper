package com.copper.capture.sms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.IndianEnglish
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", IndianEnglish)

/** Lists bank SMS Copper couldn't read in the last 60 days, read fresh from the inbox each time. */
@Composable
internal fun UnrecognisedRoute(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val messages by produceState<List<IncomingSms>?>(initialValue = null) { value = Unrecognised.load(context) }
    UnrecognisedScreen(messages, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UnrecognisedScreen(messages: List<IncomingSms>?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.sms_unrecognised_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.sms_back))
                }
            },
        )
        when {
            // Reading the inbox takes a moment; nothing flashes up meanwhile.
            messages == null -> Unit
            messages.isEmpty() -> Text(
                text = stringResource(R.string.sms_unrecognised_none),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(24.dp),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        text = stringResource(R.string.sms_unrecognised_explainer),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                items(messages) { MessageCard(it) }
            }
        }
    }
}

@Composable
private fun MessageCard(sms: IncomingSms) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "${sms.sender} · ${WHEN.format(sms.receivedAt.atZone(ZoneId.systemDefault()))}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(sms.body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Preview
@Composable
private fun UnrecognisedPreview() = CopperTheme(darkTheme = false) {
    Surface {
        UnrecognisedScreen(
            messages = listOf(
                IncomingSms("AD-FEDBNK-S", "Your a/c X1111 is credited with Rs 1,000.00 by PERSON A -Federal Bank", Instant.parse("2026-12-21T06:30:00Z")),
            ),
            onBack = {},
        )
    }
}

@Preview
@Composable
private fun NothingUnrecognisedPreview() = CopperTheme(darkTheme = true) {
    Surface { UnrecognisedScreen(messages = emptyList(), onBack = {}) }
}
