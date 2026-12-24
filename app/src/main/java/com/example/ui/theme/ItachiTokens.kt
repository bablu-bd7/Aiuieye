package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R

/**
 * Exact colour and typography tokens ported from ITACHI:
 * - Spatial HUD: src/Itachi.Spatial/Motion.cs (Tone) & Fx.hlsl
 * - Settings & Design System: docs/DESIGN_SYSTEM.md, src/Itachi.Control/Kit.cs
 * - Companion PWA: cloud/app/app.css
 */
object ItachiColors {
    // Ground & surfaces
    val Ground = Color(0xFF0D0F11)
    val Black = Color(0xFF030D20)          // Tone.Black (0.010, 0.050, 0.125)
    val VisorCenterBlue = Color(0xFF010408) // Cockpit.Dim (0.003, 0.014, 0.032)
    val VisorCenterGold = Color(0xFF0B0702)
    val VisorCenterCrimson = Color(0xFF080001)
    val PlateBlue = Color(0xFF081222)       // Cockpit metallic plate
    val RimBlue = Color(0xFF03060A)         // Cockpit rim metal
    val DiscBlue = Color(0xFF01163B)        // Dial backing disc
    val GlassSheetTop = Color(0xFF010914)   // ps_glass large sheet tint
    val GlassSheetBot = Color(0xFF00060E)
    val GlassGoldTop = Color(0xFF140C02)
    val GlassGoldBot = Color(0xFF090501)
    val GlassCrimsonTop = Color(0xFF120103) // Fx.hlsl ps_glass mood.x=1 (0.052, 0.003, 0.008)
    val GlassCrimsonBot = Color(0xFF0A0001)
    val GlassChipTop = Color(0xFF010F22)    // ps_glass compact chip tint
    val GlassChipBot = Color(0xFF000A18)
    val GlassChipCrimsonTop = Color(0xFF220206) // (0.120, 0.008, 0.018)
    val GlassChipCrimsonBot = Color(0xFF120103)
    val DiscCrimson = Color(0xFF260104)     // Hud.cs Dial disc mood.x=1 (0.150, 0.006, 0.016)
    val DockDiscCrimson = Color(0xFF2E0408) // Hud.cs Dock disc mood.x=1 (0.180, 0.014, 0.030)

    // Ink & text hierarchy
    val Ice = Color(0xFFF5FBFF)             // Tone.Ice (0.96, 0.985, 1)
    val IceFlat = Color(0xFFF1F6F9)         // DESIGN_SYSTEM.md & Kit.cs Ice
    val Mist = Color(0xCCE0EBFF)            // Tone.Mist (0.80, 0.92, 1, 0.88)
    val MistFlat = Color(0xFFA9B0B5)        // Kit.cs Mist
    val Faint = Color(0xCCADDBFF)           // Tone.Faint (0.68, 0.86, 1, 0.80)
    val FaintFlat = Color(0xFF80888E)       // Kit.cs Faint
    val Hairline = Color(0xFF23282C)        // Kit.cs Line
    val InputUnderline = Color(0xFF4B5359)  // Kit.cs & app.css underline

    // Accents
    val Cyan = Color(0xFF2494FF)            // Tone.Cyan (0.14, 0.58, 1)
    val Ink = Color(0xFF75D1FF)             // Tone.Ink (0.46, 0.82, 1)
    val Signal = Color(0xFF80DBED)          // DESIGN_SYSTEM.md Signal
    val Gold = Color(0xFFFFA326)            // Fx.hlsl GOLD (1, 0.64, 0.15) — Original deep focus
    val GoldInk = Color(0xFFFFCE78)
    val Crimson = Color(0xFFFF2126)         // Fx.hlsl CRIM (1, 0.13, 0.15)
    val CrimsonInk = Color(0xFFFFBDB2)      // Panel.cs Ink lerp (1, 0.74, 0.70)
    val Amber = Color(0xFFFFC75C)           // Tone.Amber (1, 0.78, 0.36)
    val AmberFlat = Color(0xFFF5B85C)       // DESIGN_SYSTEM.md Amber
    val Good = Color(0xFF75F5CC)            // Tone.Good (0.46, 0.96, 0.80)
    val ApertureBlade = Color(0xFFAEB7BD)   // cloud/app/icon.svg stroke
}

// Local bundled fonts matching ITACHI's assets/fonts (SIL OFL 1.1)
val OxaniumFontFamily = FontFamily(
    Font(R.font.oxanium, FontWeight.Light),
    Font(R.font.oxanium, FontWeight.Normal),
    Font(R.font.oxanium, FontWeight.Medium),
    Font(R.font.oxanium, FontWeight.SemiBold),
    Font(R.font.oxanium, FontWeight.Bold)
)

val AnekFontFamily = FontFamily(
    Font(R.font.anek_latin, FontWeight.Light),
    Font(R.font.anek_latin, FontWeight.Normal),
    Font(R.font.anek_latin, FontWeight.Medium),
    Font(R.font.anek_latin, FontWeight.SemiBold),
    Font(R.font.anek_latin, FontWeight.Bold)
)
