package com.example.ui.theme

import android.os.Build
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Material 3 Expressive typography powered by the real variable Google Sans Flex font
 * (SIL OFL 1.1, axes: wght 1–1000, opsz 1–144, wdth 25–151, ROND 0–100, slnt -10–0).
 *
 * On API 26+ each role binds exact weight, optical size, and subtle expressive roundness
 * via FontVariation.Settings. API 24–25 gracefully falls back to platform SansSerif so
 * Bold/Medium weights remain distinct on older devices.
 */
@OptIn(ExperimentalTextApi::class)
private fun googleSansFlex(
    weight: FontWeight,
    opticalSizeSp: Float,
    roundness: Float = 0f,
    width: Float = 100f,
): FontFamily {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        return FontFamily.SansSerif
    }
    return FontFamily(
        Font(
            resId = R.font.google_sans_flex,
            weight = weight,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight.weight),
                FontVariation.Setting("opsz", opticalSizeSp),
                FontVariation.width(width),
                FontVariation.Setting("ROND", roundness),
            ),
        ),
    )
}

private fun tempoTextStyle(
    fontSize: Int,
    lineHeight: Int,
    fontWeight: FontWeight,
    letterSpacing: Double,
    roundness: Float = 0f,
    tabular: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = googleSansFlex(
        weight = fontWeight,
        opticalSizeSp = fontSize.toFloat().coerceIn(6f, 144f),
        roundness = roundness,
    ),
    fontWeight = fontWeight,
    fontSize = fontSize.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val TempoTypography = Typography(
    // Baseline M3 scale (crisp ROND = 0f with matched optical size)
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
    // Expressive emphasized scale (heavier weight, optical sizing, subtle warmth on large display)
    displayLargeEmphasized = tempoTextStyle(57, 64, FontWeight.Medium, -0.5, roundness = 25f),
    displayMediumEmphasized = tempoTextStyle(45, 52, FontWeight.SemiBold, -0.25, roundness = 25f),
    displaySmallEmphasized = tempoTextStyle(36, 44, FontWeight.SemiBold, -0.25, roundness = 20f),
    headlineLargeEmphasized = tempoTextStyle(32, 40, FontWeight.SemiBold, -0.25, roundness = 16f),
    headlineMediumEmphasized = tempoTextStyle(28, 36, FontWeight.SemiBold, -0.15, roundness = 12f),
    headlineSmallEmphasized = tempoTextStyle(24, 32, FontWeight.SemiBold, 0.0, roundness = 8f),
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
