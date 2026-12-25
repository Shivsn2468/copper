package com.copper.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal val CopperTypography = Typography()

/** Tabular figures: every digit has the same width, so amounts line up in lists. */
private const val TABULAR = "tnum"

/** Text styles for amounts. Use these for every rupee figure in the app. */
object AmountType {
    val Large: TextStyle = CopperTypography.displayMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = TABULAR,
        letterSpacing = (-0.5).sp,
    )
    val Medium: TextStyle = CopperTypography.titleLarge.copy(
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = TABULAR,
    )
    val Small: TextStyle = CopperTypography.bodyLarge.copy(
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = TABULAR,
    )
}
