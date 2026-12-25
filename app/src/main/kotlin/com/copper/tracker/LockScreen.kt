package com.copper.tracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.copper.core.security.AppLockController
import com.copper.core.security.DeviceCheckAvailability
import com.copper.core.security.DeviceCheckResult
import com.copper.core.security.deviceCheckAvailability
import com.copper.core.security.rememberDeviceCheck

/** Covers the whole app while it is locked. It asks for the check as soon as it appears. */
@Composable
internal fun LockScreen(controller: AppLockController) {
    val context = LocalContext.current
    // Read once each time the lock screen appears: the phone's screen lock may have changed.
    val availability = remember { deviceCheckAvailability(context) }
    var message by remember { mutableStateOf<String?>(null) }
    val title = stringResource(R.string.lock_check_title)
    val check = rememberDeviceCheck(controller) { result ->
        message = (result as? DeviceCheckResult.Failed)?.message?.ifBlank { null }
    }

    LaunchedEffect(Unit) {
        if (availability == DeviceCheckAvailability.AVAILABLE) check(title)
    }

    // Surface also stops taps from reaching the app underneath.
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
            Text(
                text = stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            if (availability == DeviceCheckAvailability.AVAILABLE) {
                message?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
                Button(onClick = { check(title) }) { Text(stringResource(R.string.lock_unlock)) }
            } else {
                // Without a screen lock nobody can be asked to prove it is you, so the lock
                // cannot work. Say so plainly and let you turn it off rather than be stuck.
                Text(
                    text = stringResource(R.string.lock_no_screen_lock),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                OutlinedButton(onClick = controller::turnOffLock) {
                    Text(stringResource(R.string.lock_turn_off))
                }
            }
        }
    }
}
