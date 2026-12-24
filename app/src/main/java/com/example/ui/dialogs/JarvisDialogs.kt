package com.example.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.models.ActiveScene
import com.example.data.models.EyeKind
import com.example.data.models.FocusTheme
import com.example.data.models.JarvisUiState
import com.example.data.models.OculusState
import com.example.ui.components.ChamferedGlassPanel
import com.example.ui.components.ItachiActionButton
import com.example.ui.components.ItachiPanelHeader
import com.example.ui.theme.ItachiColors
import com.example.ui.theme.LocalTypographyPreset
import com.example.ui.theme.TextRole
import com.example.ui.theme.TypographyPreset
import com.example.ui.theme.itachiTextStyle

@Composable
fun ApprovalPromptPanel(
    message: String,
    detail: String,
    deepFocus: Boolean,
    onApprove: () -> Unit,
    onDecline: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    ChamferedGlassPanel(
        deepFocus = deepFocus,
        rightSide = false,
        tiltX = 4f,
        density = 0.68f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("approval_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ItachiPanelHeader(title = "Approval", deepFocus = deepFocus, onClose = onClose)
            Spacer(Modifier.height(10.dp))
            if (message.isBlank()) {
                Text(
                    text = "No pending approvals.",
                    style = itachiTextStyle(preset, TextRole.Body, 14f),
                    color = ItachiColors.Faint
                )
            } else {
                Text(
                    text = message,
                    style = itachiTextStyle(preset, TextRole.Title, 17.5f),
                    color = ItachiColors.Ice
                )
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = detail,
                        style = itachiTextStyle(preset, TextRole.Body, 13.5f),
                        color = ItachiColors.Mist
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ItachiActionButton(
                        label = "Approve",
                        selected = true,
                        deepFocus = deepFocus,
                        tone = ItachiColors.Good,
                        onClick = onApprove,
                        testTag = "approval_approve_button"
                    )
                    ItachiActionButton(
                        label = "Decline",
                        deepFocus = deepFocus,
                        onClick = onDecline,
                        testTag = "approval_decline_button"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewControlsPanel(
    state: JarvisUiState,
    onShowScene: (ActiveScene?) -> Unit,
    onPreviewState: (String) -> Unit,
    onSelectTypography: (TypographyPreset) -> Unit,
    onToggleMotion: () -> Unit,
    onToggleDim: () -> Unit,
    onToggleEyeKind: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    val deep = state.deepFocus

    ChamferedGlassPanel(
        deepFocus = deep,
        rightSide = true,
        tiltX = 4f,
        density = 0.68f,
        modifier = modifier
            .fillMaxWidth()
            .testTag("review_controls_panel")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItachiPanelHeader(title = "Controls", deepFocus = deep, onClose = onClose)

            ControlGroupLabel("3D mood", preset)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ItachiActionButton("Auto (hands-free)", { onPreviewState("auto") }, selected = state.autoMoodEnabled, deepFocus = deep, testTag = "ctrl_theme_auto")
                ItachiActionButton("Cyan 3D", { onPreviewState("standard") }, selected = state.focusTheme == FocusTheme.Standard, deepFocus = deep, tone = ItachiColors.Cyan, testTag = "ctrl_theme_standard")
                ItachiActionButton("Crimson 3D", { onPreviewState("crimson") }, selected = state.focusTheme == FocusTheme.Crimson, deepFocus = deep, tone = ItachiColors.Crimson, testTag = "ctrl_theme_crimson")
                ItachiActionButton("Deep focus 3D", { onPreviewState("gold") }, selected = state.focusTheme == FocusTheme.DeepGold, deepFocus = deep, tone = ItachiColors.Gold, testTag = "ctrl_theme_gold")
            }

            ControlGroupLabel("Eye & motion", preset)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ItachiActionButton("Eye: ${if (state.eyeKind == EyeKind.OriginalLattice) "Orb" else "Aperture"}", onToggleEyeKind, selected = true, deepFocus = deep, testTag = "ctrl_eye_kind")
                ItachiActionButton("Eye-only", { onPreviewState("talkonly") }, selected = state.talkOnlyMode, deepFocus = deep, testTag = "ctrl_talk_only")
                ItachiActionButton("Standby", { onPreviewState("ambient") }, selected = state.oculusState == OculusState.Ambient, deepFocus = deep, testTag = "ctrl_ambient")
                ItachiActionButton("Listening", { onPreviewState("listen") }, selected = state.oculusState == OculusState.Listening, deepFocus = deep, testTag = "ctrl_listen")
                ItachiActionButton("Thinking", { onPreviewState("work") }, selected = state.oculusState == OculusState.Thinking, deepFocus = deep, testTag = "ctrl_work")
                ItachiActionButton("Speaking", { onPreviewState("speak") }, selected = state.oculusState == OculusState.Speaking, deepFocus = deep, testTag = "ctrl_speak")
                ItachiActionButton("Less motion", onToggleMotion, selected = state.lessMotion, deepFocus = deep, testTag = "ctrl_motion")
                ItachiActionButton("Dark visor", onToggleDim, selected = state.dimVisor, deepFocus = deep, testTag = "ctrl_dim")
            }

            ControlGroupLabel("Panels", preset)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ItachiActionButton("Today", { onShowScene(ActiveScene.Today) }, selected = state.activeScene == ActiveScene.Today, deepFocus = deep, testTag = "ctrl_today")
                ItachiActionButton("System", { onShowScene(ActiveScene.System) }, selected = state.activeScene == ActiveScene.System, deepFocus = deep, testTag = "ctrl_system")
                ItachiActionButton("Knowledge", { onShowScene(ActiveScene.Knowledge) }, selected = state.activeScene == ActiveScene.Knowledge, deepFocus = deep, testTag = "ctrl_knowledge")
                ItachiActionButton("Research", { onShowScene(ActiveScene.Research) }, selected = state.activeScene == ActiveScene.Research, deepFocus = deep, testTag = "ctrl_research")
                ItachiActionButton("Explainer", { onShowScene(ActiveScene.Guide) }, selected = state.activeScene == ActiveScene.Guide, deepFocus = deep, testTag = "ctrl_guide")
                ItachiActionButton("Task", { onShowScene(ActiveScene.Steps) }, selected = state.activeScene == ActiveScene.Steps, deepFocus = deep, testTag = "ctrl_steps")
                ItachiActionButton("Close", { onShowScene(null) }, deepFocus = deep, testTag = "ctrl_clear")
            }

            ControlGroupLabel("Typography", preset)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TypographyPreset.entries.forEach { tp ->
                    ItachiActionButton(
                        label = "${tp.code}  ${tp.label}",
                        selected = state.typographyPreset == tp,
                        deepFocus = deep,
                        onClick = { onSelectTypography(tp) },
                        testTag = "ctrl_type_${tp.code}"
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlGroupLabel(text: String, preset: TypographyPreset) {
    Text(
        text = text.uppercase(),
        style = itachiTextStyle(preset, TextRole.Label, 10.5f),
        color = ItachiColors.Faint
    )
}
