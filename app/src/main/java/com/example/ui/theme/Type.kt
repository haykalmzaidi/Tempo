package com.example.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Native Material 3 Expressive typography scale backed by the platform SansSerif family
 * so all real weight axes (Regular, Medium, SemiBold, Bold) and tabular numerals render
 * crisply across API 24-37+ and Pixel devices while respecting user font scaling.
 */
private val TempoFontFamily = FontFamily.SansSerif

private fun tempoTextStyle(
    fontSize: Int,
    lineHeight: Int,
    fontWeight: FontWeight,
    letterSpacing: Double,
    tabular: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = TempoFontFamily,
    fontWeight = fontWeight,
    fontSize = fontSize.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val TempoTypography = Typography(
    // Baseline M3 scale
    displayLarge = tempoTextStyle(57, 64, FontWeight.Normal, -0.25),
    displayMedium = tempoTextStyle(45, 52, FontWeight.Normal, 0.0),
    displaySmall = tempoTextStyle(36, 44, FontWeight.Normal, 0.0),
    headlineLarge = tempoTextStyle(32, 40, FontWeight.Normal, 0.0),
    headlineMedium = tempoTextStyle(28, 36, FontWeight.Normal, 0.0),
    headlineSmall = tempoTextStyle(24, 32, FontWeight.Normal, 0.0),
    titleLarge = tempoTextStyle(22, 28, FontWeight.Normal, 0.0),
    titleMedium = tempoTextStyle(16, 24, FontWeight.Medium, 0.15),
    titleSmall = tempoTextStyle(14, 20, FontWeight.Medium, 0.1),
    bodyLarge = tempoTextStyle(16, 24, FontWeight.Normal, 0.5),
    bodyMedium = tempoTextStyle(14, 20, FontWeight.Normal, 0.25),
    bodySmall = tempoTextStyle(12, 16, FontWeight.Normal, 0.4),
    labelLarge = tempoTextStyle(14, 20, FontWeight.Medium, 0.1),
    labelMedium = tempoTextStyle(12, 16, FontWeight.Medium, 0.5),
    labelSmall = tempoTextStyle(11, 16, FontWeight.Medium, 0.5),
    // Expressive emphasized scale with intentional weights and tighter optical tracking
    displayLargeEmphasized = tempoTextStyle(57, 64, FontWeight.Medium, -0.5),
    displayMediumEmphasized = tempoTextStyle(45, 52, FontWeight.SemiBold, -0.25),
    displaySmallEmphasized = tempoTextStyle(36, 44, FontWeight.SemiBold, -0.25),
    headlineLargeEmphasized = tempoTextStyle(32, 40, FontWeight.SemiBold, -0.25),
    headlineMediumEmphasized = tempoTextStyle(28, 36, FontWeight.SemiBold, -0.15),
    headlineSmallEmphasized = tempoTextStyle(24, 32, FontWeight.SemiBold, 0.0),
    titleLargeEmphasized = tempoTextStyle(22, 28, FontWeight.SemiBold, 0.0),
    titleMediumEmphasized = tempoTextStyle(16, 24, FontWeight.SemiBold, 0.1),
    titleSmallEmphasized = tempoTextStyle(14, 20, FontWeight.SemiBold, 0.1),
    bodyLargeEmphasized = tempoTextStyle(16, 24, FontWeight.Medium, 0.15),
    bodyMediumEmphasized = tempoTextStyle(14, 20, FontWeight.Medium, 0.15),
    bodySmallEmphasized = tempoTextStyle(12, 16, FontWeight.Medium, 0.3),
    labelLargeEmphasized = tempoTextStyle(14, 20, FontWeight.SemiBold, 0.1),
    labelMediumEmphasized = tempoTextStyle(12, 16, FontWeight.SemiBold, 0.4),
    labelSmallEmphasized = tempoTextStyle(11, 16, FontWeight.SemiBold, 0.4),
)
