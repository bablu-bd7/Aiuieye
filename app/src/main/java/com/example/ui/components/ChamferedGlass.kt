package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.models.FocusTheme
import com.example.ui.theme.ItachiColors
import com.example.ui.theme.LocalTypographyPreset
import com.example.ui.theme.TextRole
import com.example.ui.theme.itachiTextStyle
import kotlin.math.exp

/** Current HUD mood theme (Cyan Standard, Crimson 3D, or Deep Focus Gold 3D). */
val LocalFocusTheme = staticCompositionLocalOf { FocusTheme.Standard }

@Composable
fun activeAccent(deepFocus: Boolean): Color = when (LocalFocusTheme.current) {
    FocusTheme.Crimson -> ItachiColors.Crimson
    FocusTheme.DeepGold -> ItachiColors.Gold
    FocusTheme.Standard -> if (deepFocus) ItachiColors.Gold else ItachiColors.Cyan
}

@Composable
fun activeInk(deepFocus: Boolean): Color = when (LocalFocusTheme.current) {
    FocusTheme.Crimson -> ItachiColors.CrimsonInk
    FocusTheme.DeepGold -> ItachiColors.GoldInk
    FocusTheme.Standard -> if (deepFocus) ItachiColors.GoldInk else ItachiColors.Ink
}

/**
 * Spatial AR floating glass pane with optional 3D perspective tilt (rotationX / rotationY),
 * ultra-clean translucent fill, soft rim light, and chamfered corners.
 */
@Composable
fun ChamferedGlassPanel(
    modifier: Modifier = Modifier,
    deepFocus: Boolean = false,
    chamfer: Dp = 16.dp,
    compact: Boolean = false,
    rightSide: Boolean = false,
    showRail: Boolean = false,
    density: Float = 0.62f,
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    content: @Composable BoxScope.() -> Unit
) {
    val focusTheme = LocalFocusTheme.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)
    val edgeLight = Color(
        red = accent.red * 0.58f + ItachiColors.Ice.red * 0.42f,
        green = accent.green * 0.58f + ItachiColors.Ice.green * 0.42f,
        blue = accent.blue * 0.58f + ItachiColors.Ice.blue * 0.42f,
        alpha = 1f
    )
    val topTint = when {
        focusTheme == FocusTheme.Crimson -> if (compact) ItachiColors.GlassChipCrimsonTop else ItachiColors.GlassCrimsonTop
        focusTheme == FocusTheme.DeepGold || deepFocus -> ItachiColors.GlassGoldTop
        compact -> ItachiColors.GlassChipTop
        else -> ItachiColors.GlassSheetTop
    }
    val botTint = when {
        focusTheme == FocusTheme.Crimson -> if (compact) ItachiColors.GlassChipCrimsonBot else ItachiColors.GlassCrimsonBot
        focusTheme == FocusTheme.DeepGold || deepFocus -> ItachiColors.GlassGoldBot
        compact -> ItachiColors.GlassChipBot
        else -> ItachiColors.GlassSheetBot
    }

    val spatialMod = if (tiltX != 0f || tiltY != 0f) {
        modifier.graphicsLayer {
            rotationX = tiltX
            rotationY = tiltY
            cameraDistance = 16f * this.density
        }
    } else {
        modifier
    }

    Box(
        modifier = spatialMod.drawBehind {
            val c = chamfer.toPx().coerceAtMost(minOf(size.width, size.height) * 0.45f)
            val path = buildChamferPath(size, c, allCorners = !compact, rightSide = rightSide)

            // Soft floating AR back-glow halo
            if (!compact) {
                drawPath(
                    path = path,
                    color = accent.copy(alpha = 0.08f),
                    style = Stroke(width = 8.dp.toPx())
                )
            }

            // Ultra-clean translucent floating glass
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(topTint.copy(alpha = density), botTint.copy(alpha = density * 0.78f))
                )
            )

            // Subtle upper holographic sheen
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.42f
                )
            )

            // Crisp razor glass border
            drawPath(
                path = path,
                color = edgeLight.copy(alpha = 0.50f),
                style = Stroke(width = 0.9.dp.toPx())
            )

            // Bright corner specular ticks for spatial depth
            if (!compact && size.width > 90.dp.toPx()) {
                drawLine(
                    color = ink.copy(alpha = 0.9f),
                    start = Offset(size.width * 0.22f, 0.7.dp.toPx()),
                    end = Offset(size.width * 0.40f, 0.7.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx()
                )
                drawLine(
                    color = ink.copy(alpha = 0.75f),
                    start = Offset(size.width * 0.62f, size.height - 0.7.dp.toPx()),
                    end = Offset(size.width * 0.78f, size.height - 0.7.dp.toPx()),
                    strokeWidth = 1.6.dp.toPx()
                )
            }

            if (showRail) {
                val rx = if (rightSide) size.width + 4.dp.toPx() else -4.dp.toPx()
                val midY = size.height / 2f
                val half = size.height * 0.26f
                drawLine(
                    color = accent.copy(alpha = 0.52f),
                    start = Offset(rx, midY - half),
                    end = Offset(rx, midY + half),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        },
        content = content
    )
}

fun buildChamferPath(size: Size, c: Float, allCorners: Boolean, rightSide: Boolean): Path = Path().apply {
    val w = size.width
    val h = size.height
    if (allCorners) {
        moveTo(c, 0f)
        lineTo(w - c, 0f)
        lineTo(w, c)
        lineTo(w, h - c)
        lineTo(w - c, h)
        lineTo(c, h)
        lineTo(0f, h - c)
        lineTo(0f, c)
        close()
    } else if (rightSide) {
        moveTo(0f, 0f)
        lineTo(w, 0f)
        lineTo(w, h)
        lineTo(c, h)
        lineTo(0f, h - c)
        close()
    } else {
        moveTo(0f, 0f)
        lineTo(w, 0f)
        lineTo(w, h - c)
        lineTo(w - c, h)
        lineTo(0f, h)
        close()
    }
}

@Composable
fun ItachiPanelHeader(
    title: String,
    deepFocus: Boolean,
    modifier: Modifier = Modifier,
    rightBadge: String? = null,
    isDemo: Boolean = false,
    onClose: (() -> Unit)? = null
) {
    val preset = LocalTypographyPreset.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height
                drawLine(
                    color = accent.copy(alpha = 0.25f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 0.9.dp.toPx()
                )
                drawLine(
                    color = ink,
                    start = Offset(0f, y),
                    end = Offset(42.dp.toPx().coerceAtMost(size.width * 0.28f), y),
                    strokeWidth = 1.8.dp.toPx()
                )
            }
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title.uppercase(),
            style = itachiTextStyle(preset, TextRole.Title, 13f),
            color = ItachiColors.Ice,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (rightBadge != null) {
                Text(
                    text = rightBadge,
                    style = itachiTextStyle(preset, TextRole.Label, 11f),
                    color = ItachiColors.Faint,
                    modifier = Modifier.padding(end = if (onClose != null) 4.dp else 0.dp)
                )
            }
            if (onClose != null) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("panel_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_panel),
                        tint = ItachiColors.Ice.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SegmentedMeter(
    value: Float,
    color: Color,
    modifier: Modifier = Modifier,
    cells: Int = 34
) {
    val clamped = value.coerceIn(0f, 1f)
    Canvas(modifier = modifier.fillMaxWidth().height(8.dp)) {
        val cellPitch = size.width / cells
        val cellWidth = cellPitch * 0.76f
        val top = 1.dp.toPx()
        val cellHeight = size.height - 2.dp.toPx()
        for (i in 0 until cells) {
            val cellCenterNorm = (i + 0.5f) / cells
            val isLit = clamped > 0f && cellCenterNorm <= clamped
            val tipGlow = if (isLit) exp(-kotlin.math.abs(cellCenterNorm - clamped) * 16f) else 0f
            val drawColor = if (isLit) {
                Color(
                    red = (color.red * (0.65f + 0.35f * tipGlow) + ItachiColors.Ice.red * (0.35f + 0.45f * tipGlow)).coerceIn(0f, 1f),
                    green = (color.green * (0.65f + 0.35f * tipGlow) + ItachiColors.Ice.green * (0.35f + 0.45f * tipGlow)).coerceIn(0f, 1f),
                    blue = (color.blue * (0.65f + 0.35f * tipGlow) + ItachiColors.Ice.blue * (0.35f + 0.45f * tipGlow)).coerceIn(0f, 1f),
                    alpha = 1f
                )
            } else {
                color.copy(alpha = 0.18f)
            }
            drawRect(
                color = drawColor,
                topLeft = Offset(i * cellPitch + (cellPitch - cellWidth) / 2f, top),
                size = Size(cellWidth, cellHeight)
            )
        }
    }
}

@Composable
fun ItachiActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    deepFocus: Boolean = false,
    tone: Color? = null,
    testTag: String = "itachi_button"
) {
    val preset = LocalTypographyPreset.current
    val focusTheme = LocalFocusTheme.current
    val accent = tone ?: activeAccent(deepFocus)
    val interaction = remember { MutableInteractionSource() }
    val idleFill = when {
        focusTheme == FocusTheme.Crimson -> ItachiColors.GlassChipCrimsonTop
        focusTheme == FocusTheme.DeepGold || deepFocus -> ItachiColors.GlassGoldTop
        else -> ItachiColors.GlassChipTop
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(38.dp)
            .testTag(testTag)
            .drawBehind {
                val c = 7.dp.toPx()
                val path = buildChamferPath(size, c, allCorners = false, rightSide = false)
                drawPath(
                    path = path,
                    color = if (selected) accent.copy(alpha = 0.24f) else idleFill.copy(alpha = 0.46f)
                )
                drawPath(
                    path = path,
                    color = if (selected) accent.copy(alpha = 0.92f) else accent.copy(alpha = 0.34f),
                    style = Stroke(width = 0.9.dp.toPx())
                )
                if (tone != null && selected) {
                    drawLine(
                        color = tone,
                        start = Offset(2.dp.toPx(), size.height - 1.5.dp.toPx()),
                        end = Offset(size.width - c - 2.dp.toPx(), size.height - 1.5.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = accent),
                onClick = onClick
            )
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = itachiTextStyle(preset, TextRole.Label, 12f),
            color = if (selected) ItachiColors.Ice else ItachiColors.Mist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun DrawScope.drawCornerBrackets(
    topLeft: Offset,
    boxSize: Size,
    arm: Float,
    color: Color,
    strokeWidth: Float
) {
    val x0 = topLeft.x
    val y0 = topLeft.y
    val x1 = x0 + boxSize.width
    val y1 = y0 + boxSize.height
    drawLine(color, Offset(x0, y0), Offset(x0 + arm, y0), strokeWidth)
    drawLine(color, Offset(x0, y0), Offset(x0, y0 + arm), strokeWidth)
    drawLine(color, Offset(x1, y0), Offset(x1 - arm, y0), strokeWidth)
    drawLine(color, Offset(x1, y0), Offset(x1, y0 + arm), strokeWidth)
    drawLine(color, Offset(x0, y1), Offset(x0 + arm, y1), strokeWidth)
    drawLine(color, Offset(x0, y1), Offset(x0, y1 - arm), strokeWidth)
    drawLine(color, Offset(x1, y1), Offset(x1 - arm, y1), strokeWidth)
    drawLine(color, Offset(x1, y1), Offset(x1, y1 - arm), strokeWidth)
}

@Composable
fun SpacerLine(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(1.dp).drawBehind {
        drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
    })
}

@Composable
fun StatusDot(color: Color, sizeDp: Dp = 8.dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        drawCircle(color = color.copy(alpha = 0.25f), radius = size.minDimension * 0.5f)
        drawCircle(color = color, radius = size.minDimension * 0.28f)
    }
}
