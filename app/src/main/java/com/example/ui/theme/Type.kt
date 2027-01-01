package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
)

val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
)

private val DefaultTypography = Typography()

/**
 * Preserves official Material 3 Typography() sizes, weights, line heights, and tracking.
 * Applies bundled local fonts and tabular numerals ("tnum") on numeric display/label roles.
 */
val TempoTypography = DefaultTypography.copy(
    displayLarge = DefaultTypography.displayLarge.copy(
        fontFamily = OutfitFontFamily,
        fontFeatureSettings = "tnum",
    ),
    displayMedium = DefaultTypography.displayMedium.copy(
        fontFamily = JetBrainsMonoFontFamily,
        fontFeatureSettings = "tnum",
    ),
    displaySmall = DefaultTypography.displaySmall.copy(
        fontFamily = JetBrainsMonoFontFamily,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = DefaultTypography.headlineLarge.copy(
        fontFamily = OutfitFontFamily,
    ),
    headlineMedium = DefaultTypography.headlineMedium.copy(
        fontFamily = OutfitFontFamily,
    ),
    headlineSmall = DefaultTypography.headlineSmall.copy(
        fontFamily = OutfitFontFamily,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = DefaultTypography.titleLarge.copy(
        fontFamily = OutfitFontFamily,
    ),
    titleMedium = DefaultTypography.titleMedium.copy(
        fontFamily = PlusJakartaSansFontFamily,
    ),
    titleSmall = DefaultTypography.titleSmall.copy(
        fontFamily = PlusJakartaSansFontFamily,
    ),
    bodyLarge = DefaultTypography.bodyLarge.copy(
        fontFamily = PlusJakartaSansFontFamily,
    ),
    bodyMedium = DefaultTypography.bodyMedium.copy(
        fontFamily = PlusJakartaSansFontFamily,
    ),
    bodySmall = DefaultTypography.bodySmall.copy(
        fontFamily = PlusJakartaSansFontFamily,
    ),
    labelLarge = DefaultTypography.labelLarge.copy(
        fontFamily = PlusJakartaSansFontFamily,
    ),
    labelMedium = DefaultTypography.labelMedium.copy(
        fontFamily = PlusJakartaSansFontFamily,
    ),
    labelSmall = DefaultTypography.labelSmall.copy(
        fontFamily = JetBrainsMonoFontFamily,
        fontFeatureSettings = "tnum",
    ),
)
