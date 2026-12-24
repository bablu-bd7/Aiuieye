package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Shadow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.example.R
import com.example.data.models.FocusTheme
import com.example.ui.theme.ItachiColors
import com.example.ui.theme.LocalTypographyPreset
import com.example.ui.theme.TextRole
import com.example.ui.theme.itachiTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Open, expansive AR spatial backdrop:
 * - Clean atmospheric radial void tinted to active mood
 * - Subtle perspective 3D horizon floor grid fading smoothly into distance
 * - Sparse floating depth dust specks (no heavy boxed border chrome)
 */
@Composable
fun CockpitVisorBackground(
    dimVisor: Boolean,
    deepFocus: Boolean,
    modifier: Modifier = Modifier
) {
    val focusTheme = LocalFocusTheme.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)
    val transition = rememberInfiniteTransition(label = "ar_drift")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift"
    )

    val centerGlow = when (focusTheme) {
        FocusTheme.Crimson -> Color(0xFF280307)
        FocusTheme.DeepGold -> Color(0xFF231404)
        FocusTheme.Standard -> Color(0xFF061932)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Infinite seamless AR void fading gently from subtle core glow to pure dark
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    centerGlow.copy(alpha = 0.92f),
                    if (dimVisor) Color(0xFF020307) else Color(0xFF04070E),
                    Color(0xFF000103)
                ),
                center = Offset(size.width / 2f, size.height * 0.45f),
                radius = size.maxDimension * 0.68f
            )
        )

        // Ultra-subtle ambient atmospheric aurora ring far behind the eye (zero boxy lines)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.11f), Color.Transparent),
                center = Offset(size.width / 2f, size.height * 0.46f),
                radius = size.minDimension * 0.72f
            ),
            radius = size.minDimension * 0.72f,
            center = Offset(size.width / 2f, size.height * 0.46f)
        )

        // Sparse floating ambient depth dust specks
        val specks = listOf(
            0.12f to 0.20f, 0.88f to 0.18f, 0.22f to 0.52f,
            0.79f to 0.46f, 0.33f to 0.14f, 0.67f to 0.26f,
            0.17f to 0.70f, 0.83f to 0.64f, 0.51f to 0.12f,
            0.40f to 0.82f, 0.63f to 0.78f
        )
        specks.forEachIndexed { idx, (fx, fy) ->
            val yShift = ((fy - drift * (0.07f + (idx % 3) * 0.03f)) % 1f + 1f) % 1f
            val alpha = 0.12f + (idx % 3) * 0.08f
            drawCircle(
                color = ink.copy(alpha = alpha),
                radius = (1.0f + (idx % 2) * 0.7f).dp.toPx(),
                center = Offset(fx * size.width, yShift * size.height)
            )
        }
    }
}

/**
 * Minimal frameless floating AR crown clock and compact utility icons.
 */
@Composable
fun CockpitCrownBar(
    deepFocus: Boolean,
    micOpen: Boolean,
    onOpenSettings: () -> Unit,
    onOpenCompanion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    val ink = activeInk(deepFocus)
    val now = remember { Date() }
    val timeStr = remember(now) { SimpleDateFormat("h:mm a", Locale.US).format(now) }
    val dateStr = remember(now) { SimpleDateFormat("EEE, d MMM", Locale.US).format(now) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = timeStr,
                style = itachiTextStyle(preset, TextRole.Numeral, 22f, tabular = true),
                color = ItachiColors.Ice,
                maxLines = 1
            )
            Text(
                text = dateStr.uppercase(),
                style = itachiTextStyle(preset, TextRole.Label, 10.5f),
                color = ink.copy(alpha = 0.78f),
                maxLines = 1
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (micOpen) {
                StatusDot(color = ItachiColors.Good, sizeDp = 9.dp)
                Spacer(Modifier.width(8.dp))
            }
            IconButton(
                onClick = onOpenCompanion,
                modifier = Modifier.testTag("open_companion_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhoneAndroid,
                    contentDescription = stringResource(R.string.cd_open_companion),
                    tint = ink.copy(alpha = 0.85f),
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("open_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_open_settings),
                    tint = ink.copy(alpha = 0.85f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

data class DockActionItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val lit: Boolean
)

private data class DockModePalette(
    val primary: Color,
    val primaryInk: Color,
    val secondary: Color,
    val secondaryInk: Color,
    val metalDark: Color,
    val metalMid: Color,
    val metalEdge: Color,
    val plateFill: Color
)

private fun paletteFor(theme: FocusTheme): DockModePalette = when (theme) {
    FocusTheme.Crimson -> DockModePalette(
        primary = ItachiColors.Crimson,
        primaryInk = ItachiColors.CrimsonInk,
        secondary = Color(0xFFFF5A1F),
        secondaryInk = Color(0xFFFFC599),
        metalDark = Color(0xFF120205),
        metalMid = Color(0xFF2B070E),
        metalEdge = Color(0xFFE08C93),
        plateFill = Color(0xFF140206)
    )
    FocusTheme.DeepGold -> DockModePalette(
        primary = ItachiColors.Gold,
        primaryInk = ItachiColors.GoldInk,
        secondary = Color(0xFFFF6F1A),
        secondaryInk = Color(0xFFFFD8A6),
        metalDark = Color(0xFF140B02),
        metalMid = Color(0xFF2E1A06),
        metalEdge = Color(0xFFE3C084),
        plateFill = Color(0xFF120A02)
    )
    FocusTheme.Standard -> DockModePalette(
        primary = Color(0xFF00D2FF),
        primaryInk = ItachiColors.Ink,
        secondary = ItachiColors.Cyan,
        secondaryInk = Color(0xFF9AC7FF),
        metalDark = Color(0xFF030A18),
        metalMid = Color(0xFF0B1F3F),
        metalEdge = Color(0xFF7CBDF0),
        plateFill = Color(0xFF030B1B)
    )
}

/**
 * Ornate spiked metallic/crystalline 5-orb bottom navigation bar:
 * - Swept gunmetal wing frame with glowing energy veins and bottom crystal spikes
 * - Alternating primary/secondary accent glow orbs locked strictly to the active FocusTheme
 * - Elevated center hero orb (TALK) with diamond crown spire & lower dagger point
 * - Animated layered plasma flames rising behind each orb
 * - Angled hexagonal beveled label plates directly beneath every orb
 * - Zero demo labels: uses TONI's exact 5 actions (TYPE, FOCUS/CRIMSON/DEEP, TALK, MENU, HUD/COCKPIT)
 */
@Composable
fun CockpitDock(
    deepFocus: Boolean,
    micOpen: Boolean,
    typingOpen: Boolean,
    activeSceneId: String?,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier,
    talkOnlyMode: Boolean = false
) {
    val preset = LocalTypographyPreset.current
    val focusTheme = LocalFocusTheme.current
    val targetPalette = remember(focusTheme) { paletteFor(focusTheme) }

    val animSpec = tween<Color>(durationMillis = 420)
    val primary by animateColorAsState(targetPalette.primary, animSpec, label = "dock_primary")
    val primaryInk by animateColorAsState(targetPalette.primaryInk, animSpec, label = "dock_primary_ink")
    val secondary by animateColorAsState(targetPalette.secondary, animSpec, label = "dock_secondary")
    val secondaryInk by animateColorAsState(targetPalette.secondaryInk, animSpec, label = "dock_secondary_ink")
    val metalDark by animateColorAsState(targetPalette.metalDark, animSpec, label = "dock_metal_dark")
    val metalMid by animateColorAsState(targetPalette.metalMid, animSpec, label = "dock_metal_mid")
    val metalEdge by animateColorAsState(targetPalette.metalEdge, animSpec, label = "dock_metal_edge")
    val plateFill by animateColorAsState(targetPalette.plateFill, animSpec, label = "dock_plate_fill")

    val infiniteTransition = rememberInfiniteTransition(label = "dock_energy")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dock_flame_phase"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dock_pulse"
    )

    val activeId = when {
        typingOpen -> "type"
        activeSceneId == "review" -> "review"
        else -> "talk"
    }

    val items = listOf(
        DockActionItem("type", "TYPE", Icons.Outlined.Keyboard, activeId == "type"),
        DockActionItem(
            id = "deep",
            label = when (focusTheme) {
                FocusTheme.Crimson -> "CRIMSON"
                FocusTheme.DeepGold -> "DEEP"
                FocusTheme.Standard -> "FOCUS"
            },
            icon = if (deepFocus) Icons.Rounded.Visibility else Icons.Outlined.Visibility,
            lit = deepFocus
        ),
        DockActionItem("talk", "TALK", Icons.Rounded.Mic, activeId == "talk"),
        DockActionItem("review", "MENU", Icons.Outlined.Tune, activeId == "review"),
        DockActionItem(
            id = "hud",
            label = if (talkOnlyMode) "COCKPIT" else "HUD",
            icon = Icons.Outlined.GridView,
            lit = false
        )
    )

    // Center TALK orb blends primary & secondary; side slots alternate primary / secondary
    fun slotColors(index: Int): Pair<Color, Color> = when (index) {
        0, 3 -> primary to primaryInk
        1, 4 -> secondary to secondaryInk
        else -> primary to primaryInk
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .height(118.dp)
        ) {
            val wDp = maxWidth
            val compact = wDp < 375.dp
            val sideOrbSize = if (compact) 40.dp else 44.dp
            val heroOrbSize = if (compact) 54.dp else 60.dp

            // Fractional X anchors aligned across frame, orbs, flames, and hexagonal plates
            val slotFractions = floatArrayOf(0.115f, 0.29f, 0.50f, 0.71f, 0.885f)

            // 1. Background ornate metallic wing frame, energy veins, flames, spikes, and orb wells
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val sideOrbR = sideOrbSize.toPx() / 2f
                val heroOrbR = heroOrbSize.toPx() / 2f
                val sideOrbCy = h * 0.455f
                val heroOrbCy = h * 0.39f
                val slotXs = slotFractions.map { it * w }

                val micBoost = if (micOpen) pulse else 1f

                // Outer swept atmospheric aura under the bar
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = 0.22f * micBoost), secondary.copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.48f),
                        radius = w * 0.52f
                    ),
                    topLeft = Offset(0f, h * 0.08f),
                    size = Size(w, h * 0.86f)
                )

                // Rising organic flame wisps behind each orb (center hero burns highest)
                slotXs.forEachIndexed { idx, cx ->
                    val isHero = idx == 2
                    val (cMain, cInk) = slotColors(idx)
                    val flameColor = if (isHero) secondary else cMain
                    val cy = if (isHero) heroOrbCy else sideOrbCy
                    val r = if (isHero) heroOrbR else sideOrbR
                    val isLit = items[idx].lit || (isHero && micOpen)
                    val intensity = when {
                        isHero && micOpen -> 1.15f
                        isHero -> 0.98f
                        isLit -> 0.92f
                        else -> 0.58f
                    }
                    drawOrbFlames(
                        cx = cx,
                        cy = cy,
                        orbRadius = r,
                        color = flameColor,
                        coreInk = cInk,
                        phase = phase + idx * 1.18f,
                        intensity = intensity,
                        isHero = isHero
                    )
                }

                // Ornate outer spiked metallic chassis wing silhouette
                val wingPath = Path().apply {
                    // Left far horn spike
                    moveTo(w * 0.008f, h * 0.31f)
                    lineTo(w * 0.085f, h * 0.38f)
                    quadraticTo(w * 0.145f, h * 0.26f, slotXs[0] + sideOrbR * 0.82f, h * 0.31f)
                    lineTo(w * 0.205f, h * 0.42f)
                    // Bridge to slot 1
                    quadraticTo(w * 0.245f, h * 0.32f, slotXs[1] + sideOrbR * 0.72f, h * 0.35f)
                    // Rising wing blade into center crest
                    lineTo(w * 0.365f, h * 0.36f)
                    lineTo(w * 0.34f, h * 0.27f)
                    quadraticTo(w * 0.415f, h * 0.27f, w * 0.452f, h * 0.18f)
                    // Tall center spire apex
                    lineTo(w * 0.50f, h * 0.025f)
                    lineTo(w * 0.548f, h * 0.18f)
                    quadraticTo(w * 0.585f, h * 0.27f, w * 0.66f, h * 0.27f)
                    lineTo(w * 0.635f, h * 0.36f)
                    // Bridge to slot 3
                    lineTo(slotXs[3] - sideOrbR * 0.72f, h * 0.35f)
                    quadraticTo(w * 0.755f, h * 0.32f, w * 0.795f, h * 0.42f)
                    // Right side wing horn spike
                    lineTo(slotXs[4] - sideOrbR * 0.82f, h * 0.31f)
                    quadraticTo(w * 0.855f, h * 0.26f, w * 0.915f, h * 0.38f)
                    lineTo(w * 0.992f, h * 0.31f)
                    // Right swept lower jaw & spike
                    lineTo(w * 0.955f, h * 0.56f)
                    lineTo(w * 0.985f, h * 0.72f)
                    lineTo(w * 0.922f, h * 0.78f)
                    lineTo(w * 0.945f, h * 0.89f)
                    lineTo(slotXs[4] - sideOrbR * 0.1f, h * 0.84f)
                    // Under-slot 3 crystal point
                    lineTo(slotXs[3], h * 0.915f)
                    lineTo(w * 0.64f, h * 0.83f)
                    // Center deep downward dagger spire
                    lineTo(w * 0.555f, h * 0.88f)
                    lineTo(w * 0.50f, h * 0.99f)
                    lineTo(w * 0.445f, h * 0.88f)
                    lineTo(w * 0.36f, h * 0.83f)
                    // Under-slot 1 crystal point
                    lineTo(slotXs[1], h * 0.915f)
                    lineTo(slotXs[0] + sideOrbR * 0.1f, h * 0.84f)
                    // Left swept lower jaw & spike
                    lineTo(w * 0.055f, h * 0.89f)
                    lineTo(w * 0.078f, h * 0.78f)
                    lineTo(w * 0.015f, h * 0.72f)
                    lineTo(w * 0.045f, h * 0.56f)
                    close()
                }

                // Deep gunmetal body fill
                drawPath(
                    path = wingPath,
                    brush = Brush.verticalGradient(
                        0.0f to metalMid,
                        0.45f to metalDark,
                        1.0f to Color(0xFF010205)
                    )
                )

                // Outer glowing metallic rim stroke
                drawPath(
                    path = wingPath,
                    brush = Brush.horizontalGradient(
                        0.0f to primary,
                        0.28f to secondary,
                        0.50f to primaryInk,
                        0.72f to primary,
                        1.0f to secondary
                    ),
                    style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Miter)
                )

                // Inner specular chrome highlight edge
                drawPath(
                    path = wingPath,
                    color = metalEdge.copy(alpha = 0.45f),
                    style = Stroke(width = 0.8.dp.toPx(), join = StrokeJoin.Miter)
                )

                // Horizontal glowing plasma vein conduit linking all 5 orbs
                drawLine(
                    brush = Brush.horizontalGradient(
                        0.0f to primary.copy(alpha = 0.15f),
                        0.15f to primary.copy(alpha = 0.85f),
                        0.32f to secondary.copy(alpha = 0.90f),
                        0.50f to primaryInk,
                        0.68f to primary.copy(alpha = 0.90f),
                        0.85f to secondary.copy(alpha = 0.85f),
                        1.0f to secondary.copy(alpha = 0.15f)
                    ),
                    start = Offset(w * 0.06f, h * 0.54f),
                    end = Offset(w * 0.94f, h * 0.54f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Secondary subtle lower arc connecting the outer wing blades through the bottom spire
                val lowerArc = Path().apply {
                    moveTo(w * 0.07f, h * 0.72f)
                    quadraticTo(w * 0.28f, h * 0.84f, w * 0.50f, h * 0.94f)
                    quadraticTo(w * 0.72f, h * 0.84f, w * 0.93f, h * 0.72f)
                }
                drawPath(
                    path = lowerArc,
                    brush = Brush.horizontalGradient(
                        0.0f to primary.copy(alpha = 0.6f),
                        0.5f to secondaryInk.copy(alpha = 0.9f),
                        1.0f to secondary.copy(alpha = 0.6f)
                    ),
                    style = Stroke(width = 1.4.dp.toPx())
                )

                // Center top diamond gem crest above TALK orb
                val gemCy = h * 0.13f
                val gemPath = Path().apply {
                    moveTo(w * 0.50f, gemCy - 10.dp.toPx())
                    lineTo(w * 0.50f + 5.5.dp.toPx(), gemCy)
                    lineTo(w * 0.50f, gemCy + 8.dp.toPx())
                    lineTo(w * 0.50f - 5.5.dp.toPx(), gemCy)
                    close()
                }
                drawPath(gemPath, color = primaryInk.copy(alpha = 0.92f))
                drawPath(gemPath, color = secondary, style = Stroke(width = 1.2.dp.toPx()))

                // Left & right subtle side blade inner slashes
                drawLine(
                    color = primaryInk.copy(alpha = 0.55f),
                    start = Offset(w * 0.025f, h * 0.34f),
                    end = Offset(w * 0.075f, h * 0.45f),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = secondaryInk.copy(alpha = 0.55f),
                    start = Offset(w * 0.975f, h * 0.34f),
                    end = Offset(w * 0.925f, h * 0.45f),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Bottom spire center diamond needle glow
                val botGemY = h * 0.92f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryInk.copy(alpha = 0.9f), primary.copy(alpha = 0.2f), Color.Transparent),
                        center = Offset(w * 0.50f, botGemY),
                        radius = 12.dp.toPx()
                    ),
                    radius = 12.dp.toPx(),
                    center = Offset(w * 0.50f, botGemY)
                )

                // 5 Circular double-ringed glowing energy orbs
                slotXs.forEachIndexed { idx, cx ->
                    val isHero = idx == 2
                    val (cMain, cInk) = slotColors(idx)
                    val orbCy = if (isHero) heroOrbCy else sideOrbCy
                    val r = if (isHero) heroOrbR else sideOrbR
                    val isLit = items[idx].lit || (isHero && micOpen)
                    val swirlTint = if (isHero) secondary else cMain

                    // Outer halo bloom
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                cMain.copy(alpha = if (isLit) 0.56f * micBoost else 0.30f),
                                swirlTint.copy(alpha = if (isLit) 0.22f else 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(cx, orbCy),
                            radius = r * 1.48f
                        ),
                        radius = r * 1.48f,
                        center = Offset(cx, orbCy)
                    )

                    // Metallic dark outer collar
                    drawCircle(
                        brush = Brush.verticalGradient(
                            0.0f to metalEdge.copy(alpha = 0.85f),
                            0.5f to metalMid,
                            1.0f to metalDark
                        ),
                        radius = r + 3.dp.toPx(),
                        center = Offset(cx, orbCy)
                    )

                    // Plasma core sphere fill
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                if (isLit) cMain.copy(alpha = 0.55f) else cMain.copy(alpha = 0.28f),
                                if (isHero) swirlTint.copy(alpha = 0.36f) else metalMid.copy(alpha = 0.92f),
                                Color(0xFF010206)
                            ),
                            center = Offset(cx, orbCy - r * 0.14f),
                            radius = r
                        ),
                        radius = r,
                        center = Offset(cx, orbCy)
                    )

                    // Swirling dashed energy ring inside the orb
                    val arcOffset = ((phase * 180f / PI.toFloat()) * (if (idx % 2 == 0) 1f else -1f))
                    drawCircle(
                        color = (if (isHero) secondaryInk else cInk).copy(alpha = if (isLit) 0.65f else 0.30f),
                        radius = r * 0.78f,
                        center = Offset(cx, orbCy),
                        style = Stroke(
                            width = (if (isHero) 2.dp else 1.2.dp).toPx(),
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(r * 0.55f, r * 0.32f),
                                arcOffset * 0.35f
                            )
                        )
                    )

                    // Crisp glowing inner bevel ring
                    drawCircle(
                        brush = Brush.verticalGradient(
                            0.0f to cInk,
                            0.48f to cMain,
                            1.0f to swirlTint.copy(alpha = 0.9f)
                        ),
                        radius = r,
                        center = Offset(cx, orbCy),
                        style = Stroke(width = (if (isHero) 2.6.dp else 1.8.dp).toPx())
                    )

                    // Upper glass specular crescent highlight
                    drawArc(
                        color = Color.White.copy(alpha = if (isLit) 0.52f else 0.28f),
                        startAngle = 212f,
                        sweepAngle = 116f,
                        useCenter = false,
                        topLeft = Offset(cx - r * 0.74f, orbCy - r * 0.74f),
                        size = Size(r * 1.48f, r * 1.48f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // 5 Angled hexagonal beveled label plates overlapping lower orb rims
                slotXs.forEachIndexed { idx, cx ->
                    val isHero = idx == 2
                    val (cMain, cInk) = slotColors(idx)
                    val plateW = if (isHero) w * 0.245f else w * 0.168f
                    val plateH = if (isHero) 24.dp.toPx() else 20.dp.toPx()
                    val plateCy = if (isHero) h * 0.715f else h * 0.705f
                    val tip = if (isHero) 11.dp.toPx() else 7.5.dp.toPx()
                    val isLit = items[idx].lit || (isHero && micOpen)

                    val plate = Path().apply {
                        moveTo(cx - plateW / 2f, plateCy)
                        lineTo(cx - plateW / 2f + tip, plateCy - plateH / 2f)
                        lineTo(cx + plateW / 2f - tip, plateCy - plateH / 2f)
                        lineTo(cx + plateW / 2f, plateCy)
                        lineTo(cx + plateW / 2f - tip, plateCy + plateH / 2f)
                        lineTo(cx - plateW / 2f + tip, plateCy + plateH / 2f)
                        close()
                    }

                    // Outer dark chamfer backing shadow
                    drawPath(
                        path = plate,
                        brush = Brush.verticalGradient(
                            0.0f to (if (isLit) cMain.copy(alpha = 0.28f) else metalMid),
                            0.5f to plateFill,
                            1.0f to Color(0xFF010204)
                        )
                    )
                    // Razor neon beveled plate border
                    drawPath(
                        path = plate,
                        brush = Brush.verticalGradient(
                            0.0f to cInk.copy(alpha = if (isLit) 1f else 0.78f),
                            0.5f to cMain.copy(alpha = if (isLit) 0.95f else 0.68f),
                            1.0f to cInk.copy(alpha = if (isLit) 0.90f else 0.62f)
                        ),
                        style = Stroke(width = (if (isHero) 1.9.dp else 1.4.dp).toPx(), join = StrokeJoin.Miter)
                    )
                }
            }

            // 2. Interactive accessible hitboxes, Material icons, and crisp uppercase label text
            items.forEachIndexed { idx, item ->
                val isHero = idx == 2
                val (cMain, cInk) = slotColors(idx)
                val isLit = item.lit || (isHero && micOpen)
                val interaction = remember { MutableInteractionSource() }
                val slotWidth = if (isHero) wDp * 0.245f else wDp * 0.175f
                val centerX = wDp * slotFractions[idx]
                val orbSize = if (isHero) heroOrbSize else sideOrbSize
                val orbTopOffset = if (isHero) (46.dp - orbSize / 2f) else (53.7.dp - orbSize / 2f)
                val plateTopOffset = if (isHero) 72.4.dp else 72.2.dp
                val plateHeight = if (isHero) 24.dp else 22.dp
                val iconTint = if (isLit) cInk else cMain.copy(alpha = 0.95f)

                Box(
                    modifier = Modifier
                        .offset(x = centerX - slotWidth / 2f, y = 10.dp)
                        .width(slotWidth)
                        .height(98.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("dock_${item.id.replace('.', '_')}")
                        .clickable(
                            interactionSource = interaction,
                            indication = ripple(color = cMain, bounded = false, radius = orbSize * 0.75f),
                            onClick = { onAction(item.id) }
                        )
                ) {
                    // Glowing orb icon
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = orbTopOffset - 10.dp)
                            .size(orbSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = iconTint,
                            modifier = Modifier.size(if (isHero) 30.dp else 21.dp)
                        )
                    }

                    // Crisp angled hexagonal plate label
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = plateTopOffset - 10.dp)
                            .height(plateHeight)
                            .fillMaxWidth()
                            .padding(horizontal = if (isHero) 6.dp else 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.label,
                            style = itachiTextStyle(
                                preset,
                                TextRole.Label,
                                sizeSp = if (isHero) 12.5f else if (compact) 7.6f else 8.6f
                            ).copy(
                                fontWeight = if (isHero) FontWeight.ExtraBold else FontWeight.Bold,
                                fontStyle = FontStyle.Italic,
                                letterSpacing = if (isHero) 1.0.sp else 0.35.sp,
                                shadow = Shadow(
                                    color = cMain.copy(alpha = if (isLit) 0.95f else 0.65f),
                                    blurRadius = if (isHero) 10f else 6f
                                )
                            ),
                            color = if (isLit) ItachiColors.Ice else cInk,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawOrbFlames(
    cx: Float,
    cy: Float,
    orbRadius: Float,
    color: Color,
    coreInk: Color,
    phase: Float,
    intensity: Float,
    isHero: Boolean
) {
    val sway1 = sin(phase) * orbRadius * 0.14f
    val sway2 = cos(phase * 1.3f) * orbRadius * 0.12f
    val heightScale = (if (isHero) 1.55f else 1.26f) * intensity

    // Three layered organic flame tongues rising above the orb
    val outerTongue = Path().apply {
        moveTo(cx - orbRadius * 0.88f, cy + orbRadius * 0.05f)
        cubicTo(
            cx - orbRadius * 1.08f, cy - orbRadius * 0.72f,
            cx - orbRadius * 0.42f + sway1, cy - orbRadius * (0.98f * heightScale),
            cx + sway2 * 0.6f, cy - orbRadius * (1.22f * heightScale)
        )
        cubicTo(
            cx + orbRadius * 0.48f + sway1, cy - orbRadius * (0.95f * heightScale),
            cx + orbRadius * 1.08f, cy - orbRadius * 0.70f,
            cx + orbRadius * 0.88f, cy + orbRadius * 0.05f
        )
        close()
    }
    drawPath(
        path = outerTongue,
        brush = Brush.verticalGradient(
            0.0f to color.copy(alpha = 0f),
            0.35f to color.copy(alpha = 0.36f * intensity.coerceAtMost(1.2f)),
            1.0f to color.copy(alpha = 0.72f)
        )
    )

    // Left flickering side wisp
    val leftWisp = Path().apply {
        moveTo(cx - orbRadius * 0.92f, cy - orbRadius * 0.1f)
        cubicTo(
            cx - orbRadius * 1.18f + sway2, cy - orbRadius * 0.68f,
            cx - orbRadius * 0.85f + sway1, cy - orbRadius * (0.95f * heightScale * 0.86f),
            cx - orbRadius * 0.38f + sway1, cy - orbRadius * (0.85f * heightScale * 0.95f)
        )
        lineTo(cx - orbRadius * 0.25f, cy - orbRadius * 0.25f)
        close()
    }
    drawPath(
        path = leftWisp,
        color = coreInk.copy(alpha = 0.28f * intensity.coerceAtMost(1.2f))
    )

    // Right flickering side wisp
    val rightWisp = Path().apply {
        moveTo(cx + orbRadius * 0.92f, cy - orbRadius * 0.1f)
        cubicTo(
            cx + orbRadius * 1.18f - sway1, cy - orbRadius * 0.68f,
            cx + orbRadius * 0.85f - sway2, cy - orbRadius * (0.95f * heightScale * 0.86f),
            cx + orbRadius * 0.38f - sway2, cy - orbRadius * (0.85f * heightScale * 0.95f)
        )
        lineTo(cx + orbRadius * 0.25f, cy - orbRadius * 0.25f)
        close()
    }
    drawPath(
        path = rightWisp,
        color = coreInk.copy(alpha = 0.28f * intensity.coerceAtMost(1.2f))
    )
}

