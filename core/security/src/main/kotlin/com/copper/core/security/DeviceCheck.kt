package com.copper.core.security

import android.content.Context
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationResult
import androidx.biometric.AuthenticationResultCallback
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/** Whether the phone can confirm it is you: a fingerprint, or the screen-lock PIN. */
enum class DeviceCheckAvailability { AVAILABLE, NO_SCREEN_LOCK, UNAVAILABLE }

fun deviceCheckAvailability(context: Context): DeviceCheckAvailability =
    when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)) {
        BiometricManager.BIOMETRIC_SUCCESS -> DeviceCheckAvailability.AVAILABLE
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> DeviceCheckAvailability.NO_SCREEN_LOCK
        else -> DeviceCheckAvailability.UNAVAILABLE
    }

sealed interface DeviceCheckResult {
    data object Succeeded : DeviceCheckResult

    /** Cancelled, too many tries, or another problem; [message] comes from Android. */
    data class Failed(val message: String) : DeviceCheckResult
}

/**
 * Returns a function that asks for your fingerprint, with the phone PIN as the fallback.
 * Fingerprints must be "strong" (class 3); face unlock often is not, hence the PIN.
 * The result is passed to [controller] first, so the time in the PIN screen never counts
 * as time in the background.
 */
@Composable
fun rememberDeviceCheck(
    controller: AppLockController,
    onResult: (DeviceCheckResult) -> Unit,
): (title: String) -> Unit {
    val latestOnResult by rememberUpdatedState(onResult)
    val launcher = rememberAuthenticationLauncher(
        object : AuthenticationResultCallback {
            override fun onAuthResult(result: AuthenticationResult) {
                val outcome = when (result) {
                    is AuthenticationResult.Success -> DeviceCheckResult.Succeeded
                    is AuthenticationResult.Error -> DeviceCheckResult.Failed(result.errString.toString())
                    else -> DeviceCheckResult.Failed("")
                }
                controller.checkFinished(succeeded = outcome == DeviceCheckResult.Succeeded)
                latestOnResult(outcome)
            }
        },
    )
    return remember(launcher, controller) {
        { title ->
            controller.checkStarted()
            launcher.launch(
                AuthenticationRequest.biometricRequest(title, AuthenticationRequest.Biometric.Fallback.DeviceCredential) {
                    setMinStrength(AuthenticationRequest.Biometric.Strength.Class3())
                },
            )
        }
    }
}
