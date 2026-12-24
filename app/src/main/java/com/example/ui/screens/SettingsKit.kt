package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AnekFontFamily
import com.example.ui.theme.ItachiColors

@Composable
internal fun NavWordItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .drawBehind {
                if (selected) {
                    drawLine(
                        color = ItachiColors.Signal,
                        start = Offset(0f, size.height - 6.dp.toPx()),
                        end = Offset(size.width, size.height - 6.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            fontFamily = AnekFontFamily,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            fontSize = 16.sp,
            color = if (selected) ItachiColors.Signal else ItachiColors.FaintFlat
        )
    }
}

@Composable
internal fun KitHead(text: String) {
    Text(
        text = text,
        fontFamily = AnekFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        color = ItachiColors.IceFlat,
        modifier = Modifier.padding(top = 22.dp, bottom = 6.dp)
    )
}

@Composable
internal fun KitBody(text: String, sizeSp: Float = 15f, color: Color = ItachiColors.IceFlat) {
    Text(
        text = text,
        fontFamily = AnekFontFamily,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * 1.4f).sp,
        color = color
    )
}

@Composable
internal fun KitRow(
    title: String,
    about: String? = null,
    right: (@Composable () -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = AnekFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 15.5.sp,
                    color = ItachiColors.IceFlat
                )
                if (!about.isNullOrBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = about,
                        fontFamily = AnekFontFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        color = ItachiColors.MistFlat
                    )
                }
            }
            if (right != null) {
                Box(modifier = Modifier.padding(top = 2.dp)) {
                    right()
                }
            }
        }
        HairlineDivider()
    }
}

@Composable
internal fun KitStackedFieldRow(
    title: String,
    about: String? = null,
    value: String,
    placeholder: String,
    isSecret: Boolean = false,
    testTag: String? = null,
    onChange: (String) -> Unit,
    actions: (@Composable () -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(
            text = title,
            fontFamily = AnekFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.5.sp,
            color = ItachiColors.IceFlat
        )
        if (!about.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = about,
                fontFamily = AnekFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                color = ItachiColors.MistFlat
            )
        }
        Spacer(Modifier.height(10.dp))
        KitUnderlineField(
            value = value,
            placeholder = placeholder,
            fullWidth = true,
            isSecret = isSecret,
            testTag = testTag,
            onChange = onChange
        )
        if (actions != null) {
            Spacer(Modifier.height(10.dp))
            actions()
        }
    }
    HairlineDivider()
}

@Composable
internal fun KitWordAction(
    label: String,
    color: Color = ItachiColors.Signal,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .background(color.copy(alpha = 0.12f), shape)
            .drawBehind {
                drawRoundRect(
                    color = color.copy(alpha = 0.55f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
            }
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = AnekFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            color = color
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KitPick(
    options: List<Pair<String, String>>,
    current: String,
    onSelect: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, word) ->
            val active = value == current
            val chipColor = if (active) ItachiColors.Signal else ItachiColors.MistFlat
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .background(
                        if (active) ItachiColors.Signal.copy(alpha = 0.16f) else Color(0x0DFFFFFF),
                        shape
                    )
                    .drawBehind {
                        drawRoundRect(
                            color = if (active) ItachiColors.Signal.copy(alpha = 0.72f) else ItachiColors.Hairline,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                        )
                    }
                    .clickable { onSelect(value) }
                    .padding(vertical = 6.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = word,
                    fontFamily = AnekFontFamily,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 14.sp,
                    color = chipColor
                )
            }
        }
    }
}

@Composable
internal fun KitSwitch(on: Boolean, onToggle: (Boolean) -> Unit) {
    KitPick(
        options = listOf("true" to "On", "false" to "Off"),
        current = if (on) "true" else "false",
        onSelect = { v -> onToggle(v == "true") }
    )
}

@Composable
internal fun KitUnderlineField(
    value: String,
    placeholder: String = "Type here",
    fullWidth: Boolean = false,
    isSecret: Boolean = false,
    testTag: String? = null,
    onChange: (String) -> Unit
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier.width(156.dp))
            .background(Color(0x14FFFFFF), shape)
            .drawBehind {
                drawRoundRect(
                    color = ItachiColors.InputUnderline,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
            }
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontFamily = AnekFontFamily,
                fontSize = 14.5.sp,
                color = ItachiColors.FaintFlat
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
            cursorBrush = SolidColor(ItachiColors.Signal),
            textStyle = TextStyle(
                fontFamily = AnekFontFamily,
                fontSize = 15.sp,
                color = ItachiColors.IceFlat
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        )
    }
}

@Composable
internal fun KitProgressBar(fraction: Float, color: Color = ItachiColors.Signal) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(ItachiColors.Hairline)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(3.dp)
                .background(color)
        )
    }
}

@Composable
internal fun HairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ItachiColors.Hairline)
    )
}
