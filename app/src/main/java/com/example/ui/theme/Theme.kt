package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Three typography presets ported verbatim from src/Itachi.Spatial/Words.cs:
 * A Futuristic (Oxanium + Anek), B Cinematic (condensed-feel tracked caps), C Optical (wide-tracked Oxanium).
 */
enum class TypographyPreset(val code: String, val label: String) {
    Futuristic("A", "Futuristic"),
    Cinematic("B", "Cinematic"),
    Optical("C", "Optical")
}

data class RoleStyle(
    val fontFamily: FontFamily,
    val fontWeight: FontWeight,
    val letterSpacing: TextUnit,
    val lineHeightMultiplier: Float,
    val uppercase: Boolean = false
)

fun roleStyle(preset: TypographyPreset, role: TextRole): RoleStyle = when (preset) {
    TypographyPreset.Futuristic -> when (role) {
        TextRole.Display -> RoleStyle(OxaniumFontFamily, FontWeight.Medium, (-0.005).em, 1.10f)
        TextRole.Title -> RoleStyle(OxaniumFontFamily, FontWeight.SemiBold, 0.002.em, 1.25f)
        TextRole.Label -> RoleStyle(OxaniumFontFamily, FontWeight.Medium, 0.02.em, 1.30f)
        TextRole.Numeral -> RoleStyle(OxaniumFontFamily, FontWeight.Medium, 0.em, 1.20f)
        TextRole.Body -> RoleStyle(AnekFontFamily, FontWeight.Normal, 0.004.em, 1.38f)
    }
    TypographyPreset.Cinematic -> when (role) {
        // Android substitute for Windows Bahnschrift SemiCondensed: Anek Latin with tight tracking & caps Display
        TextRole.Display -> RoleStyle(AnekFontFamily, FontWeight.Light, 0.015.em, 1.06f, uppercase = true)
        TextRole.Title -> RoleStyle(AnekFontFamily, FontWeight.SemiBold, 0.008.em, 1.24f)
        TextRole.Label -> RoleStyle(AnekFontFamily, FontWeight.SemiBold, 0.03.em, 1.30f)
        TextRole.Numeral -> RoleStyle(AnekFontFamily, FontWeight.Light, 0.01.em, 1.20f)
        TextRole.Body -> RoleStyle(AnekFontFamily, FontWeight.Normal, 0.004.em, 1.38f)
    }
    TypographyPreset.Optical -> when (role) {
        TextRole.Display -> RoleStyle(OxaniumFontFamily, FontWeight.Light, 0.035.em, 1.12f)
        TextRole.Title -> RoleStyle(OxaniumFontFamily, FontWeight.Normal, 0.012.em, 1.28f)
        TextRole.Label -> RoleStyle(OxaniumFontFamily, FontWeight.Bold, 0.05.em, 1.30f)
        TextRole.Numeral -> RoleStyle(OxaniumFontFamily, FontWeight.Light, 0.03.em, 1.20f)
        TextRole.Body -> RoleStyle(OxaniumFontFamily, FontWeight.Normal, 0.004.em, 1.42f)
    }
}

enum class TextRole { Display, Title, Label, Numeral, Body }

fun itachiTextStyle(
    preset: TypographyPreset,
    role: TextRole,
    sizeSp: Float,
    tabular: Boolean = (role == TextRole.Numeral)
): TextStyle {
    val s = roleStyle(preset, role)
    return TextStyle(
        fontFamily = s.fontFamily,
        fontWeight = s.fontWeight,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * s.lineHeightMultiplier).sp,
        letterSpacing = s.letterSpacing,
        fontFeatureSettings = if (tabular) "tnum" else null
    )
}

val LocalTypographyPreset = staticCompositionLocalOf { TypographyPreset.Futuristic }

private val ItachiColorScheme = darkColorScheme(
    primary = ItachiColors.Cyan,
    onPrimary = ItachiColors.Ice,
    secondary = ItachiColors.Signal,
    onSecondary = ItachiColors.Ground,
    tertiary = ItachiColors.Amber,
    onTertiary = ItachiColors.Ground,
    background = ItachiColors.Ground,
    onBackground = ItachiColors.IceFlat,
    surface = ItachiColors.Ground,
    onSurface = ItachiColors.IceFlat,
    surfaceVariant = ItachiColors.Black,
    onSurfaceVariant = ItachiColors.MistFlat,
    outline = ItachiColors.Hairline,
    outlineVariant = ItachiColors.InputUnderline,
    error = ItachiColors.AmberFlat,
    onError = ItachiColors.Ground
)

private fun buildTypography(preset: TypographyPreset): Typography = Typography(
    displaySmall = itachiTextStyle(preset, TextRole.Display, 32f),
    headlineMedium = itachiTextStyle(preset, TextRole.Display, 24f),
    titleLarge = itachiTextStyle(preset, TextRole.Title, 20f),
    titleMedium = itachiTextStyle(preset, TextRole.Title, 16f),
    titleSmall = itachiTextStyle(preset, TextRole.Title, 14f),
    bodyLarge = itachiTextStyle(preset, TextRole.Body, 16f),
    bodyMedium = itachiTextStyle(preset, TextRole.Body, 14f),
    bodySmall = itachiTextStyle(preset, TextRole.Body, 12.5f),
    labelLarge = itachiTextStyle(preset, TextRole.Label, 14f),
    labelMedium = itachiTextStyle(preset, TextRole.Label, 12.5f),
    labelSmall = itachiTextStyle(preset, TextRole.Label, 11f)
)

@Composable
fun JarvisTheme(
    typographyPreset: TypographyPreset = TypographyPreset.Futuristic,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalTypographyPreset provides typographyPreset) {
        MaterialTheme(
            colorScheme = ItachiColorScheme,
            typography = buildTypography(typographyPreset),
            content = content
        )
    }
}
