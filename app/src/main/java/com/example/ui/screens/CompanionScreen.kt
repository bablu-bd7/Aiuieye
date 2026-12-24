package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.models.CompanionTask
import com.example.ui.theme.AnekFontFamily
import com.example.ui.theme.ItachiColors

/**
 * Exact mobile companion screen ported from cloud/app/index.html & cloud/app/app.css:
 * Ground #0D0F11, Ice #F1F6F9, Mist #A9B0B5, Line #23282C, Signal #80DBED, Amber #F5B85C.
 * Pure UI with in-memory task/note creation & completion (no network mailbox).
 */
@Composable
fun CompanionScreen(
    tasks: List<CompanionTask>,
    onAddTask: (title: String, isNote: Boolean) -> Unit,
    onToggleTask: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf("") }
    var isNote by remember { mutableStateOf(false) }
    val pending = tasks.filter { !it.isNote && !it.done }
    val leadTask = pending.firstOrNull()
    val notes = tasks.filter { it.isNote }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ItachiColors.Ground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("companion_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 544.dp) // 34rem max-width from cloud/app/app.css
                .fillMaxSize()
        ) {
            // Subtle back header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("companion_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to cockpit",
                        tint = ItachiColors.Signal,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "TONI Companion",
                    fontFamily = AnekFontFamily,
                    fontSize = 14.sp,
                    color = ItachiColors.MistFlat
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                item {
                    Spacer(Modifier.height(26.dp))
                    Text(
                        text = leadTask?.title ?: "Everything is clear for now.",
                        fontFamily = AnekFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        color = ItachiColors.IceFlat
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = leadTask?.let { "Next up — ${it.due}." }
                            ?: "Add a task or a note below.",
                        fontFamily = AnekFontFamily,
                        fontSize = 15.5.sp,
                        color = ItachiColors.MistFlat
                    )
                    Spacer(Modifier.height(34.dp))
                    Text(
                        text = "Next",
                        fontFamily = AnekFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp,
                        color = ItachiColors.IceFlat
                    )
                    Spacer(Modifier.height(6.dp))
                }

                items(tasks.filter { !it.isNote }, key = { it.id }) { task ->
                    CompanionRow(
                        task = task,
                        onToggle = { onToggleTask(task.id) }
                    )
                }

                if (notes.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(28.dp))
                        Text(
                            text = "Remembered",
                            fontFamily = AnekFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 17.sp,
                            color = ItachiColors.IceFlat
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    items(notes, key = { it.id }) { note ->
                        CompanionRow(
                            task = note,
                            onToggle = { onToggleTask(note.id) }
                        )
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }

            // Sticky bottom form matching cloud/app/index.html & app.css
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ItachiColors.Ground)
                    .drawBehind {
                        drawLine(
                            color = ItachiColors.Hairline,
                            start = Offset(0f, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Add a task or a note",
                    fontFamily = AnekFontFamily,
                    fontSize = 14.5.sp,
                    color = ItachiColors.MistFlat
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .drawBehind {
                                drawLine(
                                    color = ItachiColors.InputUnderline,
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, size.height),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                            .padding(vertical = 8.dp)
                    ) {
                        if (input.isEmpty()) {
                            Text(
                                text = if (isNote) "Something to remember" else "Task description",
                                fontFamily = AnekFontFamily,
                                fontSize = 18.sp,
                                color = ItachiColors.FaintFlat
                            )
                        }
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it.take(300) },
                            singleLine = true,
                            cursorBrush = SolidColor(ItachiColors.Signal),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = {
                                if (input.isNotBlank()) {
                                    onAddTask(input.trim(), isNote)
                                    input = ""
                                }
                            }),
                            textStyle = TextStyle(
                                fontFamily = AnekFontFamily,
                                fontSize = 18.sp,
                                color = ItachiColors.IceFlat
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("companion_input")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                if (input.isNotBlank()) {
                                    onAddTask(input.trim(), isNote)
                                    input = ""
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 8.dp)
                            .testTag("companion_add_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Add",
                            fontFamily = AnekFontFamily,
                            fontSize = 17.sp,
                            color = ItachiColors.Signal
                        )
                    }
                }
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    KindRadio("Task", selected = !isNote) { isNote = false }
                    KindRadio("Remember", selected = isNote) { isNote = true }
                }
            }
        }
    }
}

@Composable
private fun CompanionRow(
    task: CompanionTask,
    onToggle: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = ItachiColors.Hairline,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = task.title,
                fontFamily = AnekFontFamily,
                fontSize = 16.5.sp,
                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                color = if (task.done) ItachiColors.FaintFlat else ItachiColors.IceFlat,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = task.due,
                fontFamily = AnekFontFamily,
                fontSize = 14.sp,
                color = if (task.isLate && !task.done) ItachiColors.AmberFlat else ItachiColors.MistFlat
            )
        }
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(onClick = onToggle)
                .padding(top = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = if (task.done) "Mark open" else "Done",
                fontFamily = AnekFontFamily,
                fontSize = 14.sp,
                color = if (task.done) ItachiColors.Signal else ItachiColors.MistFlat
            )
        }
    }
}

@Composable
private fun KindRadio(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            fontFamily = AnekFontFamily,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            fontSize = 15.sp,
            color = if (selected) ItachiColors.Signal else ItachiColors.MistFlat
        )
    }
}
