package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.models.AccountLink
import com.example.data.models.SystemReadings
import com.example.ui.theme.ItachiColors
import com.example.ui.theme.LocalTypographyPreset
import com.example.ui.theme.TextRole
import com.example.ui.theme.itachiTextStyle
import java.util.Locale

@Composable
fun SystemVitalsCard(
    readings: SystemReadings,
    deepFocus: Boolean,
    modifier: Modifier = Modifier,
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    onOpenInstrument: (() -> Unit)? = null
) {
    val preset = LocalTypographyPreset.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)
    val hasData = readings.hasTelemetry

    val rows = listOf(
        Triple(Icons.Outlined.Memory, "Processor" to if (hasData) readings.cpu else 0f, if (hasData) "${(readings.cpu * 100).toInt()}%" else "—"),
        Triple(Icons.Outlined.Memory, "Memory" to if (hasData) readings.ram else 0f, if (hasData) "${(readings.ram * 100).toInt()}%" else "—"),
        Triple(Icons.Outlined.Monitor, "Graphics" to if (hasData) readings.gpu else 0f, if (hasData) "${(readings.gpu * 100).toInt()}%" else "—")
    )

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = false,
        tiltX = tiltX,
        tiltY = tiltY,
        density = 0.56f,
        modifier = modifier
            .fillMaxWidth()
            .then(if (onOpenInstrument != null) Modifier.clickable(onClick = onOpenInstrument) else Modifier)
            .testTag("vitals_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            ItachiPanelHeader(
                title = "System",
                deepFocus = deepFocus,
                rightBadge = if (hasData) "Live" else "No feed"
            )
            Spacer(Modifier.height(10.dp))
            rows.forEach { (icon, pair, valueText) ->
                val (label, fraction) = pair
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = label,
                        style = itachiTextStyle(preset, TextRole.Label, 12f),
                        color = ItachiColors.Mist,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = valueText,
                        style = itachiTextStyle(preset, TextRole.Numeral, 12.5f),
                        color = if (hasData) ItachiColors.Ice else ItachiColors.Faint
                    )
                }
                Spacer(Modifier.height(4.dp))
                SegmentedMeter(value = fraction, color = accent, cells = 28)
                Spacer(Modifier.height(9.dp))
            }
            SpacerLine(accent.copy(alpha = 0.25f))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.SwapVert, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (hasData) "Down ${String.format(Locale.US, "%.1f", readings.downMbps)} MB/s" else "Net —",
                        style = itachiTextStyle(preset, TextRole.Numeral, 11.5f),
                        color = ItachiColors.Faint
                    )
                }
                if (hasData) {
                    Text(
                        text = "Up ${String.format(Locale.US, "%.1f", readings.upMbps)} MB/s",
                        style = itachiTextStyle(preset, TextRole.Numeral, 11.5f),
                        color = ItachiColors.Ice
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceAssistantCard(
    stateLabel: String,
    note: String,
    micOpen: Boolean,
    voiceLevels: List<Float>,
    deepFocus: Boolean,
    modifier: Modifier = Modifier,
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    onToggleMic: () -> Unit = {}
) {
    val preset = LocalTypographyPreset.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = true,
        tiltX = tiltX,
        tiltY = tiltY,
        density = 0.56f,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleMic)
            .testTag("voice_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            ItachiPanelHeader("Voice", deepFocus = deepFocus, rightBadge = stateLabel)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .drawBehind {
                            val r = size.minDimension / 2f
                            drawCircle(
                                color = if (micOpen) ItachiColors.Good else accent,
                                radius = r - 1.5.dp.toPx(),
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = "Voice toggle",
                        tint = if (micOpen) ItachiColors.Good else ItachiColors.Ice,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                ) {
                    val count = 36
                    val step = size.width / count
                    val midY = size.height / 2f
                    for (i in 0 until count) {
                        val lv = voiceLevels.getOrElse(i % voiceLevels.size) { 0.04f }
                        val halfH = 1.2.dp.toPx() + lv * (size.height * 0.42f)
                        val x = (i + 0.5f) * step
                        drawLine(
                            color = if (lv > 0.25f) ink else accent.copy(alpha = 0.45f),
                            start = Offset(x, midY - halfH),
                            end = Offset(x, midY + halfH),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            if (note.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = note,
                    style = itachiTextStyle(preset, TextRole.Body, 11.5f),
                    color = ItachiColors.Faint
                )
            }
        }
    }
}

@Composable
fun AccountsLinksCard(
    accounts: List<AccountLink>,
    deepFocus: Boolean,
    modifier: Modifier = Modifier,
    onOpenConnections: (() -> Unit)? = null
) {
    val preset = LocalTypographyPreset.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)
    val connectedCount = accounts.count { it.isConnected }

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = true,
        density = 0.56f,
        modifier = modifier
            .fillMaxWidth()
            .then(if (onOpenConnections != null) Modifier.clickable(onClick = onOpenConnections) else Modifier)
            .testTag("links_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            ItachiPanelHeader(
                title = "Accounts",
                deepFocus = deepFocus,
                rightBadge = "$connectedCount/${accounts.size}"
            )
            Spacer(Modifier.height(8.dp))
            if (accounts.isEmpty()) {
                Text(
                    text = "No accounts linked",
                    style = itachiTextStyle(preset, TextRole.Body, 12.5f),
                    color = ItachiColors.Faint
                )
            } else {
                accounts.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { link ->
                            val ok = link.isConnected
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = accountIcon(link.id),
                                    contentDescription = link.name,
                                    tint = if (ok) ItachiColors.Good else ink.copy(alpha = 0.65f),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = link.name,
                                    style = itachiTextStyle(preset, TextRole.Label, 12f),
                                    color = if (ok) ItachiColors.Ice else ItachiColors.Mist,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun accountIcon(id: String): ImageVector = when (id) {
    "calendar" -> Icons.Outlined.Event
    "drive" -> Icons.Outlined.CloudQueue
    "github" -> Icons.Outlined.Code
    "gmail" -> Icons.Outlined.MailOutline
    "phone" -> Icons.Outlined.PhoneAndroid
    "sheets" -> Icons.Outlined.TableChart
    "youtube" -> Icons.Outlined.PlayCircleOutline
    else -> Icons.Outlined.CloudQueue
}
