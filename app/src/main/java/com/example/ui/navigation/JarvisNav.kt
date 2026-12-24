package com.example.ui.navigation

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.toni.ToniBackend
import com.example.toni.persona.ToniPersona
import com.example.ui.JarvisViewModel
import com.example.ui.components.LocalFocusTheme
import com.example.ui.screens.CockpitScreen
import com.example.ui.screens.CompanionScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AnekFontFamily
import com.example.ui.theme.ItachiColors
import com.example.ui.theme.JarvisTheme

object JarvisRoutes {
    const val ROUTE_COCKPIT = "cockpit"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_COMPANION = "companion"
}

@Composable
fun JarvisAppRoot(vm: JarvisViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val pendingPermission by vm.pendingPermission.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ToniBackend.voice?.startListening(
                continuousWakeMode = vm.uiState.value.wakeWordEnabled,
                userInitiated = true
            )
        } else {
            vm.onVoiceStatus("Microphone permission denied.")
        }
    }

    val dynamicPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingPermission?.let { req ->
            vm.onPermissionResolved(req.kind, granted)
        }
    }

    // Automatically launch native runtime permission popup right on screen when AI needs it
    LaunchedEffect(pendingPermission) {
        val req = pendingPermission ?: return@LaunchedEffect
        val manifestPerm = req.kind.manifestPermission
        if (!req.kind.isSpecialSettings && manifestPerm != null) {
            dynamicPermissionLauncher.launch(manifestPerm)
        }
    }

    // Re-check special settings permissions (Accessibility, Write Settings, Overlay) on return to app
    DisposableEffect(lifecycleOwner, pendingPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val req = pendingPermission
                if (req != null && req.kind.isSpecialSettings && ToniBackend.isReady()) {
                    if (ToniBackend.actions.isPermissionGranted(req.kind)) {
                        vm.onPermissionResolved(req.kind, true)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(context) {
        ToniBackend.ensureInitialized(context)
        val voice = ToniBackend.ensureVoice(
            context = context,
            onWakeDetected = {
                vm.onWakeWordTriggered()
                if (!vm.uiState.value.muted) {
                    ToniBackend.voice?.speak(
                        ToniPersona.WAKE_REPLY,
                        speed = vm.uiState.value.voiceSpeed.toFloatOrNull() ?: 0.98f
                    )
                }
            },
            onTranscript = { heard ->
                vm.processVoiceCommand(
                    raw = heard,
                    onOpenSettings = { navController.navigate(JarvisRoutes.ROUTE_SETTINGS) },
                    onOpenCompanion = { navController.navigate(JarvisRoutes.ROUTE_COMPANION) }
                )
            },
            onPartialTranscript = { partial -> vm.onPartialTranscript(partial) },
            onError = { msg -> vm.onVoiceStatus(msg) },
            onListeningChanged = { active -> vm.onListeningChanged(active) }
        )
        vm.attachBackendCallbacks(
            requestMicAndListen = {
                if (voice.hasMicPermission()) {
                    voice.startListening(
                        continuousWakeMode = vm.uiState.value.wakeWordEnabled,
                        userInitiated = true
                    )
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            stopListening = { voice.stopListening() },
            speakText = { text, onDone ->
                if (!vm.uiState.value.muted) {
                    val speed = vm.uiState.value.voiceSpeed.toFloatOrNull() ?: 0.98f
                    voice.speak(text, speed = speed, onDone = onDone)
                } else {
                    onDone()
                }
            }
        )
        vm.hydrateFromBackend()
    }

    JarvisTheme(typographyPreset = state.typographyPreset) {
        CompositionLocalProvider(LocalFocusTheme provides state.focusTheme) {
            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = JarvisRoutes.ROUTE_COCKPIT
                ) {
                    composable(JarvisRoutes.ROUTE_COCKPIT) {
                        CockpitScreen(
                            state = state,
                            vm = vm,
                            onOpenSettings = { navController.navigate(JarvisRoutes.ROUTE_SETTINGS) },
                            onOpenCompanion = { navController.navigate(JarvisRoutes.ROUTE_COMPANION) }
                        )
                    }
                    composable(JarvisRoutes.ROUTE_SETTINGS) {
                        SettingsScreen(
                            state = state,
                            onSelectPage = vm::selectSettingsPage,
                            onUpdateState = vm::updateSettingsState,
                            onAddMemory = vm::addMemory,
                            onForgetMemory = vm::forgetMemory,
                            onClearMemory = vm::clearAllMemory,
                            onClearHistory = vm::clearHistory,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(JarvisRoutes.ROUTE_COMPANION) {
                        CompanionScreen(
                            tasks = state.companionTasks,
                            onAddTask = vm::addCompanionTask,
                            onToggleTask = vm::toggleCompanionTask,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                // One-tap on-screen card for special Android permissions (Accessibility, Brightness, Overlay)
                val req = pendingPermission
                if (req != null && req.kind.isSpecialSettings) {
                    Surface(
                        color = ItachiColors.Ground,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, ItachiColors.Signal.copy(alpha = 0.6f)),
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 32.dp)
                            .widthIn(max = 460.dp)
                            .fillMaxWidth()
                            .testTag("permission_prompt_card")
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "Enable ${req.kind.title}",
                                fontFamily = AnekFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp,
                                color = ItachiColors.IceFlat
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = req.reason,
                                fontFamily = AnekFontFamily,
                                fontSize = 14.sp,
                                color = ItachiColors.MistFlat
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        if (ToniBackend.isReady()) {
                                            ToniBackend.actions.openPermissionSettings(req.kind)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ItachiColors.Signal,
                                        contentColor = ItachiColors.Black
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("permission_enable_button")
                                ) {
                                    Text("Enable now", fontFamily = AnekFontFamily, fontWeight = FontWeight.Medium)
                                }
                                OutlinedButton(
                                    onClick = { vm.dismissPermissionPrompt() },
                                    border = BorderStroke(1.dp, ItachiColors.MistFlat.copy(alpha = 0.4f)),
                                    modifier = Modifier.testTag("permission_cancel_button")
                                ) {
                                    Text("Not now", fontFamily = AnekFontFamily, color = ItachiColors.MistFlat)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
