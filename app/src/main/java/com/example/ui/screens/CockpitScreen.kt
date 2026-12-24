package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.models.ActiveScene
import com.example.data.models.FocusTheme
import com.example.data.models.JarvisUiState
import com.example.ui.components.CaptionPill
import com.example.ui.components.ChamferedGlassPanel
import com.example.ui.components.CockpitCrownBar
import com.example.ui.components.CockpitDock
import com.example.ui.components.CockpitVisorBackground
import com.example.ui.components.ItachiActionButton
import com.example.ui.components.JarvisOculusDial
import com.example.ui.components.SystemVitalsCard
import com.example.ui.components.TypingStrip
import com.example.ui.components.VoiceAssistantCard
import com.example.ui.components.activeInk
import com.example.ui.dialogs.ApprovalPromptPanel
import com.example.ui.dialogs.ReviewControlsPanel
import com.example.ui.theme.ItachiColors
import com.example.ui.theme.LocalTypographyPreset
import com.example.ui.theme.TextRole
import com.example.ui.theme.itachiTextStyle

/**
 * Clean, spacious, free-space AR spatial cockpit:
 * - Zero cluttered stacked card walls; the interactive 3D floating Oculus owns open AR space.
 * - Summoned panels glide into 3D space above the shrunk 3D orb on demand.
 * - Desktop wide screens (>= 1020dp) add two slim angled peripheral glass wings with generous gaps.
 * - Talk-Only overlay hides even the crown clock and mode pills so only the floating 3D Eye & captions remain.
 */
@Composable
fun CockpitScreen(
    state: JarvisUiState,
    vm: com.example.ui.JarvisViewModel,
    onOpenSettings: () -> Unit,
    onOpenCompanion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = LocalTypographyPreset.current
    val ink = activeInk(state.deepFocus)
    val activeModeName = when (state.focusTheme) {
        FocusTheme.Crimson -> "CRIMSON 3D"
        FocusTheme.DeepGold -> "DEEP FOCUS GOLD 3D"
        FocusTheme.Standard -> "CYAN 3D"
    }
    val moodLabel = if (state.autoMoodEnabled) {
        "AUTO HANDS-FREE  •  $activeModeName"
    } else {
        "$activeModeName  •  DRAG TO ORBIT"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("cockpit_screen")
    ) {
        CockpitVisorBackground(
            dimVisor = state.dimVisor,
            deepFocus = state.deepFocus
        )

        if (!state.hudOpen) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                JarvisOculusDial(
                    state = state.oculusState,
                    deepFocus = state.deepFocus,
                    eyeKind = state.eyeKind,
                    lessMotion = state.lessMotion,
                    voiceLevels = state.voiceLevels,
                    sizeDp = 190.dp,
                    bootProgress = 1f,
                    onClick = { vm.handleDockAction("hud", onOpenSettings) }
                )
                Spacer(Modifier.height(14.dp))
                ItachiActionButton(
                    label = "Open HUD",
                    selected = true,
                    deepFocus = state.deepFocus,
                    onClick = { vm.handleDockAction("hud", onOpenSettings) },
                    testTag = "reopen_cockpit_button"
                )
            }
        } else if (state.talkOnlyMode) {
            TalkOnlyEyeOverlay(
                state = state,
                vm = vm,
                onOpenSettings = onOpenSettings,
                onOpenCompanion = onOpenCompanion
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                CockpitCrownBar(
                    deepFocus = state.deepFocus,
                    micOpen = state.micOpen,
                    onOpenSettings = onOpenSettings,
                    onOpenCompanion = onOpenCompanion
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val isDesktopWide = maxWidth >= 1020.dp
                    val hasScene = state.activeScene != null
                    val eyeSize by animateDpAsState(
                        targetValue = when {
                            hasScene -> 182.dp
                            isDesktopWide -> 380.dp
                            else -> 348.dp
                        },
                        animationSpec = tween(durationMillis = if (state.lessMotion) 0 else 300),
                        label = "cockpit_eye_size"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = if (isDesktopWide) 36.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isDesktopWide) 40.dp else 0.dp)
                    ) {
                        // Slim angled AR left wing on wide displays only
                        if (isDesktopWide) {
                            Column(
                                modifier = Modifier.widthIn(max = 260.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                SystemVitalsCard(
                                    readings = state.readings,
                                    deepFocus = state.deepFocus,
                                    tiltY = 12f,
                                    onOpenInstrument = { vm.toggleScene(ActiveScene.System) }
                                )
                            }
                        }

                        // Spacious central free-space 3D stage (unclipped so orbital glow bleeds freely)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = if (hasScene) Arrangement.Bottom else Arrangement.Center
                        ) {
                            AnimatedVisibility(
                                visible = hasScene,
                                enter = fadeIn(tween(if (state.lessMotion) 0 else 220)) +
                                    slideInVertically(tween(if (state.lessMotion) 0 else 260)) { -it / 6 } +
                                    expandVertically(tween(if (state.lessMotion) 0 else 260)),
                                exit = fadeOut(tween(if (state.lessMotion) 0 else 180)) +
                                    slideOutVertically(tween(if (state.lessMotion) 0 else 200)) { -it / 6 } +
                                    shrinkVertically(tween(if (state.lessMotion) 0 else 200))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 560.dp)
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 14.dp)
                                ) {
                                    ActiveSceneHost(state = state, vm = vm)
                                }
                            }

                            JarvisOculusDial(
                                state = state.oculusState,
                                deepFocus = state.deepFocus,
                                eyeKind = state.eyeKind,
                                lessMotion = state.lessMotion,
                                voiceLevels = state.voiceLevels,
                                sizeDp = eyeSize,
                                bootProgress = state.bootProgress,
                                onClick = { vm.toggleDeepFocus() }
                            )

                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = moodLabel,
                                style = itachiTextStyle(preset, TextRole.Label, 10.5f),
                                color = ink.copy(alpha = 0.80f)
                            )

                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ItachiActionButton(
                                    label = "Auto",
                                    selected = state.autoMoodEnabled,
                                    deepFocus = state.deepFocus,
                                    onClick = { vm.toggleAutoMood() },
                                    testTag = "quick_auto_mood_button"
                                )
                                ItachiActionButton(
                                    label = "Cyan",
                                    selected = state.focusTheme == FocusTheme.Standard,
                                    deepFocus = state.deepFocus,
                                    tone = ItachiColors.Cyan,
                                    onClick = { vm.setFocusTheme(FocusTheme.Standard) },
                                    testTag = "quick_cyan_button"
                                )
                                ItachiActionButton(
                                    label = "Crimson",
                                    selected = state.focusTheme == FocusTheme.Crimson,
                                    deepFocus = state.deepFocus,
                                    tone = ItachiColors.Crimson,
                                    onClick = { vm.setFocusTheme(FocusTheme.Crimson) },
                                    testTag = "quick_crimson_button"
                                )
                                ItachiActionButton(
                                    label = "Deep focus",
                                    selected = state.focusTheme == FocusTheme.DeepGold,
                                    deepFocus = state.deepFocus,
                                    tone = ItachiColors.Gold,
                                    onClick = { vm.setFocusTheme(FocusTheme.DeepGold) },
                                    testTag = "quick_deep_focus_button"
                                )
                                ItachiActionButton(
                                    label = "Eye only",
                                    selected = false,
                                    deepFocus = state.deepFocus,
                                    onClick = { vm.setTalkOnlyMode(true) },
                                    testTag = "quick_eye_only_button"
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            CaptionPill(
                                heard = state.captionHeard,
                                said = state.captionSaid,
                                step = state.captionStep,
                                deepFocus = state.deepFocus
                            )
                            Spacer(Modifier.height(8.dp))
                            TypingStrip(
                                visible = state.typingOpen,
                                text = state.typedText,
                                deepFocus = state.deepFocus,
                                onTextChange = vm::updateTypedText,
                                onSubmit = { vm.submitTypedCommand(onOpenSettings, onOpenCompanion) },
                                onClose = vm::toggleTypingStrip
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        // Slim angled AR right wing on wide displays only
                        if (isDesktopWide) {
                            Column(
                                modifier = Modifier.widthIn(max = 260.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                VoiceAssistantCard(
                                    stateLabel = state.oculusState.label,
                                    note = "",
                                    micOpen = state.micOpen,
                                    voiceLevels = state.voiceLevels,
                                    deepFocus = state.deepFocus,
                                    tiltY = -12f,
                                    onToggleMic = { vm.setTalkOnlyMode(true) }
                                )
                            }
                        }
                    }
                }

                CockpitDock(
                    deepFocus = state.deepFocus,
                    micOpen = state.micOpen,
                    typingOpen = state.typingOpen,
                    activeSceneId = state.activeScene?.id,
                    onAction = { id -> vm.handleDockAction(id, onOpenSettings) },
                    talkOnlyMode = false
                )
            }
        }

        AnimatedVisibility(
            visible = state.bootActive,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = interaction, indication = null) { vm.skipBoot() }
                    .testTag("boot_overlay"),
                contentAlignment = Alignment.Center
            ) {
                CockpitVisorBackground(dimVisor = true, deepFocus = state.deepFocus)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    JarvisOculusDial(
                        state = state.oculusState,
                        deepFocus = state.deepFocus,
                        eyeKind = state.eyeKind,
                        lessMotion = false,
                        voiceLevels = state.voiceLevels,
                        sizeDp = 300.dp,
                        bootProgress = state.bootProgress
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "JARVIS",
                        style = itachiTextStyle(preset, TextRole.Title, 14f),
                        color = ItachiColors.Ice
                    )
                }
            }
        }
    }
}

@Composable
private fun TalkOnlyEyeOverlay(
    state: JarvisUiState,
    vm: com.example.ui.JarvisViewModel,
    onOpenSettings: () -> Unit,
    onOpenCompanion: () -> Unit
) {
    val preset = LocalTypographyPreset.current
    val ink = activeInk(state.deepFocus)
    val hasScene = state.activeScene != null
    val eyeSize by animateDpAsState(
        targetValue = if (hasScene) 152.dp else 284.dp,
        animationSpec = tween(durationMillis = if (state.lessMotion) 0 else 280),
        label = "talk_eye_size"
    )
    val rightCaption = state.captionSaid.ifBlank { state.captionStep }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("talk_only_overlay")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ItachiActionButton(
                label = "Cockpit",
                deepFocus = state.deepFocus,
                onClick = { vm.setTalkOnlyMode(false) },
                testTag = "talk_only_cockpit_button"
            )
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("talk_only_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_open_settings),
                    tint = ink
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            val isWide = maxWidth >= 600.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (hasScene) Arrangement.Bottom else Arrangement.Center
            ) {
                AnimatedVisibility(
                    visible = hasScene,
                    enter = fadeIn(tween(if (state.lessMotion) 0 else 220)) +
                        slideInVertically(tween(if (state.lessMotion) 0 else 260)) { -it / 6 } +
                        expandVertically(tween(if (state.lessMotion) 0 else 260)),
                    exit = fadeOut(tween(if (state.lessMotion) 0 else 180)) +
                        slideOutVertically(tween(if (state.lessMotion) 0 else 200)) { -it / 6 } +
                        shrinkVertically(tween(if (state.lessMotion) 0 else 200))
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 14.dp)
                    ) {
                        ActiveSceneHost(state = state, vm = vm)
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        SideCaptionChip(
                            text = state.captionHeard,
                            deepFocus = state.deepFocus,
                            rightSide = true,
                            modifier = Modifier.weight(1f).padding(end = 18.dp)
                        )
                        JarvisOculusDial(
                            state = state.oculusState,
                            deepFocus = state.deepFocus,
                            eyeKind = state.eyeKind,
                            lessMotion = state.lessMotion,
                            voiceLevels = state.voiceLevels,
                            sizeDp = eyeSize,
                            bootProgress = 1f,
                            onClick = { vm.toggleDeepFocus() }
                        )
                        SideCaptionChip(
                            text = rightCaption,
                            deepFocus = state.deepFocus,
                            rightSide = false,
                            primary = true,
                            modifier = Modifier.weight(1f).padding(start = 18.dp)
                        )
                    }
                } else {
                    JarvisOculusDial(
                        state = state.oculusState,
                        deepFocus = state.deepFocus,
                        eyeKind = state.eyeKind,
                        lessMotion = state.lessMotion,
                        voiceLevels = state.voiceLevels,
                        sizeDp = eyeSize,
                        bootProgress = 1f,
                        onClick = { vm.toggleDeepFocus() }
                    )
                    if (state.captionHeard.isNotBlank() || rightCaption.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SideCaptionChip(state.captionHeard, state.deepFocus, rightSide = true, modifier = Modifier.weight(1f))
                            SideCaptionChip(rightCaption, state.deepFocus, rightSide = false, primary = true, modifier = Modifier.weight(1f))
                        }
                    }
                }

                if (state.typingOpen) {
                    Spacer(Modifier.height(10.dp))
                }
                TypingStrip(
                    visible = state.typingOpen,
                    text = state.typedText,
                    deepFocus = state.deepFocus,
                    onTextChange = vm::updateTypedText,
                    onSubmit = { vm.submitTypedCommand(onOpenSettings, onOpenCompanion) },
                    onClose = vm::toggleTypingStrip
                )
            }
        }

        CockpitDock(
            deepFocus = state.deepFocus,
            micOpen = state.micOpen,
            typingOpen = state.typingOpen,
            activeSceneId = state.activeScene?.id,
            onAction = { id -> vm.handleDockAction(id, onOpenSettings) },
            talkOnlyMode = true
        )
    }
}

@Composable
private fun SideCaptionChip(
    text: String,
    deepFocus: Boolean,
    rightSide: Boolean,
    modifier: Modifier = Modifier,
    primary: Boolean = false
) {
    val preset = LocalTypographyPreset.current
    if (text.isBlank()) {
        Box(modifier = modifier)
        return
    }
    Box(
        modifier = modifier,
        contentAlignment = if (rightSide) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        ChamferedGlassPanel(
            deepFocus = deepFocus,
            compact = true,
            rightSide = rightSide,
            chamfer = 10.dp,
            density = if (primary) 0.64f else 0.50f
        ) {
            Text(
                text = text,
                style = itachiTextStyle(preset, if (primary) TextRole.Title else TextRole.Body, 12.5f),
                color = if (primary) ItachiColors.Ice else ItachiColors.Mist,
                textAlign = if (rightSide) TextAlign.End else TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun ActiveSceneHost(
    state: JarvisUiState,
    vm: com.example.ui.JarvisViewModel
) {
    when (state.activeScene) {
        ActiveScene.Today -> TodayAgendaPanel(
            items = state.agendaItems,
            timeline = state.timelineMarks,
            deepFocus = state.deepFocus,
            onClose = { vm.toggleScene(null) }
        )
        ActiveScene.Knowledge -> KnowledgePanel(
            data = state.knowledgeData,
            deepFocus = state.deepFocus,
            onClose = { vm.toggleScene(null) }
        )
        ActiveScene.Research -> ResearchPanel(
            data = state.researchData,
            deepFocus = state.deepFocus,
            onClose = { vm.toggleScene(null) }
        )
        ActiveScene.Guide -> GuideExplainerPanel(
            data = state.guideData,
            tabIndex = state.guideTabIndex,
            cardIndex = state.guideCardIndex,
            deepFocus = state.deepFocus,
            onSelectTab = vm::selectGuideTab,
            onSelectCard = vm::selectGuideCard,
            onClose = { vm.toggleScene(null) }
        )
        ActiveScene.Steps -> StepsTaskPanel(
            title = state.taskTitle,
            items = state.taskSteps,
            activeStep = state.taskStepIndex,
            state = state.taskState,
            deepFocus = state.deepFocus,
            onAdvance = vm::advanceTaskStep,
            onReset = vm::resetTaskSteps,
            onClose = { vm.toggleScene(null) }
        )
        ActiveScene.System -> SystemInstrumentPanel(
            readings = state.readings,
            deepFocus = state.deepFocus,
            onClose = { vm.toggleScene(null) }
        )
        ActiveScene.Answer -> AnswerScenePanel(
            title = state.answerTitle,
            body = state.answerBody,
            deepFocus = state.deepFocus,
            onClose = { vm.toggleScene(null) }
        )
        ActiveScene.Approval -> ApprovalPromptPanel(
            message = state.approvalMessage,
            detail = state.approvalDetail,
            deepFocus = state.deepFocus,
            onApprove = { vm.resolveApproval(true) },
            onDecline = { vm.resolveApproval(false) },
            onClose = { vm.toggleScene(null) }
        )
        ActiveScene.Review -> ReviewControlsPanel(
            state = state,
            onShowScene = vm::toggleScene,
            onPreviewState = vm::previewState,
            onSelectTypography = vm::selectTypography,
            onToggleMotion = vm::toggleLessMotion,
            onToggleDim = vm::toggleDimVisor,
            onToggleEyeKind = vm::toggleEyeKind,
            onClose = { vm.toggleScene(null) }
        )
        null -> Unit
    }
}
