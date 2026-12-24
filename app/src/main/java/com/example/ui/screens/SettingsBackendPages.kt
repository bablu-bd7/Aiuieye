package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ToniCatalog
import com.example.data.models.JarvisUiState
import com.example.data.models.SettingsPage
import com.example.toni.ToniBackend
import com.example.toni.ai.DownloadStatus
import com.example.toni.ai.LocalLlmStatus
import com.example.toni.ai.ModelDownloadState
import com.example.toni.persona.ConversationLanguage
import com.example.toni.persona.ToniPersona
import com.example.toni.voice.ToniCloudTts
import com.example.ui.theme.AnekFontFamily
import com.example.ui.theme.ItachiColors
import com.jarvis.assistant.audio.VoskModelManager
import com.jarvis.assistant.automation.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.launch

private fun isPlaylistAccessibilityEnabled(ctx: android.content.Context): Boolean {
    if (JarvisAccessibilityService.instance != null) return true
    val expected = "${ctx.packageName}/${JarvisAccessibilityService::class.java.name}"
    val enabled = runCatching {
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
    }.getOrNull().orEmpty()
    return enabled.contains(expected, ignoreCase = true)
}

@Composable
internal fun SettingsStartPage(
    state: JarvisUiState,
    onUpdateState: ((JarvisUiState) -> JarvisUiState) -> Unit,
    onSelectPage: (SettingsPage) -> Unit
) {
    val ctx = LocalContext.current
    val hasKey = ToniBackend.isReady() && ToniCatalog.providers.any { it.id != "custom" && ToniBackend.ai.hasApiKey(it.id) }
    val loadedLocal = if (ToniBackend.isReady()) ToniBackend.localLlm.loadedModelName() else null
    val modelCount = if (ToniBackend.isReady()) ToniBackend.localRuntime.installedModels().size else 0
    val micOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val accOk = isPlaylistAccessibilityEnabled(ctx)

    KitBody("Configure TONI on this 64-bit device. All changes save automatically.", 16.5f, ItachiColors.IceFlat)
    KitHead("1.  AI Engine")
    KitRow(
        title = "Cloud API key & live models",
        about = if (hasKey) "Encrypted key saved. Fetch live models, test, and save." else "Add key → Fetch live models → Choose → Test → Save.",
        right = { KitWordAction(if (hasKey) "Manage" else "Add key") { onSelectPage(SettingsPage.AI) } }
    )
    KitRow(
        title = "On-device local models (in-app)",
        about = if (loadedLocal != null) {
            "Loaded: $loadedLocal ($modelCount downloaded)"
        } else {
            "$modelCount downloaded • Direct GGUF runner (105 MB – 4.68 GB, no external app needed)."
        },
        right = { KitWordAction("Open Offline") { onSelectPage(SettingsPage.Offline) } }
    )

    KitHead("2.  Identity")
    KitStackedFieldRow(
        title = "Call you",
        about = "How TONI addresses you.",
        value = state.addressUserAs,
        placeholder = "Your name",
        onChange = { v -> onUpdateState { it.copy(addressUserAs = v) } }
    )
    KitStackedFieldRow(
        title = "What you do",
        about = "Short context included in TONI's system prompt.",
        value = state.userRole,
        placeholder = "For example: Android developer",
        onChange = { v -> onUpdateState { it.copy(userRole = v) } }
    )

    KitHead("3.  Voice & Device Access")
    KitRow(
        title = "Neural human-like voice",
        about = "Gemini/OpenAI neural voices with smart device fallback.",
        right = { KitWordAction("Voice") { onSelectPage(SettingsPage.Voice) } }
    )
    KitRow(
        title = "Permissions",
        about = "Mic: ${if (micOk) "Granted" else "Not granted"} • Accessibility: ${if (accOk) "Enabled" else "Off"}",
        right = { KitWordAction("Open") { onSelectPage(SettingsPage.Permissions) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAiPage(
    state: JarvisUiState,
    onUpdateState: ((JarvisUiState) -> JarvisUiState) -> Unit,
    onSelectPage: (SettingsPage) -> Unit,
    onSay: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var vaultRev by remember { mutableIntStateOf(0) }
    var apiKeyDraft by remember(state.preferredProviderId) { mutableStateOf("") }
    var revealKey by remember(state.preferredProviderId) { mutableStateOf(false) }
    var liveModels by remember(state.preferredProviderId) { mutableStateOf<List<String>>(emptyList()) }
    var modelSearch by remember(state.preferredProviderId) { mutableStateOf("") }
    var fetching by remember(state.preferredProviderId) { mutableStateOf(false) }
    var fetchStatus by remember(state.preferredProviderId) { mutableStateOf("") }
    var testStatus by remember(state.preferredProviderId) { mutableStateOf("") }
    var testing by remember(state.preferredProviderId) { mutableStateOf(false) }
    var modelDraft by remember(state.preferredProviderId, vaultRev) {
        mutableStateOf(
            if (ToniBackend.isReady()) ToniBackend.ai.getModelOverride(state.preferredProviderId) else ""
        )
    }

    val keySaved = remember(state.preferredProviderId, vaultRev) {
        ToniBackend.isReady() && state.preferredProviderId != "custom" && ToniBackend.ai.hasApiKey(state.preferredProviderId)
    }
    val selectedProvider = ToniCatalog.providers.firstOrNull { it.id == state.preferredProviderId }
        ?: ToniCatalog.providers.first()

    KitRow(
        title = "Active provider",
        about = "${selectedProvider.name} • ${if (keySaved) "Key saved" else if (state.preferredProviderId == "custom") "URL mode" else "No key yet"}",
        right = {
            Text(
                if (state.onlineAiEnabled || state.offlineAiEnabled) selectedProvider.id.uppercase() else "Off",
                fontFamily = AnekFontFamily,
                fontSize = 14.sp,
                color = if (keySaved || (state.preferredProviderId == "custom" && state.customServerUrl.isNotBlank())) {
                    ItachiColors.Good
                } else ItachiColors.AmberFlat
            )
        }
    )
    KitRow("Use online AI", "Allows TONI to answer using the selected cloud provider.", right = {
        KitSwitch(state.onlineAiEnabled) { on ->
            onUpdateState { it.copy(onlineAiEnabled = on) }
            onSay(if (on) "Online AI enabled." else "Online AI disabled.")
        }
    })
    KitRow("Choose provider", selectedProvider.cost, right = null)
    KitPick(
        options = ToniCatalog.providers.map { p ->
            val saved = ToniBackend.isReady() && ToniBackend.ai.hasApiKey(p.id)
            p.id to (p.id.replaceFirstChar { it.uppercase() } + if (saved) " *" else "")
        },
        current = state.preferredProviderId,
        onSelect = { id ->
            onUpdateState { it.copy(preferredProviderId = id) }
            fetchStatus = ""
            testStatus = ""
        }
    )
    Spacer(Modifier.height(6.dp))
    HairlineDivider()

    KitStackedFieldRow(
        title = if (state.preferredProviderId == "custom") "API key — Gateway / Custom (optional for Ollama)" else "API key — ${selectedProvider.name}",
        about = if (keySaved) {
            "Encrypted key saved in Keystore. Paste a new key to replace or fetch live models."
        } else if (state.preferredProviderId == "custom") {
            "Leave empty for local Ollama/LM Studio, or paste a key for any OpenAI-compatible gateway."
        } else {
            "Paste your key, tap Fetch live models to see every accessible model, pick one, test & save."
        },
        value = apiKeyDraft,
        placeholder = if (keySaved) "•••••••• (saved — paste new to replace)" else "Paste API key here",
        isSecret = !revealKey,
        testTag = "ai_api_key_input",
        onChange = { apiKeyDraft = it },
        actions = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KitWordAction(
                    label = "Save key",
                    color = if (apiKeyDraft.isNotBlank()) ItachiColors.Signal else ItachiColors.FaintFlat,
                    testTag = "ai_save_key_button"
                ) {
                    if (ToniBackend.isReady() && apiKeyDraft.isNotBlank()) {
                        ToniBackend.ai.saveApiKey(state.preferredProviderId, apiKeyDraft)
                        apiKeyDraft = ""
                        vaultRev++
                        onUpdateState { it.copy(onlineAiEnabled = true) }
                        onSay("Encrypted key saved and Online AI enabled.")
                    } else {
                        onSay("Paste an API key first.")
                    }
                }
                KitWordAction(
                    label = if (fetching) "Fetching..." else "Fetch models",
                    testTag = "ai_fetch_models_button"
                ) {
                    if (ToniBackend.isReady() && !fetching) {
                        fetching = true
                        fetchStatus = "Fetching live models accessible by this key..."
                        scope.launch {
                            ToniBackend.ai.fetchLiveModels(
                                providerId = state.preferredProviderId,
                                draftApiKey = apiKeyDraft,
                                customBaseUrl = state.customServerUrl
                            ).fold(
                                onSuccess = { models ->
                                    liveModels = models
                                    fetchStatus = "Found ${models.size} live models. Tap one below to choose."
                                },
                                onFailure = { err ->
                                    liveModels = emptyList()
                                    fetchStatus = "Fetch failed: ${err.message}"
                                }
                            )
                            fetching = false
                        }
                    }
                }
                KitWordAction(if (revealKey) "Hide" else "Show", color = ItachiColors.MistFlat) {
                    revealKey = !revealKey
                }
                if (keySaved) {
                    KitWordAction("Clear", color = ItachiColors.AmberFlat) {
                        ToniBackend.ai.saveApiKey(state.preferredProviderId, "")
                        vaultRev++
                        liveModels = emptyList()
                        fetchStatus = ""
                        testStatus = ""
                        onSay("API key deleted.")
                    }
                }
            }
        }
    )

    if (fetchStatus.isNotBlank()) {
        Spacer(Modifier.height(6.dp))
        KitBody(fetchStatus, 13.5f, if (liveModels.isNotEmpty()) ItachiColors.Good else ItachiColors.AmberFlat)
    }

    if (liveModels.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        KitUnderlineField(
            value = modelSearch,
            placeholder = "Filter ${liveModels.size} live models...",
            fullWidth = true,
            onChange = { modelSearch = it }
        )
        val filteredModels = remember(liveModels, modelSearch) {
            if (modelSearch.isBlank()) liveModels
            else liveModels.filter { it.contains(modelSearch.trim(), ignoreCase = true) }
        }
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .verticalScroll(rememberScrollState())
        ) {
            filteredModels.forEach { mId ->
                val isSelected = mId == modelDraft.ifBlank { selectedProvider.modelPlaceholder }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable {
                            modelDraft = mId
                            testStatus = ""
                            onSay("Selected $mId. Tap Test model, then Save model.")
                        }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = if (isSelected) "●  $mId" else mId,
                        fontFamily = AnekFontFamily,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 14.sp,
                        color = if (isSelected) ItachiColors.Good else ItachiColors.IceFlat
                    )
                }
                HairlineDivider()
            }
        }
    }

    KitStackedFieldRow(
        title = "Selected model",
        about = testStatus.ifBlank { "Default: ${selectedProvider.modelPlaceholder}. Pick from live list above or type an ID." },
        value = modelDraft,
        placeholder = selectedProvider.modelPlaceholder,
        testTag = "ai_model_input",
        onChange = { v -> modelDraft = v },
        actions = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KitWordAction(
                    label = if (testing) "Testing..." else "Test model",
                    testTag = "ai_test_model_button"
                ) {
                    if (ToniBackend.isReady() && !testing) {
                        val target = modelDraft.trim().ifBlank { selectedProvider.modelPlaceholder }
                        testing = true
                        testStatus = "Sending live check to $target..."
                        scope.launch {
                            val res = ToniBackend.ai.testModel(
                                providerId = state.preferredProviderId,
                                draftApiKey = apiKeyDraft,
                                modelId = target,
                                customBaseUrl = state.customServerUrl
                            )
                            testStatus = res.summary
                            testing = false
                        }
                    }
                }
                KitWordAction(
                    label = "Save model",
                    color = ItachiColors.Good,
                    testTag = "ai_save_model_button"
                ) {
                    if (ToniBackend.isReady()) {
                        val savedId = modelDraft.trim().ifBlank { selectedProvider.modelPlaceholder }
                        ToniBackend.ai.saveModelOverride(state.preferredProviderId, savedId)
                        modelDraft = savedId
                        if (apiKeyDraft.isNotBlank()) {
                            ToniBackend.ai.saveApiKey(state.preferredProviderId, apiKeyDraft)
                            apiKeyDraft = ""
                            vaultRev++
                            onUpdateState { it.copy(onlineAiEnabled = true) }
                        }
                        onSay("Saved model $savedId.")
                    }
                }
            }
        }
    )

    KitHead("Gateway / Custom OpenAI URL")
    KitRow(
        title = "Run GGUF models with no external app",
        about = "Download from 105 MB up to 4.68 GB and tap Load & Use.",
        right = { KitWordAction("Open Offline") { onSelectPage(SettingsPage.Offline) } }
    )
    KitStackedFieldRow(
        title = "Gateway or Local server URL",
        about = "Works with LiteLLM, OneAPI, Cloudflare AI Gateway, vLLM, Ollama, LM Studio, or any OpenAI-compatible URL.",
        value = state.customServerUrl,
        placeholder = "https://your-gateway.com/v1 or http://127.0.0.1:8080/v1",
        testTag = "ai_local_url_input",
        onChange = { v -> onUpdateState { it.copy(customServerUrl = v) } },
        actions = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KitWordAction("Fetch URL models") {
                    if (ToniBackend.isReady() && state.customServerUrl.isNotBlank()) {
                        scope.launch {
                            ToniBackend.ai.fetchLiveModels("custom", apiKeyDraft, state.customServerUrl).fold(
                                onSuccess = { models ->
                                    liveModels = models
                                    fetchStatus = "Found ${models.size} models at server."
                                },
                                onFailure = { err -> fetchStatus = "Error: ${err.message}" }
                            )
                        }
                    }
                }
                KitWordAction("Check server") {
                    if (ToniBackend.isReady()) {
                        scope.launch { onSay(ToniBackend.ai.probeLocalServer(state.customServerUrl).summary) }
                    }
                }
            }
        }
    )

    KitHead("Privacy")
    KitRow("Allow private prompts to cloud", "Off keeps sensitive prompts (OTP, password, bank) local-only.", right = {
        KitSwitch(state.allowPrivateToCloud) { on -> onUpdateState { it.copy(allowPrivateToCloud = on) } }
    })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsOfflinePage(
    state: JarvisUiState,
    onUpdateState: ((JarvisUiState) -> JarvisUiState) -> Unit,
    onSay: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val caps = remember { if (ToniBackend.isReady()) ToniBackend.localRuntime.inspectDevice() else null }
    var filesRev by remember { mutableIntStateOf(0) }
    val downloads by if (ToniBackend.isReady()) {
        ToniBackend.downloader.downloads.collectAsState()
    } else {
        remember { mutableStateOf(emptyMap<String, ModelDownloadState>()) }
    }
    val llmStatus by if (ToniBackend.isReady()) {
        ToniBackend.localLlm.status.collectAsState()
    } else {
        remember { mutableStateOf(LocalLlmStatus()) }
    }
    var customModelUrl by remember { mutableStateOf("") }
    var serverProbe by remember { mutableStateOf("") }
    var modelCategory by remember { mutableStateOf("All") }
    var modelSearch by remember { mutableStateOf("") }

    val completedCount = downloads.values.count { it.status == DownloadStatus.Completed }
    val installed = remember(filesRev, completedCount) {
        if (ToniBackend.isReady()) ToniBackend.localRuntime.installedModels() else emptyList()
    }

    if (caps != null) {
        KitBody("${caps.tierLabel} • Built for 64-bit (${caps.primaryAbi}).", 14.5f, ItachiColors.MistFlat)
        Spacer(Modifier.height(8.dp))
        KitRow("RAM", "${caps.availableRamMb} MB free / ${caps.totalRamMb} MB total", right = {
            Text(
                if (caps.lowRamDevice) "Low RAM" else "OK",
                fontFamily = AnekFontFamily,
                fontSize = 14.sp,
                color = if (caps.lowRamDevice) ItachiColors.AmberFlat else ItachiColors.Good
            )
        })
        KitRow("Storage free", "${caps.freeStorageMb} MB available", right = {
            Text("${caps.cpuCores} cores", fontFamily = AnekFontFamily, fontSize = 14.sp, color = ItachiColors.MistFlat)
        })
    }

    KitRow("Use offline AI", "Runs loaded GGUF models directly inside TONI (no external app).", right = {
        KitSwitch(state.offlineAiEnabled) { on -> onUpdateState { it.copy(offlineAiEnabled = on) } }
    })

    val ctx = LocalContext.current
    val voskProgressMap = remember { mutableStateMapOf<String, String>() }
    val voskBusyMap = remember { mutableStateMapOf<String, Boolean>() }
    var voskRev by remember { mutableIntStateOf(0) }

    KitHead("Offline Speech Recognition (Vosk STT)")
    KitBody("Download once to make TONI genuinely listen offline without Google Speech Services.", 13.5f, ItachiColors.MistFlat)
    Spacer(Modifier.height(6.dp))
    VoskModelManager.CATALOG.forEach { spec ->
        val installedVosk = remember(voskRev) { VoskModelManager.isInstalled(ctx, spec) }
        val isBusy = voskBusyMap[spec.id] == true
        val statusText = voskProgressMap[spec.id].orEmpty()
        KitRow(
            title = spec.label,
            about = when {
                isBusy && statusText.isNotBlank() -> statusText
                installedVosk -> "Installed • Ready offline (${spec.sizeLabel})"
                statusText.isNotBlank() -> statusText
                else -> "${spec.sizeLabel} • Real offline speech-to-text"
            },
            right = {
                if (installedVosk) {
                    KitWordAction("Delete", color = ItachiColors.AmberFlat) {
                        VoskModelManager.deleteModel(ctx, spec)
                        voskProgressMap.remove(spec.id)
                        voskRev++
                        onSay("${spec.label} removed.")
                    }
                } else {
                    KitWordAction(
                        label = if (isBusy) "Working…" else "Download (${spec.sizeLabel})",
                        color = if (isBusy) ItachiColors.MistFlat else ItachiColors.Signal
                    ) {
                        if (!isBusy) {
                            voskBusyMap[spec.id] = true
                            voskProgressMap[spec.id] = "Starting…"
                            scope.launch {
                                val res = VoskModelManager.downloadAndInstall(ctx, spec) { _, msg ->
                                    voskProgressMap[spec.id] = msg
                                }
                                voskBusyMap[spec.id] = false
                                voskRev++
                                res.fold(
                                    onSuccess = {
                                        voskProgressMap[spec.id] = "Ready offline"
                                        onSay(it)
                                    },
                                    onFailure = {
                                        val m = it.message ?: "Download failed."
                                        voskProgressMap[spec.id] = m
                                        onSay(m)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        )
    }
    Spacer(Modifier.height(10.dp))

    KitRow(
        title = "In-app llama.cpp engine",
        about = when {
            llmStatus.loading -> "Loading model into RAM..."
            llmStatus.loadedModelName != null -> "Active: ${llmStatus.loadedModelName}" +
                if (llmStatus.lastTokensPerSec > 0f) " • %.1f tok/s".format(llmStatus.lastTokensPerSec) else ""
            llmStatus.lastError.isNotBlank() -> "Error: ${llmStatus.lastError}"
            else -> "No GGUF loaded yet. Download any model below and tap Load & Use."
        },
        right = {
            if (llmStatus.loadedModelName != null) {
                KitWordAction("Unload", color = ItachiColors.AmberFlat) {
                    scope.launch {
                        ToniBackend.localLlm.unload()
                        ToniBackend.settingsStore.setActiveLocalModel("")
                        onSay("Unloaded local model from memory.")
                    }
                }
            }
        }
    )

    KitHead("Local models (${if (ToniBackend.isReady()) ToniBackend.downloader.catalog.size else 21} verified GGUF)")
    KitBody(
        "Direct in-app HTTPS downloads (105 MB – 4.68 GB). Pick Fast for quickest voice replies, Coding for code, or Reasoning for logic — no external app required.",
        13.5f,
        ItachiColors.FaintFlat
    )
    Spacer(Modifier.height(8.dp))

    if (ToniBackend.isReady()) {
        KitPick(
            options = ToniBackend.downloader.categories.map { it to it },
            current = modelCategory,
            onSelect = { modelCategory = it }
        )
        Spacer(Modifier.height(8.dp))
        KitUnderlineField(
            value = modelSearch,
            placeholder = "Search offline models (Qwen, Llama, Gemma, DeepSeek, Phi...)",
            fullWidth = true,
            onChange = { modelSearch = it }
        )
        Spacer(Modifier.height(8.dp))

        val visibleCatalog = remember(modelCategory, modelSearch) {
            ToniBackend.downloader.catalog.filter { m ->
                val catOk = modelCategory == "All" || m.category.equals(modelCategory, ignoreCase = true)
                val q = modelSearch.trim()
                val searchOk = q.isEmpty() ||
                    m.name.contains(q, ignoreCase = true) ||
                    m.notes.contains(q, ignoreCase = true) ||
                    m.kind.contains(q, ignoreCase = true)
                catOk && searchOk
            }
        }
        visibleCatalog.forEach { model ->
            val dl = downloads[model.id]
            val exists = remember(filesRev, completedCount) { ToniBackend.downloader.isInstalled(model.fileName) }
            val isLoaded = llmStatus.loadedModelName == model.fileName
            val fitsRam = caps == null || caps.totalRamMb >= model.minRamMb
            val fitsStorage = caps == null || caps.freeStorageMb >= model.approxSizeMb + 128L

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(model.name, fontFamily = AnekFontFamily, fontSize = 15.5.sp, color = ItachiColors.IceFlat)
                Spacer(Modifier.height(2.dp))
                val minRamLabel = if (model.minRamMb >= 1024L && model.minRamMb % 1024L == 0L) {
                    "${model.minRamMb / 1024L} GB"
                } else {
                    "${model.minRamMb} MB"
                }
                Text(
                    "${model.kind} • ${model.sizeLabel} • min $minRamLabel RAM\n${model.notes}" +
                        if (!fitsRam) "\nWarning: device RAM is below recommended minimum." else "" +
                        if (!fitsStorage) "\nWarning: low free storage." else "",
                    fontFamily = AnekFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    color = if (fitsRam && fitsStorage) ItachiColors.MistFlat else ItachiColors.AmberFlat
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when {
                        dl?.status == DownloadStatus.Downloading -> {
                            KitWordAction("Cancel", color = ItachiColors.AmberFlat) {
                                ToniBackend.downloader.cancel(model.id)
                            }
                        }
                        exists -> {
                            if (isLoaded) {
                                KitWordAction("Unload", color = ItachiColors.Good) {
                                    scope.launch {
                                        ToniBackend.localLlm.unload()
                                        ToniBackend.settingsStore.setActiveLocalModel("")
                                        onSay("Model unloaded.")
                                    }
                                }
                            } else {
                                KitWordAction(if (llmStatus.loading) "Loading..." else "Load & Use", color = ItachiColors.Good) {
                                    if (!llmStatus.loading) {
                                        val file = java.io.File(ToniBackend.localRuntime.modelsDir, model.fileName)
                                        onUpdateState { it.copy(offlineAiEnabled = true) }
                                        scope.launch {
                                            ToniBackend.localLlm.loadModel(file).fold(
                                                onSuccess = { msg ->
                                                    ToniBackend.settingsStore.setActiveLocalModel(model.fileName)
                                                    onSay(msg)
                                                },
                                                onFailure = { err -> onSay(err.message ?: "Load failed.") }
                                            )
                                        }
                                    }
                                }
                            }
                            KitWordAction("Delete", color = ItachiColors.AmberFlat) {
                                scope.launch {
                                    if (isLoaded) ToniBackend.localLlm.unload()
                                    if (ToniBackend.downloader.deleteModel(model.fileName)) {
                                        filesRev++
                                        onSay("Deleted ${model.fileName}.")
                                    }
                                }
                            }
                        }
                        else -> {
                            KitWordAction("Download (${model.sizeLabel})", testTag = "download_${model.id}") {
                                ToniBackend.downloader.startCatalogDownload(model)
                                onSay("Downloading ${model.name} (${model.sizeLabel})...")
                            }
                        }
                    }
                }
                if (dl != null && dl.status == DownloadStatus.Downloading) {
                    Spacer(Modifier.height(6.dp))
                    KitProgressBar(dl.fraction)
                    Text(dl.message, fontFamily = AnekFontFamily, fontSize = 12.5.sp, color = ItachiColors.Signal)
                } else if (dl != null && dl.status == DownloadStatus.Failed) {
                    Spacer(Modifier.height(4.dp))
                    Text(dl.message, fontFamily = AnekFontFamily, fontSize = 12.5.sp, color = ItachiColors.AmberFlat)
                } else if (isLoaded) {
                    Text("Loaded & active inside TONI", fontFamily = AnekFontFamily, fontSize = 12.5.sp, color = ItachiColors.Good)
                } else if (exists) {
                    Text("Downloaded — tap Load & Use to activate", fontFamily = AnekFontFamily, fontSize = 12.5.sp, color = ItachiColors.MistFlat)
                }
            }
            HairlineDivider()
        }
    }

    KitStackedFieldRow(
        title = "Custom model URL (.gguf or .onnx)",
        about = "Paste any direct HTTPS link for a custom LLM (.gguf) or wake-word model (hey_toni.onnx).",
        value = customModelUrl,
        placeholder = "https://.../model.gguf",
        testTag = "offline_custom_model_url",
        onChange = { customModelUrl = it },
        actions = {
            KitWordAction("Download URL", testTag = "offline_download_custom_button") {
                if (ToniBackend.isReady() && customModelUrl.isNotBlank()) {
                    ToniBackend.downloader.startCustomDownload(customModelUrl).fold(
                        onSuccess = { name ->
                            customModelUrl = ""
                            onSay("Started downloading $name.")
                        },
                        onFailure = { err -> onSay(err.message ?: "Invalid download URL.") }
                    )
                } else {
                    onSay("Paste a direct HTTPS .gguf or .onnx URL.")
                }
            }
        }
    )

    KitHead("Installed models (${installed.size})")
    if (installed.isEmpty()) {
        KitBody("No .gguf or .onnx files installed yet.", 14f, ItachiColors.FaintFlat)
    } else {
        installed.forEach { entry ->
            val isGguf = entry.name.endsWith(".gguf", ignoreCase = true)
            val isLoaded = llmStatus.loadedModelName == entry.name
            KitRow(
                title = entry.name,
                about = "${(entry.sizeBytes / (1024L * 1024L)).coerceAtLeast(1L)} MB" + if (isLoaded) " • Active" else "",
                right = {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isGguf && !isLoaded) {
                            KitWordAction("Load", color = ItachiColors.Good) {
                                onUpdateState { it.copy(offlineAiEnabled = true) }
                                scope.launch {
                                    ToniBackend.localLlm.loadModel(entry.file).fold(
                                        onSuccess = { msg ->
                                            ToniBackend.settingsStore.setActiveLocalModel(entry.name)
                                            onSay(msg)
                                        },
                                        onFailure = { err -> onSay(err.message ?: "Load failed.") }
                                    )
                                }
                            }
                        }
                        KitWordAction("Delete", color = ItachiColors.AmberFlat) {
                            scope.launch {
                                if (isLoaded) ToniBackend.localLlm.unload()
                                if (ToniBackend.downloader.deleteModel(entry.name)) {
                                    filesRev++
                                    onSay("Deleted ${entry.name}.")
                                }
                            }
                        }
                    }
                }
            )
        }
    }

    KitHead("Optional external server")
    KitStackedFieldRow(
        title = "OpenAI-compatible URL (optional)",
        about = serverProbe.ifBlank { "Only needed if you also connect Ollama / LM Studio on LAN." },
        value = state.customServerUrl,
        placeholder = "http://127.0.0.1:8080/v1",
        testTag = "offline_server_url_input",
        onChange = { v -> onUpdateState { it.copy(customServerUrl = v) } },
        actions = {
            KitWordAction("Test server", testTag = "offline_test_server_button") {
                if (ToniBackend.isReady()) {
                    serverProbe = "Checking..."
                    scope.launch {
                        serverProbe = ToniBackend.ai.probeLocalServer(state.customServerUrl).summary
                    }
                }
            }
        }
    )
}

@Composable
internal fun SettingsVoicePage(
    state: JarvisUiState,
    onUpdateState: ((JarvisUiState) -> JarvisUiState) -> Unit,
    onSelectPage: (SettingsPage) -> Unit,
    onSay: (String) -> Unit
) {
    val wakeModel = remember { if (ToniBackend.isReady()) ToniBackend.localRuntime.customWakeWordModel() else null }
    var wakeRunning by remember { mutableStateOf(ToniBackend.voice?.isWakeWordRunning() == true) }
    var engineMode by remember { mutableStateOf(if (ToniBackend.isReady()) ToniBackend.settingsStore.getVoiceEngine() else "auto") }
    var cloudVoice by remember { mutableStateOf(if (ToniBackend.isReady()) ToniBackend.settingsStore.getCloudVoiceName() else "Kore") }
    val deviceVoices = remember { ToniBackend.voice?.availableVoiceNames().orEmpty() }
    val hasGemini = ToniBackend.isReady() && ToniBackend.ai.hasApiKey("gemini")
    val hasOpenAi = ToniBackend.isReady() && ToniBackend.ai.hasApiKey("openai")

    KitRow(
        title = "Test TONI voice",
        about = when {
            engineMode != "device" && (hasGemini || hasOpenAi) -> "Uses natural neural voice (${if (hasGemini) "Gemini" else "OpenAI"})."
            else -> "Uses highest-quality Hindi/English device voice with sentence pacing."
        },
        right = {
            KitWordAction("Speak") {
                val speed = state.voiceSpeed.toFloatOrNull() ?: 0.98f
                ToniBackend.voice?.speak(
                    "Hey bro, I'm TONI. My voice is tuned to sound warm, clear, and natural.",
                    speed = speed
                )
                onSay("Playing voice sample.")
            }
        }
    )

    KitRow(
        title = "Locked conversation language",
        about = "Voice & replies stay locked here. To switch by voice, TONI asks permission first.",
        right = null
    )
    KitPick(
        options = ConversationLanguage.entries.map { it.code to it.label },
        current = state.preferredLanguage,
        onSelect = { code ->
            val lang = ConversationLanguage.fromCode(code)
            onUpdateState { it.copy(preferredLanguage = lang.code) }
            ToniBackend.voice?.setLockedLanguage(lang)
            onSay("Language locked to ${lang.label}.")
        }
    )
    Spacer(Modifier.height(6.dp))
    HairlineDivider()

    KitRow("Voice engine", "Auto uses Gemini/OpenAI neural voice with speaker lock, else one locked device voice.", right = null)
    KitPick(
        options = listOf("auto" to "Auto (Neural)", "cloud" to "Cloud Neural", "device" to "Device TTS"),
        current = engineMode,
        onSelect = { mode ->
            engineMode = mode
            if (ToniBackend.isReady()) ToniBackend.settingsStore.setVoiceEngine(mode)
            ToniBackend.voice?.resetVoiceEngineLock()
            onSay("Voice engine set to $mode.")
        }
    )
    Spacer(Modifier.height(6.dp))
    HairlineDivider()

    if (hasGemini || hasOpenAi || engineMode != "device") {
        val cloudOptions = when {
            hasGemini -> ToniCloudTts.GEMINI_VOICES.map { it to "$it (Gemini)" }
            hasOpenAi -> ToniCloudTts.OPENAI_VOICES.map { it to "$it (OpenAI)" }
            else -> (ToniCloudTts.GEMINI_VOICES.take(4) + ToniCloudTts.OPENAI_VOICES.take(3)).map { it to it }
        }
        KitRow(
            title = "Neural cloud voice",
            about = if (hasGemini || hasOpenAi) "Active voice: $cloudVoice" else "Save a Gemini or OpenAI API key in Settings > AI to enable neural cloud voice.",
            right = null
        )
        KitPick(
            options = cloudOptions,
            current = cloudVoice,
            onSelect = { v ->
                cloudVoice = v
                if (ToniBackend.isReady()) ToniBackend.settingsStore.setCloudVoiceName(v)
                ToniBackend.voice?.resetVoiceEngineLock()
                onSay("Cloud voice set to $v.")
            }
        )
        Spacer(Modifier.height(6.dp))
        HairlineDivider()
    }

    if (deviceVoices.isNotEmpty()) {
        KitRow("Device fallback voice", state.localVoiceName.ifBlank { "Auto (best Hindi/English)" }, right = null)
        KitPick(
            options = listOf("" to "Auto best") + deviceVoices.take(6).map { v -> v to v.take(14) },
            current = state.localVoiceName,
            onSelect = { selected ->
                onUpdateState { it.copy(localVoiceName = selected) }
                ToniBackend.voice?.selectVoice(selected)
                onSay(if (selected.isBlank()) "Auto-selecting highest-quality voice." else "Voice set to $selected.")
            }
        )
        Spacer(Modifier.height(6.dp))
        HairlineDivider()
    }

    KitRow(
        title = "Offline ONNX wake model",
        about = if (wakeModel != null) "Loaded: ${wakeModel.name}" else "Add hey_toni.onnx in Offline > Custom model URL.",
        right = {
            if (wakeModel != null) {
                KitWordAction(
                    label = if (wakeRunning) "Stop" else "Enable",
                    color = if (wakeRunning) ItachiColors.AmberFlat else ItachiColors.Good
                ) {
                    val v = ToniBackend.voice
                    if (v != null) {
                        if (wakeRunning) {
                            v.stopWakeWord()
                            wakeRunning = false
                            onSay("ONNX wake detector stopped.")
                        } else {
                            v.startCustomOnnxWakeWord(wakeModel) { ok, msg ->
                                wakeRunning = ok
                                onSay(msg)
                            }
                        }
                    }
                }
            } else {
                KitWordAction("Add model") { onSelectPage(SettingsPage.Offline) }
            }
        }
    )
    KitRow("Phrase wake (SpeechRecognizer)", "Listen for “Hey Toni” when mic is active.", right = {
        KitSwitch(state.wakeWordEnabled) { on -> onUpdateState { it.copy(wakeWordEnabled = on) } }
    })
    KitRow("Headphones mode", "Allows interrupting while TONI speaks.", right = {
        KitSwitch(state.headphonesMode) { on -> onUpdateState { it.copy(headphonesMode = on) } }
    })
    KitStackedFieldRow(
        title = "Speech speed",
        about = "0.95–1.0 sounds natural (range 0.65 – 1.8).",
        value = state.voiceSpeed,
        placeholder = "0.98",
        onChange = { v -> onUpdateState { it.copy(voiceSpeed = v) } }
    )
    KitStackedFieldRow(
        title = "Silence wait (seconds)",
        about = "Wait duration before ending a spoken turn.",
        value = state.silenceWaitSec,
        placeholder = "1.2",
        onChange = { v -> onUpdateState { it.copy(silenceWaitSec = v) } }
    )
}

@Composable
internal fun SettingsConnectionsPage(
    state: JarvisUiState,
    onSelectPage: (SettingsPage) -> Unit
) {
    val scope = rememberCoroutineScope()
    var repoInput by remember { mutableStateOf("") }
    var repoSummary by remember { mutableStateOf("") }
    var analyzing by remember { mutableStateOf(false) }

    KitHead("GitHub Repository Analyzer")
    KitStackedFieldRow(
        title = "Inspect repository",
        about = "Read-only HTTPS metadata, license, Android markers, and security check (never executes code).",
        value = repoInput,
        placeholder = "owner/repo or https://github.com/owner/repo",
        testTag = "github_repo_input",
        onChange = { repoInput = it },
        actions = {
            KitWordAction(
                label = if (analyzing) "Analyzing..." else "Analyze",
                testTag = "github_analyze_button"
            ) {
                if (ToniBackend.isReady() && repoInput.isNotBlank() && !analyzing) {
                    analyzing = true
                    repoSummary = "Fetching repository metadata..."
                    scope.launch {
                        val res = ToniBackend.github.analyze(repoInput)
                        repoSummary = res.fold(
                            onSuccess = { r ->
                                "${r.fullName} • ${r.primaryLanguage} • ${r.licenseName}\n" +
                                    "Android: ${r.androidHints.joinToString(", ").ifBlank { "None detected" }}\n" +
                                    "Notes: ${r.securityNotes.joinToString(" ")}"
                            },
                            onFailure = { "Error: ${it.message}" }
                        )
                        analyzing = false
                    }
                }
            }
        }
    )
    if (repoSummary.isNotBlank()) {
        KitBody(repoSummary, 13.5f, ItachiColors.MistFlat)
        Spacer(Modifier.height(8.dp))
    }

    KitHead("Local runtime")
    KitRow(
        title = "In-app llama.cpp status",
        about = ToniBackend.localLlm.loadedModelName()?.let { "Active: $it" } ?: "No local model loaded.",
        right = { KitWordAction("Offline") { onSelectPage(SettingsPage.Offline) } }
    )
}

@Composable
internal fun SettingsPermissionsPage(
    state: JarvisUiState,
    onUpdateState: ((JarvisUiState) -> JarvisUiState) -> Unit,
    onSay: (String) -> Unit
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var rev by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) rev++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        rev++
        onSay(if (ok) "Microphone permission granted." else "Microphone permission denied.")
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        rev++
        onSay(if (ok) "Notifications enabled." else "Notifications denied.")
    }

    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        rev++
        onSay(if (ok) "Contacts permission granted." else "Contacts permission denied.")
    }
    val callLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        rev++
        onSay(if (ok) "Phone call permission granted." else "Phone call permission denied.")
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        rev++
        onSay(if (ok) "Camera/Flashlight permission granted." else "Camera permission denied.")
    }

    val micGranted = remember(rev) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val notifGranted = remember(rev) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val contactsGranted = remember(rev) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }
    val callGranted = remember(rev) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    }
    val cameraGranted = remember(rev) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val writeSettingsGranted = remember(rev) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(ctx)
    }
    val overlayGranted = remember(rev) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(ctx)
    }
    val accEnabled = remember(rev) { isPlaylistAccessibilityEnabled(ctx) }

    KitRow(
        title = "Microphone",
        about = "Required for voice input, Vosk offline STT, and hands-free listening.",
        right = {
            KitWordAction(
                label = if (micGranted) "Granted" else "Grant",
                color = if (micGranted) ItachiColors.Good else ItachiColors.Signal
            ) {
                if (!micGranted) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    )
    KitRow(
        title = "Notifications",
        about = "Needed for the active microphone foreground service indicator.",
        right = {
            KitWordAction(
                label = if (notifGranted) "Granted" else "Grant",
                color = if (notifGranted) ItachiColors.Good else ItachiColors.Signal
            ) {
                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    )
    KitRow(
        title = "Contacts",
        about = "Required for WhatsApp messaging and calling contacts by name.",
        right = {
            KitWordAction(
                label = if (contactsGranted) "Granted" else "Grant",
                color = if (contactsGranted) ItachiColors.Good else ItachiColors.Signal
            ) {
                if (!contactsGranted) contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }
    )
    KitRow(
        title = "Phone calls",
        about = "Lets TONI place direct phone calls when you ask.",
        right = {
            KitWordAction(
                label = if (callGranted) "Granted" else "Grant",
                color = if (callGranted) ItachiColors.Good else ItachiColors.Signal
            ) {
                if (!callGranted) callLauncher.launch(Manifest.permission.CALL_PHONE)
            }
        }
    )
    KitRow(
        title = "Camera / Flashlight",
        about = "Needed for torch / flashlight automation commands.",
        right = {
            KitWordAction(
                label = if (cameraGranted) "Granted" else "Grant",
                color = if (cameraGranted) ItachiColors.Good else ItachiColors.Signal
            ) {
                if (!cameraGranted) cameraLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    )
    KitRow(
        title = "Modify system brightness",
        about = "Allows screen brightness commands via Playlist PhoneControlManager.",
        right = {
            KitWordAction(
                label = if (writeSettingsGranted) "Enabled" else "Open Settings",
                color = if (writeSettingsGranted) ItachiColors.Good else ItachiColors.Signal
            ) {
                if (!writeSettingsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
    )
    KitRow(
        title = "Display over other apps",
        about = "Helps launch apps reliably from background automation.",
        right = {
            KitWordAction(
                label = if (overlayGranted) "Enabled" else "Open Settings",
                color = if (overlayGranted) ItachiColors.Good else ItachiColors.Signal
            ) {
                if (!overlayGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
    )
    KitRow(
        title = "TONI Device Automation (Accessibility)",
        about = "Playlist JarvisAccessibilityService — WhatsApp send/call, YouTube play, tap, scroll, type & screen reading.",
        right = {
            KitWordAction(
                label = if (accEnabled) "Enabled" else "Open Settings",
                color = if (accEnabled) ItachiColors.Good else ItachiColors.Signal
            ) {
                if (ToniBackend.isReady()) {
                    ToniBackend.actions.openAccessibilitySettings()
                } else {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    )
    KitRow("Autonomy level", "Observer suggests only. Balanced asks before risky actions.", right = null)
    KitPick(
        options = listOf("observer" to "Observer", "balanced" to "Balanced", "autonomous" to "Autonomous"),
        current = state.autonomyMode,
        onSelect = { v -> onUpdateState { it.copy(autonomyMode = v) } }
    )
    Spacer(Modifier.height(6.dp))
    HairlineDivider()
    KitHead("Risk policy")
    ToniCatalog.capabilitiesReversible.forEach { cap ->
        KitRow(cap, "Allowed in Balanced mode", right = { Text("Allow", color = ItachiColors.Good, fontFamily = AnekFontFamily, fontSize = 14.sp) })
    }
    ToniCatalog.capabilitiesConsequential.forEach { cap ->
        KitRow(cap, "Prompts before executing", right = { Text("Ask", color = ItachiColors.Signal, fontFamily = AnekFontFamily, fontSize = 14.sp) })
    }
    ToniCatalog.capabilitiesIrreversible.forEach { cap ->
        KitRow(cap, "Never runs automatically", right = { Text("Always ask", color = ItachiColors.AmberFlat, fontFamily = AnekFontFamily, fontSize = 14.sp) })
    }
}
