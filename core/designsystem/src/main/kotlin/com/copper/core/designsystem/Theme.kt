package com.copper.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Colours Material 3 has no slot for. Warnings use `colorScheme.error`. */
data class MoneyColors(val credit: Color)

internal val LightMoneyColors = MoneyColors(credit = Color(0xFF146C2E))
internal val DarkMoneyColors = MoneyColors(credit = Color(0xFF7DDA8F))

val LocalMoneyColors = staticCompositionLocalOf { LightMoneyColors }

internal val LocalDarkTheme = staticCompositionLocalOf { false }

/** Material 3 coloured from the wallpaper. minSdk 35 means dynamic colour always exists. */
@Composable
fun CopperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalMoneyColors provides if (darkTheme) DarkMoneyColors else LightMoneyColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
            typography = CopperTypography,
            content = content,
        )
    }
}
