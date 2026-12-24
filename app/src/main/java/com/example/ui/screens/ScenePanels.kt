package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.models.AgendaItem
import com.example.data.models.GuideData
import com.example.data.models.KnowledgeData
import com.example.data.models.ResearchData
import com.example.data.models.SystemReadings
import com.example.data.models.TimelineMark
import com.example.ui.components.ChamferedGlassPanel
import com.example.ui.components.ItachiActionButton
import com.example.ui.components.ItachiPanelHeader
import com.example.ui.components.activeAccent
import com.example.ui.components.activeInk
import com.example.ui.theme.ItachiColors
import com.example.ui.theme.LocalTypographyPreset
import com.example.ui.theme.TextRole
import com.example.ui.theme.itachiTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun EmptySceneState(message: String, detail: String) {
    val preset = LocalTypographyPreset.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            style = itachiTextStyle(preset, TextRole.Title, 16f),
            color = ItachiColors.Ice
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = detail,
            style = itachiTextStyle(preset, TextRole.Body, 13f),
            color = ItachiColors.Faint
        )
    }
}

@Composable
fun TodayAgendaPanel(
    items: List<AgendaItem>,
    timeline: List<TimelineMark>,
    deepFocus: Boolean,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val preset = LocalTypographyPreset.current
    val ink = activeInk(deepFocus)
    val dateBadge = SimpleDateFormat("EEE d MMM", Locale.US).format(Date())

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = true,
        tiltX = 4f,
        density = 0.64f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("today_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ItachiPanelHeader(title = "Today", deepFocus = deepFocus, rightBadge = dateBadge, onClose = onClose)
            if (items.isEmpty()) {
                EmptySceneState("No schedule yet", "Connect a calendar or add items to populate Today.")
            } else {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items.forEachIndexed { idx, item ->
                        Column {
                            item.whenLabel?.let {
                                Text(
                                    text = it,
                                    style = itachiTextStyle(preset, TextRole.Numeral, 12.5f),
                                    color = if (item.tone == "warn") ItachiColors.Amber else ink
                                )
                            }
                            Text(
                                text = item.title,
                                style = itachiTextStyle(preset, TextRole.Title, if (idx == 0) 17f else 14.5f),
                                color = ItachiColors.Ice
                            )
                            item.note?.let {
                                Text(
                                    text = it,
                                    style = itachiTextStyle(preset, TextRole.Body, 12.5f),
                                    color = ItachiColors.Mist
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KnowledgePanel(
    data: KnowledgeData?,
    deepFocus: Boolean,
    modifier: Modifier = Modifier,
    onClose: () -> Unit
) {
    val preset = LocalTypographyPreset.current
    val ink = activeInk(deepFocus)

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = true,
        tiltX = 4f,
        density = 0.64f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("knowledge_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ItachiPanelHeader(title = "Knowledge", deepFocus = deepFocus, onClose = onClose)
            if (data == null) {
                EmptySceneState("Nothing loaded", "Ask or connect a knowledge source to project cards here.")
            } else {
                Spacer(Modifier.height(10.dp))
                Text(text = data.title, style = itachiTextStyle(preset, TextRole.Display, 22f), color = ItachiColors.Ice)
                Text(text = data.subtitle, style = itachiTextStyle(preset, TextRole.Title, 13.5f), color = ink)
                Spacer(Modifier.height(12.dp))
                data.facts.forEach { fact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = fact.label,
                            style = itachiTextStyle(preset, TextRole.Label, 12.5f),
                            color = ItachiColors.Faint,
                            modifier = Modifier.width(88.dp)
                        )
                        Text(
                            text = fact.value,
                            style = itachiTextStyle(preset, TextRole.Body, 14f),
                            color = ItachiColors.Ice,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ResearchPanel(
    data: ResearchData?,
    deepFocus: Boolean,
    modifier: Modifier = Modifier,
    onClose: () -> Unit
) {
    val preset = LocalTypographyPreset.current
    val ink = activeInk(deepFocus)

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = false,
        tiltX = 4f,
        density = 0.64f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("research_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ItachiPanelHeader(title = "Research", deepFocus = deepFocus, onClose = onClose)
            if (data == null) {
                EmptySceneState("No active research", "Findings and source citations will float here once live.")
            } else {
                Spacer(Modifier.height(10.dp))
                Text(text = data.question, style = itachiTextStyle(preset, TextRole.Label, 12.5f), color = ItachiColors.Mist)
                Spacer(Modifier.height(6.dp))
                Text(text = data.finding, style = itachiTextStyle(preset, TextRole.Title, 16f), color = ItachiColors.Ice)
                Spacer(Modifier.height(10.dp))
                data.sources.forEach { src ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(src.name, style = itachiTextStyle(preset, TextRole.Label, 12.5f), color = if (src.holds) ink else ItachiColors.Amber)
                        Text(src.says, style = itachiTextStyle(preset, TextRole.Body, 12.5f), color = ItachiColors.Mist)
                    }
                }
            }
        }
    }
}

@Composable
fun GuideExplainerPanel(
    data: GuideData?,
    tabIndex: Int,
    cardIndex: Int,
    deepFocus: Boolean,
    onSelectTab: (Int) -> Unit,
    onSelectCard: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = false,
        tiltX = 4f,
        density = 0.64f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("guide_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ItachiPanelHeader(title = "Explainer", deepFocus = deepFocus, onClose = onClose)
            if (data == null || data.tabs.isEmpty()) {
                EmptySceneState("No explainer open", "Connect an AI source to summon interactive 3D cards.")
            } else {
                val activeTab = data.tabs.getOrElse(tabIndex) { data.tabs.first() }
                Spacer(Modifier.height(8.dp))
                Text(text = data.title, style = itachiTextStyle(preset, TextRole.Display, 22f), color = ItachiColors.Ice)
                Text(text = data.subtitle, style = itachiTextStyle(preset, TextRole.Title, 13f), color = ink)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    data.tabs.forEachIndexed { idx, tab ->
                        ItachiActionButton(
                            label = tab.name,
                            selected = idx == tabIndex,
                            deepFocus = deepFocus,
                            onClick = { onSelectTab(idx) },
                            testTag = "guide_tab_$idx"
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                activeTab.cards.forEachIndexed { idx, card ->
                    val active = idx == cardIndex
                    ChamferedGlassPanel(
                        deepFocus = deepFocus,
                        compact = true,
                        chamfer = 8.dp,
                        density = if (active) 0.78f else 0.48f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { onSelectCard(idx) }
                            .drawBehind {
                                if (active) {
                                    drawLine(
                                        color = accent,
                                        start = Offset(2.dp.toPx(), 6.dp.toPx()),
                                        end = Offset(2.dp.toPx(), size.height - 6.dp.toPx()),
                                        strokeWidth = 2.6.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                            Text(card.label, style = itachiTextStyle(preset, TextRole.Label, 11.5f), color = if (active) ink else ItachiColors.Faint)
                            Text(card.text, style = itachiTextStyle(preset, TextRole.Body, 14.5f), color = ItachiColors.Ice)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StepsTaskPanel(
    title: String,
    items: List<String>,
    activeStep: Int,
    state: String,
    deepFocus: Boolean,
    onAdvance: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    val accent = activeAccent(deepFocus)

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = false,
        tiltX = 4f,
        density = 0.64f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("steps_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ItachiPanelHeader(title = "Task", deepFocus = deepFocus, onClose = onClose)
            if (items.isEmpty()) {
                EmptySceneState("No active task", "Live step sequences appear here when running a task.")
            } else {
                Spacer(Modifier.height(8.dp))
                Text(text = title, style = itachiTextStyle(preset, TextRole.Title, 17f), color = ItachiColors.Ice)
                Spacer(Modifier.height(10.dp))
                items.forEachIndexed { idx, label ->
                    val done = idx < activeStep
                    val now = idx == activeStep && state != "done"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(modifier = Modifier.size(18.dp)) {
                            val c = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(
                                color = if (done) ItachiColors.Good else if (now) accent else ItachiColors.Ice.copy(alpha = 0.35f),
                                radius = if (done) 4.5.dp.toPx() else 5.5.dp.toPx(),
                                center = c,
                                style = if (done) androidx.compose.ui.graphics.drawscope.Fill else Stroke(1.5.dp.toPx())
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = label,
                            style = itachiTextStyle(preset, TextRole.Body, 14.5f),
                            color = if (now) ItachiColors.Ice else ItachiColors.Mist
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ItachiActionButton(
                        label = if (state == "done") "Replay" else "Next",
                        selected = true,
                        deepFocus = deepFocus,
                        onClick = if (state == "done") onReset else onAdvance,
                        testTag = "steps_advance_button"
                    )
                    ItachiActionButton(
                        label = "Reset",
                        deepFocus = deepFocus,
                        onClick = onReset,
                        testTag = "steps_reset_button"
                    )
                }
            }
        }
    }
}

@Composable
fun SystemInstrumentPanel(
    readings: SystemReadings,
    deepFocus: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)
    val hasData = readings.hasTelemetry

    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = true,
        tiltX = 4f,
        density = 0.64f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("instrument_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ItachiPanelHeader(
                title = "System",
                deepFocus = deepFocus,
                rightBadge = if (hasData) "Live" else "No feed",
                onClose = onClose
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(144.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(color = accent.copy(alpha = 0.10f), radius = size.minDimension / 2f, center = c)
                        drawCircle(color = accent.copy(alpha = 0.35f), radius = size.minDimension / 2f - 2.dp.toPx(), center = c, style = Stroke(1.2.dp.toPx()))
                        val scales = listOf(
                            Triple(58.dp.toPx(), if (hasData) readings.cpu else 0f, ink),
                            Triple(46.dp.toPx(), if (hasData) readings.gpu else 0f, ItachiColors.Ice.copy(alpha = 0.9f)),
                            Triple(34.dp.toPx(), if (hasData) readings.ram else 0f, ItachiColors.Ice.copy(alpha = 0.55f))
                        )
                        scales.forEach { (r, v, col) ->
                            drawArc(
                                color = ItachiColors.Ice.copy(alpha = 0.16f),
                                startAngle = 135f,
                                sweepAngle = 270f,
                                useCenter = false,
                                topLeft = Offset(c.x - r, c.y - r),
                                size = Size(r * 2f, r * 2f),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                            if (v > 0f) {
                                drawArc(
                                    color = col,
                                    startAngle = 135f,
                                    sweepAngle = 270f * v.coerceIn(0.02f, 1f),
                                    useCenter = false,
                                    topLeft = Offset(c.x - r, c.y - r),
                                    size = Size(r * 2f, r * 2f),
                                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (hasData) "${readings.gpuTempC}C" else "—",
                            style = itachiTextStyle(preset, TextRole.Numeral, 18f),
                            color = ItachiColors.Ice
                        )
                        Text(
                            text = if (hasData) "GPU" else "Offline",
                            style = itachiTextStyle(preset, TextRole.Label, 10f),
                            color = ItachiColors.Faint
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "CPU" to if (hasData) "${(readings.cpu * 100).toInt()}%" else "—",
                        "GPU" to if (hasData) "${(readings.gpu * 100).toInt()}%" else "—",
                        "RAM" to if (hasData) "${(readings.ram * 100).toInt()}%" else "—"
                    ).forEachIndexed { idx, (label, value) ->
                        Column {
                            Text(label, style = itachiTextStyle(preset, TextRole.Label, 11.5f), color = ItachiColors.Mist)
                            Text(
                                text = value,
                                style = itachiTextStyle(preset, TextRole.Numeral, 19f),
                                color = if (!hasData) ItachiColors.Faint else if (idx == 0) ink else ItachiColors.Ice
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnswerScenePanel(
    title: String,
    body: String,
    deepFocus: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = true,
        tiltX = 4f,
        density = 0.64f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("answer_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ItachiPanelHeader(title = "Response", deepFocus = deepFocus, onClose = onClose)
            if (title.isBlank() && body.isBlank()) {
                EmptySceneState("No response", "Connect a backend to receive live answers.")
            } else {
                Spacer(Modifier.height(8.dp))
                if (title.isNotBlank()) {
                    Text(title, style = itachiTextStyle(preset, TextRole.Title, 17f), color = ItachiColors.Ice)
                    Spacer(Modifier.height(6.dp))
                }
                Text(body, style = itachiTextStyle(preset, TextRole.Body, 14f), color = ItachiColors.Mist)
            }
        }
    }
}
