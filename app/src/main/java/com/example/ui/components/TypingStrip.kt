package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ItachiColors
import com.example.ui.theme.LocalTypographyPreset
import com.example.ui.theme.TextRole
import com.example.ui.theme.itachiTextStyle

/**
 * Exact floating typing strip ported from src/Itachi.Spatial/Typing.cs:
 * Chamfered glass strip with glowing bottom accent line and clean command prompt.
 */
@Composable
fun TypingStrip(
    visible: Boolean,
    text: String,
    deepFocus: Boolean,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    val accent = activeAccent(deepFocus)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        ChamferedGlassPanel(
            deepFocus = deepFocus,
            chamfer = 12.dp,
            compact = false,
            showRail = false,
            density = 0.94f,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = accent,
                        start = Offset(10.dp.toPx(), size.height),
                        end = Offset(size.width - 10.dp.toPx(), size.height),
                        strokeWidth = 2.4.dp.toPx()
                    )
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.typing_placeholder),
                            style = itachiTextStyle(preset, TextRole.Body, 14.5f),
                            color = ItachiColors.Faint
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        textStyle = itachiTextStyle(preset, TextRole.Title, 16f).copy(color = ItachiColors.Ice),
                        cursorBrush = SolidColor(accent),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { onSubmit() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("typing_strip_input")
                    )
                }
                IconButton(
                    onClick = onSubmit,
                    modifier = Modifier.testTag("typing_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send command",
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("typing_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close typing strip",
                        tint = ItachiColors.Mist,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Floating captions under the dial ported from src/Itachi.Spatial/App.cs (Captions).
 */
@Composable
fun CaptionPill(
    heard: String,
    said: String,
    step: String,
    deepFocus: Boolean,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    val primary = said.ifBlank { step }
    if (heard.isBlank() && primary.isBlank()) return

    Column(
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (heard.isNotBlank()) {
            ChamferedGlassPanel(
                deepFocus = deepFocus,
                compact = true,
                rightSide = true,
                chamfer = 10.dp,
                showRail = false,
                density = 0.84f
            ) {
                Text(
                    text = heard,
                    style = itachiTextStyle(preset, TextRole.Body, 14f),
                    color = ItachiColors.Mist,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        if (primary.isNotBlank()) {
            ChamferedGlassPanel(
                deepFocus = deepFocus,
                compact = true,
                rightSide = false,
                chamfer = 10.dp,
                showRail = false,
                density = 0.88f
            ) {
                Text(
                    text = primary,
                    style = itachiTextStyle(preset, TextRole.Title, 15f),
                    color = ItachiColors.Ice,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }
    }
}
