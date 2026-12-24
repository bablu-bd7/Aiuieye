package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ToniCatalog
import com.example.data.models.ActiveScene
import com.example.data.models.CompanionTask
import com.example.data.models.EyeKind
import com.example.data.models.FocusTheme
import com.example.data.models.HistoryEntry
import com.example.data.models.JarvisUiState
import com.example.data.models.MemoryEntry
import com.example.data.models.OculusState
import com.example.data.models.SettingsPage
import com.example.data.models.SystemReadings
import com.example.toni.ToniBackend
import com.example.toni.device.DeviceActionOutcome
import com.example.toni.device.ToniPermissionKind
import com.example.toni.persona.ConversationLanguage
import com.example.toni.persona.ToniLanguagePolicy
import com.example.toni.persona.ToniPersona
import com.example.ui.theme.TypographyPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

class JarvisViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(
        JarvisUiState(
            bootActive = true,
            bootProgress = 0.08f,
            accounts = ToniCatalog.disconnectedAccountSlots
        )
    )
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    private var bootJob: Job? = null
    private var voiceAnimJob: Job? = null
    private var autoMoodJob: Job? = null
    private var taskCounter = 0
    data class PendingPermissionPrompt(
        val kind: ToniPermissionKind,
        val reason: String,
        val retryCommand: String?
    )

    private val _pendingPermission = MutableStateFlow<PendingPermissionPrompt?>(null)
    val pendingPermission: StateFlow<PendingPermissionPrompt?> = _pendingPermission.asStateFlow()

    private var pendingApprovalAction: (() -> String)? = null
    private var pendingLanguageSwitch: ConversationLanguage? = null
    private var requestMicAndListen: (() -> Unit)? = null
    private var stopListeningCb: (() -> Unit)? = null
    private var speakTextCb: ((String, () -> Unit) -> Unit)? = null

    fun dismissPermissionPrompt() {
        _pendingPermission.value = null
    }

    fun onPermissionResolved(kind: ToniPermissionKind, granted: Boolean) {
        val current = _pendingPermission.value
        if (current?.kind != kind) return
        _pendingPermission.value = null
        if (granted) {
            val retry = current.retryCommand
            if (!retry.isNullOrBlank()) {
                processVoiceCommand(retry, onOpenSettings = {}, onOpenCompanion = {})
            } else {
                showReply("${kind.title} enabled.", _uiState.value.talkOnlyMode)
            }
        } else {
            showReply("${kind.title} denied.", _uiState.value.talkOnlyMode)
        }
    }

    private fun triggerPermissionPrompt(kind: ToniPermissionKind, reason: String, retryCommand: String?) {
        _pendingPermission.value = PendingPermissionPrompt(kind, reason, retryCommand)
        _uiState.update {
            it.copy(
                oculusState = OculusState.Ambient,
                captionStep = reason,
                captionSaid = reason
            )
        }
        speakNow(reason)
    }

    init {
        startBootSequence()
        syncAutoMood()
    }

    fun attachBackendCallbacks(
        requestMicAndListen: () -> Unit,
        stopListening: () -> Unit,
        speakText: (String, () -> Unit) -> Unit
    ) {
        this.requestMicAndListen = requestMicAndListen
        this.stopListeningCb = stopListening
        this.speakTextCb = speakText
    }

    fun hydrateFromBackend() {
        if (!ToniBackend.isReady()) return
        val restored = ToniBackend.settingsStore.applyTo(_uiState.value)
        _uiState.value = restored
        ToniBackend.voice?.let { voice ->
            voice.setLockedLanguage(ConversationLanguage.fromCode(restored.preferredLanguage))
            voice.setSilenceWaitSeconds(restored.silenceWaitSec.toFloatOrNull() ?: 1.8f)
            if (restored.localVoiceName.isNotBlank()) {
                voice.selectVoice(restored.localVoiceName)
            }
        }
        val savedLocal = ToniBackend.settingsStore.getActiveLocalModel()
        if (restored.offlineAiEnabled && savedLocal.isNotBlank() && !ToniBackend.localLlm.isLoaded()) {
            val file = java.io.File(ToniBackend.localRuntime.modelsDir, savedLocal)
            if (file.isFile) {
                viewModelScope.launch {
                    ToniBackend.localLlm.loadModel(file)
                }
            }
        }
        refreshDeviceReadings()
    }

    fun refreshDeviceReadings() {
        if (!ToniBackend.isReady()) return
        val caps = ToniBackend.localRuntime.inspectDevice()
        val ramFrac = if (caps.totalRamMb > 0L) {
            ((caps.totalRamMb - caps.availableRamMb).toFloat() / caps.totalRamMb.toFloat()).coerceIn(0f, 1f)
        } else 0f
        _uiState.update { st ->
            st.copy(
                readings = SystemReadings(
                    hasTelemetry = true,
                    ram = ramFrac,
                    batteryPercent = caps.batteryPercent,
                    charging = caps.charging
                )
            )
        }
    }

    fun onWakeWordTriggered() {
        applyAiDirective(oculusState = OculusState.Listening, focusTheme = null)
        syncVoiceAnim(true)
        logHistory("Wake word detected: ${ToniPersona.DEFAULT_WAKE_PHRASE}")
    }

    fun onListeningChanged(active: Boolean) {
        _uiState.update {
            it.copy(
                micOpen = active,
                oculusState = if (active) OculusState.Listening else if (it.oculusState == OculusState.Listening) OculusState.Ambient else it.oculusState
            )
        }
        syncVoiceAnim(active)
    }

    fun onPartialTranscript(partial: String) {
        _uiState.update { it.copy(captionHeard = partial) }
    }

    fun onVoiceStatus(message: String) {
        // Show transient voice status inline instead of hijacking the screen with Answer panel
        _uiState.update { it.copy(captionStep = message) }
    }

    fun startBootSequence() {
        bootJob?.cancel()
        if (_uiState.value.lessMotion || _uiState.value.startupSequence == "off") {
            _uiState.update { it.copy(bootActive = false, bootProgress = 1f) }
            return
        }
        _uiState.update { it.copy(bootActive = true, bootProgress = 0.05f, activeScene = null) }
        bootJob = viewModelScope.launch {
            val steps = 28
            for (i in 1..steps) {
                delay(38L)
                _uiState.update { it.copy(bootProgress = i.toFloat() / steps) }
            }
            _uiState.update { it.copy(bootActive = false, bootProgress = 1f) }
        }
    }

    fun skipBoot() {
        bootJob?.cancel()
        _uiState.update { it.copy(bootActive = false, bootProgress = 1f) }
    }

    fun handleDockAction(id: String, onOpenSettings: () -> Unit) {
        when (id) {
            "talk" -> enterOrToggleTalkMode()
            "type" -> toggleTypingStrip()
            "deep" -> toggleDeepFocus()
            "hud" -> _uiState.update { st ->
                if (st.talkOnlyMode) {
                    st.copy(talkOnlyMode = false, hudOpen = true, activeScene = null)
                } else {
                    st.copy(hudOpen = !st.hudOpen, activeScene = null)
                }
            }
            "review" -> toggleScene(ActiveScene.Review)
            "show.today" -> toggleScene(ActiveScene.Today)
            "show.system" -> toggleScene(ActiveScene.System)
            "show.knowledge" -> toggleScene(ActiveScene.Knowledge)
            "show.research" -> toggleScene(ActiveScene.Research)
            "show.guide" -> toggleScene(ActiveScene.Guide)
            "show.steps" -> toggleScene(ActiveScene.Steps)
            "settings" -> onOpenSettings()
        }
    }

    fun toggleScene(scene: ActiveScene?) {
        _uiState.update { st ->
            val next = if (scene != null && st.activeScene == scene) null else scene
            st.copy(activeScene = next)
        }
        if (scene != null) {
            logHistory("Opened ${scene.title}")
        }
    }

    fun setFocusTheme(theme: FocusTheme, fromAuto: Boolean = false) {
        if (!fromAuto && _uiState.value.autoMoodEnabled) {
            autoMoodJob?.cancel()
        }
        _uiState.update {
            it.copy(
                focusTheme = theme,
                autoMoodEnabled = if (fromAuto) it.autoMoodEnabled else false,
                captionHeard = "",
                captionSaid = "",
                captionStep = ""
            )
        }
        if (!fromAuto) {
            logHistory("Switched mode to ${theme.label}")
        }
    }

    fun toggleDeepFocus() {
        val next = when (_uiState.value.focusTheme) {
            FocusTheme.Standard -> FocusTheme.Crimson
            FocusTheme.Crimson -> FocusTheme.DeepGold
            FocusTheme.DeepGold -> FocusTheme.Standard
        }
        setFocusTheme(next, fromAuto = false)
    }

    fun setAutoMoodEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoMoodEnabled = enabled) }
        syncAutoMood()
        logHistory(if (enabled) "Auto hands-free mode enabled" else "Auto hands-free mode paused")
    }

    fun toggleAutoMood() = setAutoMoodEnabled(!_uiState.value.autoMoodEnabled)

    /**
     * Hands-free controller hook so a connected AI or voice runtime can switch
     * mood, eye state, or Eye-Only view directly without user touch input.
     */
    fun applyAiDirective(
        focusTheme: FocusTheme? = null,
        oculusState: OculusState? = null,
        talkOnlyMode: Boolean? = null
    ) {
        _uiState.update { st ->
            val nextOculus = oculusState ?: st.oculusState
            st.copy(
                focusTheme = focusTheme ?: st.focusTheme,
                oculusState = nextOculus,
                talkOnlyMode = talkOnlyMode ?: st.talkOnlyMode,
                captionHeard = "",
                captionSaid = "",
                captionStep = ""
            )
        }
    }

    private fun syncAutoMood() {
        autoMoodJob?.cancel()
        autoMoodJob = null
        // Never cycle modes on an idle timer while mic is off; mood only shifts during real
        // user commands or active Listening / Thinking / Speaking states.
    }

    fun setTalkOnlyMode(on: Boolean) {
        if (!on) {
            stopListeningCb?.invoke()
        }
        _uiState.update { st ->
            st.copy(
                talkOnlyMode = on,
                hudOpen = true,
                oculusState = OculusState.Ambient,
                micOpen = false,
                captionHeard = "",
                captionSaid = "",
                captionStep = ""
            )
        }
        syncVoiceAnim(false)
        logHistory(if (on) "Entered Eye-only mode" else "Returned to spatial cockpit")
    }

    fun toggleTalkOnlyMode() = setTalkOnlyMode(!_uiState.value.talkOnlyMode)

    private fun enterOrToggleTalkMode() {
        if (!_uiState.value.talkOnlyMode) {
            setTalkOnlyMode(true)
            requestMicAndListen?.invoke()
        } else {
            toggleMicPreview()
        }
    }

    fun toggleMicPreview() {
        val voiceRunning = ToniBackend.voice?.let { it.isContinuousMode() || it.isListening() } == true
        val currentlyActive = _uiState.value.micOpen || voiceRunning
        if (!currentlyActive) {
            val trigger = requestMicAndListen
            if (trigger != null) {
                trigger()
                return
            }
        } else {
            stopListeningCb?.invoke()
        }
        val nextMic = !currentlyActive
        _uiState.update {
            it.copy(
                micOpen = nextMic,
                oculusState = if (nextMic) OculusState.Listening else OculusState.Ambient,
                captionHeard = if (nextMic) it.captionHeard else "",
                captionStep = if (nextMic) "Listening..." else ""
            )
        }
        syncVoiceAnim(nextMic)
    }

    fun previewState(cmd: String) {
        when (cmd) {
            "boot" -> startBootSequence()
            "listen" -> {
                _uiState.update {
                    it.copy(
                        oculusState = OculusState.Listening,
                        micOpen = true,
                        captionHeard = "",
                        captionSaid = "",
                        captionStep = ""
                    )
                }
                syncVoiceAnim(true)
            }
            "speak" -> {
                _uiState.update {
                    it.copy(
                        oculusState = OculusState.Speaking,
                        micOpen = false,
                        captionHeard = "",
                        captionSaid = "",
                        captionStep = ""
                    )
                }
                syncVoiceAnim(true)
            }
            "work" -> {
                _uiState.update {
                    it.copy(
                        oculusState = OculusState.Thinking,
                        micOpen = false,
                        captionHeard = "",
                        captionSaid = "",
                        captionStep = ""
                    )
                }
                syncVoiceAnim(false)
            }
            "ambient" -> {
                _uiState.update {
                    it.copy(
                        oculusState = OculusState.Ambient,
                        micOpen = false,
                        captionHeard = "",
                        captionSaid = "",
                        captionStep = ""
                    )
                }
                syncVoiceAnim(false)
            }
            "deep" -> toggleDeepFocus()
            "auto" -> toggleAutoMood()
            "crimson" -> setFocusTheme(FocusTheme.Crimson)
            "gold" -> setFocusTheme(FocusTheme.DeepGold)
            "standard" -> setFocusTheme(FocusTheme.Standard)
            "talkonly" -> toggleTalkOnlyMode()
        }
    }

    private fun syncVoiceAnim(active: Boolean) {
        voiceAnimJob?.cancel()
        if (!active || _uiState.value.lessMotion) {
            _uiState.update { it.copy(voiceLevels = List(56) { if (active) 0.28f else 0.04f }) }
            return
        }
        voiceAnimJob = viewModelScope.launch {
            var t = 0f
            while (true) {
                t += 0.26f
                val levels = List(56) { i ->
                    val wave = abs(sin(t + i * 0.34f) * sin(t * 0.6f + i * 0.14f))
                    (0.08f + wave * 0.85f).coerceIn(0.05f, 0.96f)
                }
                _uiState.update { it.copy(voiceLevels = levels) }
                delay(75L)
            }
        }
    }

    fun toggleTypingStrip() {
        _uiState.update { it.copy(typingOpen = !it.typingOpen, typedText = "") }
    }

    fun updateTypedText(text: String) {
        _uiState.update { it.copy(typedText = text.take(300)) }
    }

    fun submitTypedCommand(onOpenSettings: () -> Unit, onOpenCompanion: () -> Unit) {
        val raw = _uiState.value.typedText.trim()
        if (raw.isEmpty()) return
        processCommandInternal(raw, fromVoice = false, onOpenSettings, onOpenCompanion)
    }

    fun processVoiceCommand(raw: String, onOpenSettings: () -> Unit, onOpenCompanion: () -> Unit) {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return
        processCommandInternal(cleaned, fromVoice = true, onOpenSettings, onOpenCompanion)
    }

    private fun processCommandInternal(
        raw: String,
        fromVoice: Boolean,
        onOpenSettings: () -> Unit,
        onOpenCompanion: () -> Unit
    ) {
        val cmd = raw.lowercase(Locale.US)
        _uiState.update {
            it.copy(
                typingOpen = false,
                typedText = "",
                captionHeard = if (fromVoice) raw else "",
                captionSaid = "",
                captionStep = ""
            )
        }

        val stayInTalkOnly = fromVoice && _uiState.value.talkOnlyMode

        // 0. Permission-gated language switch confirmation (voice or Approval panel)
        val pendingLang = pendingLanguageSwitch
        if (pendingLang != null) {
            when {
                ToniLanguagePolicy.isAffirmative(raw) -> {
                    pendingLanguageSwitch = null
                    applyLanguage(pendingLang)
                    val confirmReply = when (pendingLang) {
                        ConversationLanguage.HINDI -> "ठीक है, अब से मैं हिंदी में बात करूँगी।"
                        ConversationLanguage.ENGLISH -> "Done. I will speak in English from now on."
                        ConversationLanguage.HINGLISH -> "Theek hai, ab se main Hinglish mein baat karungi."
                    }
                    showReply(confirmReply, stayInTalkOnly)
                    return
                }
                ToniLanguagePolicy.isNegative(raw) -> {
                    pendingLanguageSwitch = null
                    val currentLang = ConversationLanguage.fromCode(_uiState.value.preferredLanguage)
                    val cancelReply = "Okay, keeping ${currentLang.label}."
                    showReply(cancelReply, stayInTalkOnly)
                    return
                }
            }
        }

        // Detect explicit request to switch conversation language — always ask permission first
        val requestedLang = ToniLanguagePolicy.detectSwitchRequest(raw)
        if (requestedLang != null) {
            val currentLang = ConversationLanguage.fromCode(_uiState.value.preferredLanguage)
            if (requestedLang == currentLang) {
                showReply("Already speaking in ${currentLang.label}.", stayInTalkOnly)
            } else {
                pendingLanguageSwitch = requestedLang
                val ask = "Switch language from ${currentLang.label} to ${requestedLang.label}? Say yes to confirm or no to cancel."
                pendingApprovalAction = {
                    pendingLanguageSwitch = null
                    applyLanguage(requestedLang)
                    "Language switched to ${requestedLang.label}."
                }
                _uiState.update {
                    it.copy(
                        activeScene = if (stayInTalkOnly) null else ActiveScene.Approval,
                        approvalMessage = "Switch language to ${requestedLang.label}?",
                        approvalDetail = "Current: ${currentLang.label} → Requested: ${requestedLang.label}",
                        captionSaid = ask
                    )
                }
                speakNow(ask)
                logHistory("Asked permission to switch language to ${requestedLang.label}")
            }
            return
        }

        // 1. Explicit in-place mood/eye controls only (never hijack normal sentences or menus)
        when {
            "crimson mode" in cmd || "red mode" in cmd || "sharingan mode" in cmd -> {
                setFocusTheme(FocusTheme.Crimson)
                showReply("Switched to crimson mode.", stayInTalkOnly)
                return
            }
            "gold mode" in cmd || "deep focus mode" in cmd -> {
                setFocusTheme(FocusTheme.DeepGold)
                showReply("Switched to deep focus gold mode.", stayInTalkOnly)
                return
            }
            "standard mode" in cmd || "cyan mode" in cmd -> {
                setFocusTheme(FocusTheme.Standard)
                showReply("Back to standard cyan mode.", stayInTalkOnly)
                return
            }
            "auto mode off" in cmd || "manual mode" in cmd -> {
                setAutoMoodEnabled(false)
                showReply("Auto mood paused.", stayInTalkOnly)
                return
            }
            "auto mode on" in cmd || "hands free mode" in cmd || "hands-free mode" in cmd -> {
                setAutoMoodEnabled(true)
                showReply("Auto hands-free mood active.", stayInTalkOnly)
                return
            }
            "eye only mode" in cmd || "talk mode" in cmd -> {
                _uiState.update { it.copy(talkOnlyMode = true, activeScene = null) }
                showReply("Staying in talk mode.", stayInTalkOnly = true)
                return
            }
            "chat mode" in cmd || "text mode" in cmd -> {
                _uiState.update { it.copy(talkOnlyMode = false) }
                showReply("Switched to chat mode.", stayInTalkOnly = false)
                return
            }
            !fromVoice && (cmd == "close" || cmd == "clear") -> {
                _uiState.update { it.copy(activeScene = null, captionHeard = "", captionSaid = "") }
                return
            }
            !fromVoice && (cmd == "settings" || cmd == "open settings") -> {
                onOpenSettings()
                return
            }
            !fromVoice && cmd == "companion" -> {
                onOpenCompanion()
                return
            }
        }

        // 2. Real Playlist Part 7 automation fast-path (works offline & online, <50 ms)
        if (!ToniBackend.isReady()) {
            showReply("TONI backend is initializing.", stayInTalkOnly)
            return
        }

        val snapshot = _uiState.value
        val previousTheme = snapshot.focusTheme
        _uiState.update { it.copy(oculusState = OculusState.Thinking, captionStep = "Processing...") }
        viewModelScope.launch {
            when (val outcome = ToniBackend.actions.tryExecuteSuspend(raw)) {
                is DeviceActionOutcome.Done -> {
                    ToniBackend.playlist.memoryManager.addShortTermTurn(raw, outcome.reply)
                    showReply(outcome.reply, stayInTalkOnly)
                    logHistory("Action: $raw")
                    return@launch
                }
                is DeviceActionOutcome.NeedsPermission -> {
                    triggerPermissionPrompt(outcome.kind, outcome.reason, outcome.retryCommand)
                    logHistory("Permission needed (${outcome.kind.name}): $raw")
                    return@launch
                }
                is DeviceActionOutcome.NeedsApproval -> {
                    pendingApprovalAction = outcome.pendingAction
                    _uiState.update {
                        it.copy(
                            activeScene = if (stayInTalkOnly) null else ActiveScene.Approval,
                            approvalMessage = outcome.message,
                            approvalDetail = outcome.detail,
                            captionSaid = outcome.message,
                            captionStep = ""
                        )
                    }
                    speakNow(outcome.message)
                    logHistory("Approval requested: $raw")
                    return@launch
                }
                DeviceActionOutcome.NotHandled -> Unit
            }

            // 3. Fast SSE Streaming Cloud (14 providers + ANY gateway) / Direct On-Device GGUF Brain
            _uiState.update { it.copy(captionStep = "Thinking...") }
            val result = ToniBackend.ai.askToni(
                userMessage = raw,
                preferredProviderId = snapshot.preferredProviderId,
                onlineAiEnabled = snapshot.onlineAiEnabled,
                offlineAiEnabled = snapshot.offlineAiEnabled,
                allowPrivateToCloud = snapshot.allowPrivateToCloud,
                customServerUrl = snapshot.customServerUrl,
                userName = snapshot.addressUserAs,
                userRole = snapshot.userRole,
                humourEnabled = snapshot.humourEnabled,
                preferredLanguage = snapshot.preferredLanguage,
                onStreamDelta = { partial ->
                    val cleanPartial = ToniBackend.actions.stripLeakedActionMarkers(partial)
                    if (cleanPartial.isNotBlank()) {
                        _uiState.update {
                            it.copy(
                                oculusState = OculusState.Speaking,
                                activeScene = if (stayInTalkOnly) null else ActiveScene.Answer,
                                answerTitle = ToniPersona.ASSISTANT_NAME,
                                answerBody = cleanPartial,
                                captionSaid = cleanPartial,
                                captionStep = "Streaming..."
                            )
                        }
                    }
                }
            )
            result.fold(
                onSuccess = { reply ->
                    val actionRes = ToniBackend.actions.extractAndExecuteAiAction(reply.text)
                    val displayText = if (actionRes.actionSummary != null && actionRes.cleanText.isBlank()) {
                        actionRes.actionSummary
                    } else {
                        actionRes.cleanText
                    }
                    val stepInfo = actionRes.actionSummary ?: ""
                    ToniBackend.playlist.memoryManager.addShortTermTurn(raw, displayText)
                    if (actionRes.missingPermission != null) {
                        triggerPermissionPrompt(
                            kind = actionRes.missingPermission,
                            reason = actionRes.permissionReason ?: "${actionRes.missingPermission.title} required.",
                            retryCommand = raw
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                oculusState = OculusState.Speaking,
                                focusTheme = previousTheme,
                                activeScene = if (stayInTalkOnly) null else ActiveScene.Answer,
                                answerTitle = "${ToniPersona.ASSISTANT_NAME} (${reply.providerId.uppercase(Locale.US)} • ${reply.latencyMs}ms)",
                                answerBody = if (stepInfo.isNotBlank()) "$displayText\n\n[$stepInfo]" else displayText,
                                captionSaid = displayText,
                                captionStep = stepInfo
                            )
                        }
                        syncVoiceAnim(true)
                        speakNow(displayText) {
                            _uiState.update { it.copy(oculusState = OculusState.Ambient, focusTheme = previousTheme) }
                            syncVoiceAnim(false)
                        }
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "TONI could not reach an AI provider."
                    _uiState.update {
                        it.copy(
                            oculusState = OculusState.Ambient,
                            focusTheme = previousTheme,
                            activeScene = if (stayInTalkOnly) null else ActiveScene.Answer,
                            answerTitle = ToniPersona.ASSISTANT_NAME,
                            answerBody = msg,
                            captionStep = msg
                        )
                    }
                    speakNow(msg)
                }
            )
            logHistory("AI: $raw")
        }
    }

    private fun applyLanguage(language: ConversationLanguage) {
        updateSettingsState { it.copy(preferredLanguage = language.code, activeScene = null) }
        ToniBackend.voice?.setLockedLanguage(language)
        logHistory("Language switched to ${language.label}")
    }

    private fun showReply(text: String, stayInTalkOnly: Boolean) {
        _uiState.update {
            it.copy(
                oculusState = OculusState.Speaking,
                activeScene = if (stayInTalkOnly) null else ActiveScene.Answer,
                answerTitle = ToniPersona.ASSISTANT_NAME,
                answerBody = text,
                captionSaid = text,
                captionStep = ""
            )
        }
        syncVoiceAnim(true)
        speakNow(text) {
            _uiState.update { it.copy(oculusState = OculusState.Ambient) }
            syncVoiceAnim(false)
        }
    }

    private fun speakNow(text: String, onDone: () -> Unit = {}) {
        val cb = speakTextCb
        if (cb != null) {
            cb(text, onDone)
        } else {
            onDone()
        }
    }

    fun selectGuideTab(tabIndex: Int) {
        _uiState.update { it.copy(guideTabIndex = tabIndex, guideCardIndex = 0) }
    }

    fun selectGuideCard(cardIndex: Int) {
        _uiState.update { it.copy(guideCardIndex = cardIndex) }
    }

    fun advanceTaskStep() {
        val total = _uiState.value.taskSteps.size
        if (total == 0) return
        _uiState.update { st ->
            val next = st.taskStepIndex + 1
            if (next >= total) st.copy(taskStepIndex = total, taskState = "done")
            else st.copy(taskStepIndex = next, taskState = "working")
        }
    }

    fun resetTaskSteps() {
        _uiState.update { it.copy(taskStepIndex = 0, taskState = if (it.taskSteps.isEmpty()) "idle" else "working") }
    }

    fun resolveApproval(approved: Boolean) {
        val action = pendingApprovalAction
        pendingApprovalAction = null
        pendingLanguageSwitch = null
        if (approved && action != null) {
            val outcome = runCatching { action() }.getOrElse { it.message ?: "Action failed." }
            _uiState.update {
                it.copy(
                    activeScene = ActiveScene.Answer,
                    answerTitle = ToniPersona.ASSISTANT_NAME,
                    answerBody = outcome,
                    captionSaid = outcome,
                    captionStep = ""
                )
            }
            speakNow(outcome)
        } else {
            _uiState.update {
                it.copy(
                    activeScene = null,
                    captionSaid = "",
                    captionStep = ""
                )
            }
        }
        logHistory(if (approved) "Approval accepted" else "Approval declined")
    }

    fun selectTypography(preset: TypographyPreset) {
        _uiState.update { it.copy(typographyPreset = preset) }
    }

    fun previewSoundCue(cue: String) {
        _uiState.update { it.copy(lastSoundPreview = cue, captionStep = "Cue: $cue") }
    }

    fun toggleWakeWord() = _uiState.update { it.copy(wakeWordEnabled = !it.wakeWordEnabled) }
    fun toggleLessMotion() = _uiState.update { st ->
        val next = !st.lessMotion
        if (next) {
            voiceAnimJob?.cancel()
            autoMoodJob?.cancel()
        }
        st.copy(lessMotion = next)
    }.also {
        if (!_uiState.value.lessMotion && _uiState.value.autoMoodEnabled) syncAutoMood()
    }
    fun toggleDimVisor() = _uiState.update { it.copy(dimVisor = !it.dimVisor) }
    fun toggleMute() = _uiState.update { it.copy(muted = !it.muted) }
    fun toggleEyeKind() = _uiState.update {
        val next = if (it.eyeKind == EyeKind.OriginalLattice) EyeKind.ApertureIris else EyeKind.OriginalLattice
        it.copy(eyeKind = next, captionSaid = "", captionStep = "")
    }

    fun selectSettingsPage(page: SettingsPage) = _uiState.update { it.copy(settingsPage = page) }
    fun updateSettingsState(transform: (JarvisUiState) -> JarvisUiState) {
        _uiState.update { prev ->
            val next = transform(prev)
            if (ToniBackend.isReady()) {
                ToniBackend.settingsStore.savePreferences(next)
            }
            if (next.preferredLanguage != prev.preferredLanguage) {
                ToniBackend.voice?.setLockedLanguage(ConversationLanguage.fromCode(next.preferredLanguage))
            }
            if (next.silenceWaitSec != prev.silenceWaitSec) {
                ToniBackend.voice?.setSilenceWaitSeconds(next.silenceWaitSec.toFloatOrNull() ?: 1.8f)
            }
            next
        }
    }

    fun addMemory(entity: String, key: String, value: String) {
        val k = key.trim()
        val v = value.trim()
        if (k.isEmpty() || v.isEmpty()) return
        val entry = MemoryEntry(
            id = "m${System.nanoTime()}",
            entity = entity.trim().ifBlank { "User" },
            key = k,
            value = v,
            certainty = "Saved",
            source = "Settings"
        )
        _uiState.update { st ->
            val updated = listOf(entry) + st.memoryEntries
            if (ToniBackend.isReady()) ToniBackend.settingsStore.saveMemory(updated)
            st.copy(memoryEntries = updated)
        }
        logHistory("Saved memory: $k")
    }

    fun forgetMemory(id: String) {
        _uiState.update { st ->
            val updated = st.memoryEntries.filterNot { m -> m.id == id }
            if (ToniBackend.isReady()) ToniBackend.settingsStore.saveMemory(updated)
            st.copy(memoryEntries = updated)
        }
    }

    fun clearAllMemory() {
        _uiState.update { st ->
            if (ToniBackend.isReady()) ToniBackend.settingsStore.saveMemory(emptyList())
            st.copy(memoryEntries = emptyList())
        }
    }

    fun clearHistory() {
        _uiState.update { st ->
            if (ToniBackend.isReady()) ToniBackend.settingsStore.saveHistory(emptyList())
            st.copy(historyEntries = emptyList())
        }
    }

    fun addCompanionTask(title: String, isNote: Boolean) {
        val id = "t${++taskCounter}"
        _uiState.update { st ->
            st.copy(
                companionTasks = listOf(
                    CompanionTask(id = id, title = title, due = if (isNote) "Note" else "Open", isNote = isNote)
                ) + st.companionTasks
            )
        }
        logHistory(if (isNote) "Added note" else "Added task")
    }

    fun toggleCompanionTask(id: String) {
        _uiState.update { st ->
            st.copy(
                companionTasks = st.companionTasks.map { t ->
                    if (t.id == id) t.copy(done = !t.done) else t
                }
            )
        }
    }

    private fun logHistory(text: String) {
        val stamp = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        _uiState.update { st ->
            val updated = (listOf(
                HistoryEntry("h${System.nanoTime()}", text, "backend", stamp)
            ) + st.historyEntries).take(100)
            if (ToniBackend.isReady()) ToniBackend.settingsStore.saveHistory(updated)
            st.copy(historyEntries = updated)
        }
    }

    override fun onCleared() {
        bootJob?.cancel()
        voiceAnimJob?.cancel()
        autoMoodJob?.cancel()
        super.onCleared()
    }
}
