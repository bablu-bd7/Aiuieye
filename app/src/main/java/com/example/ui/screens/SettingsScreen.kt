package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.models.EyeKind
import com.example.data.models.FocusTheme
import com.example.data.models.JarvisUiState
import com.example.data.models.SettingsPage
import com.example.toni.ToniBackend
import com.example.ui.theme.AnekFontFamily
import com.example.ui.theme.ItachiColors

/**
 * Hairline TONI Settings shell backed by real Keystore encryption, persistent preferences,
 * verified HTTPS model downloads, real usage tracking, and live Android permissions.
 * Zero demo/mock data.
 */
@Composable
fun SettingsScreen(
    state: JarvisUiState,
    onSelectPage: (SettingsPage) -> Unit,
    onUpdateState: ((JarvisUiState) -> JarvisUiState) -> Unit,
    onAddMemory: (entity: String, key: String, value: String) -> Unit,
    onForgetMemory: (String) -> Unit,
    onClearMemory: () -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var statusMessage by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ItachiColors.Ground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("settings_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to cockpit",
                    tint = ItachiColors.Signal,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "TONI settings",
                fontFamily = AnekFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                color = ItachiColors.IceFlat
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (ToniBackend.isReady()) "Backend active" else "Initializing",
                fontFamily = AnekFontFamily,
                fontSize = 12.sp,
                color = if (ToniBackend.isReady()) ItachiColors.Good else ItachiColors.AmberFlat,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
        HairlineDivider()

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 680.dp
            if (isWide) {
                Row(modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 20.dp)) {
                    Column(
                        modifier = Modifier
                            .width(168.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SettingsPage.entries.forEach { page ->
                            NavWordItem(
                                label = page.title,
                                selected = page == state.settingsPage,
                                onClick = {
                                    statusMessage = ""
                                    onSelectPage(page)
                                }
                            )
                        }
                    }
                    Spacer(Modifier.width(24.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 32.dp)
                    ) {
                        SettingsPageContent(
                            page = state.settingsPage,
                            state = state,
                            onUpdateState = onUpdateState,
                            onSelectPage = onSelectPage,
                            onAddMemory = onAddMemory,
                            onForgetMemory = onForgetMemory,
                            onClearMemory = onClearMemory,
                            onClearHistory = onClearHistory,
                            onSay = { statusMessage = it }
                        )
                        if (statusMessage.isNotBlank()) {
                            Spacer(Modifier.height(16.dp))
                            Text(statusMessage, fontFamily = AnekFontFamily, fontSize = 14.sp, color = ItachiColors.Signal)
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SettingsPage.entries.forEach { page ->
                            NavWordItem(
                                label = page.title,
                                selected = page == state.settingsPage,
                                onClick = {
                                    statusMessage = ""
                                    onSelectPage(page)
                                }
                            )
                        }
                    }
                    HairlineDivider()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        SettingsPageContent(
                            page = state.settingsPage,
                            state = state,
                            onUpdateState = onUpdateState,
                            onSelectPage = onSelectPage,
                            onAddMemory = onAddMemory,
                            onForgetMemory = onForgetMemory,
                            onClearMemory = onClearMemory,
                            onClearHistory = onClearHistory,
                            onSay = { statusMessage = it }
                        )
                        if (statusMessage.isNotBlank()) {
                            Spacer(Modifier.height(18.dp))
                            Text(statusMessage, fontFamily = AnekFontFamily, fontSize = 14.sp, color = ItachiColors.Signal)
                        }
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPageContent(
    page: SettingsPage,
    state: JarvisUiState,
    onUpdateState: ((JarvisUiState) -> JarvisUiState) -> Unit,
    onSelectPage: (SettingsPage) -> Unit,
    onAddMemory: (entity: String, key: String, value: String) -> Unit,
    onForgetMemory: (String) -> Unit,
    onClearMemory: () -> Unit,
    onClearHistory: () -> Unit,
    onSay: (String) -> Unit
) {
    when (page) {
        SettingsPage.Start -> SettingsStartPage(state, onUpdateState, onSelectPage)
        SettingsPage.AI -> SettingsAiPage(state, onUpdateState, onSelectPage, onSay)
        SettingsPage.Offline -> SettingsOfflinePage(state, onUpdateState, onSay)
        SettingsPage.Voice -> SettingsVoicePage(state, onUpdateState, onSelectPage, onSay)
        SettingsPage.Connections -> SettingsConnectionsPage(state, onSelectPage)
        SettingsPage.Permissions -> SettingsPermissionsPage(state, onUpdateState, onSay)

        SettingsPage.You -> {
            KitStackedFieldRow(
                title = "Call you",
                about = "Saved locally and passed into TONI's system prompt.",
                value = state.addressUserAs,
                placeholder = "Your name",
                onChange = { v -> onUpdateState { it.copy(addressUserAs = v) } }
            )
            KitStackedFieldRow(
                title = "What you do",
                about = "Short sentence describing your work or focus.",
                value = state.userRole,
                placeholder = "Developer, student, designer...",
                onChange = { v -> onUpdateState { it.copy(userRole = v) } }
            )
            KitRow("Occasional humour", "Allows light replies when appropriate.", right = {
                KitSwitch(state.humourEnabled) { on -> onUpdateState { it.copy(humourEnabled = on) } }
            })
            KitStackedFieldRow(
                title = "Search folders",
                about = "Semicolon-separated paths (optional).",
                value = state.searchFolders,
                placeholder = "Optional paths",
                onChange = { v -> onUpdateState { it.copy(searchFolders = v) } }
            )
        }

        SettingsPage.Memory -> {
            var newKey by remember { mutableStateOf("") }
            var newValue by remember { mutableStateOf("") }
            KitHead("Add memory")
            KitStackedFieldRow(
                title = "Label",
                value = newKey,
                placeholder = "For example: Preferred language",
                onChange = { newKey = it }
            )
            KitStackedFieldRow(
                title = "Value",
                value = newValue,
                placeholder = "For example: English + Hindi",
                onChange = { newValue = it },
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        KitWordAction("Save memory") {
                            if (newKey.isNotBlank() && newValue.isNotBlank()) {
                                onAddMemory("User", newKey, newValue)
                                newKey = ""
                                newValue = ""
                                onSay("Saved to persistent memory.")
                            }
                        }
                        if (state.memoryEntries.isNotEmpty()) {
                            KitWordAction("Clear all", color = ItachiColors.AmberFlat) {
                                onClearMemory()
                                onSay("Cleared all saved memory.")
                            }
                        }
                    }
                }
            )
            KitHead("Saved entries")
            KitUnderlineField(
                value = state.memorySearch,
                placeholder = "Search saved memory",
                fullWidth = true,
                onChange = { q -> onUpdateState { it.copy(memorySearch = q) } }
            )
            Spacer(Modifier.height(10.dp))
            val filtered = state.memoryEntries.filter {
                state.memorySearch.isBlank() ||
                    it.key.contains(state.memorySearch, true) ||
                    it.value.contains(state.memorySearch, true) ||
                    it.entity.contains(state.memorySearch, true)
            }
            if (filtered.isEmpty()) {
                KitBody("No saved memory entries yet.", 14f, ItachiColors.FaintFlat)
            } else {
                filtered.groupBy { it.entity }.forEach { (entity, entries) ->
                    KitHead(entity)
                    entries.forEach { item ->
                        KitRow(
                            title = "${item.key} — ${item.value}",
                            about = item.source,
                            right = {
                                KitWordAction("Forget", color = ItachiColors.AmberFlat) {
                                    onForgetMemory(item.id)
                                    onSay("Entry removed.")
                                }
                            }
                        )
                    }
                }
            }
        }

        SettingsPage.Day -> {
            KitStackedFieldRow(
                title = "Work starts",
                value = state.workStart,
                placeholder = "09:00",
                onChange = { v -> onUpdateState { it.copy(workStart = v) } }
            )
            KitStackedFieldRow(
                title = "Home from",
                value = state.homeFrom,
                placeholder = "18:00",
                onChange = { v -> onUpdateState { it.copy(homeFrom = v) } }
            )
            KitRow("Discipline mode", "Controls reminders during work hours.", right = {
                KitPick(
                    options = listOf("gentle" to "Gentle", "contextual" to "Contextual", "enforced" to "Enforced"),
                    current = state.disciplineMode,
                    onSelect = { v -> onUpdateState { it.copy(disciplineMode = v) } }
                )
            })
        }

        SettingsPage.Behaviour -> {
            KitRow("Start-up sequence", "Assembly animation when opening the cockpit.", right = {
                KitPick(
                    options = listOf("full" to "Full", "off" to "Off"),
                    current = state.startupSequence,
                    onSelect = { v -> onUpdateState { it.copy(startupSequence = v) } }
                )
            })
            KitRow("Eye pattern", "Switch between 3D Lattice and Aperture iris.", right = {
                KitPick(
                    options = listOf("original" to "Original", "aperture" to "Aperture"),
                    current = if (state.eyeKind == EyeKind.OriginalLattice) "original" else "aperture",
                    onSelect = { v ->
                        onUpdateState { it.copy(eyeKind = if (v == "original") EyeKind.OriginalLattice else EyeKind.ApertureIris) }
                        onSay("Updated eye style.")
                    }
                )
            })
            KitRow("Cockpit mood", "Standard cyan, Crimson, or Deep focus gold.", right = {
                KitPick(
                    options = listOf("standard" to "Cyan", "crimson" to "Crimson", "gold" to "Gold"),
                    current = when (state.focusTheme) {
                        FocusTheme.Standard -> "standard"
                        FocusTheme.Crimson -> "crimson"
                        FocusTheme.DeepGold -> "gold"
                    },
                    onSelect = { v ->
                        val theme = when (v) {
                            "crimson" -> FocusTheme.Crimson
                            "gold" -> FocusTheme.DeepGold
                            else -> FocusTheme.Standard
                        }
                        onUpdateState { it.copy(focusTheme = theme) }
                        onSay("Cockpit mood set to ${theme.label}.")
                    }
                )
            })
            KitRow("Auto hands-free mood", "Shifts eye mood automatically based on AI activity.", right = {
                KitSwitch(state.autoMoodEnabled) { on -> onUpdateState { it.copy(autoMoodEnabled = on) } }
            })
            KitRow("Talk-only eye overlay", "Hides side panels during voice sessions.", right = {
                KitSwitch(state.talkOnlyMode) { on -> onUpdateState { it.copy(talkOnlyMode = on) } }
            })
            KitRow("Less motion", "Reduces continuous rotation for low-RAM or accessibility.", right = {
                KitSwitch(state.lessMotion) { on -> onUpdateState { it.copy(lessMotion = on) } }
            })
        }

        SettingsPage.History -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                KitBody("Persisted session & backend action log.", 14f, ItachiColors.MistFlat)
                if (state.historyEntries.isNotEmpty()) {
                    KitWordAction("Clear", color = ItachiColors.AmberFlat) {
                        onClearHistory()
                        onSay("History cleared.")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (state.historyEntries.isEmpty()) {
                KitBody("No actions logged yet.", 14f, ItachiColors.FaintFlat)
            } else {
                state.historyEntries.forEach { entry ->
                    KitRow(
                        title = entry.objective,
                        about = entry.timestamp,
                        right = {
                            Text(entry.phase, fontFamily = AnekFontFamily, fontSize = 13.sp, color = ItachiColors.MistFlat)
                        }
                    )
                }
            }
        }

        SettingsPage.Usage -> {
            var rev by remember { mutableIntStateOf(0) }
            val stats = remember(rev) { if (ToniBackend.isReady()) ToniBackend.ai.usageStats() else emptyList() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                KitBody("Measured requests, tokens, and latency.", 14f, ItachiColors.MistFlat)
                if (stats.isNotEmpty()) {
                    KitWordAction("Reset", color = ItachiColors.AmberFlat) {
                        ToniBackend.ai.clearUsage()
                        rev++
                        onSay("Usage counters cleared.")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (stats.isEmpty()) {
                KitBody("No AI requests recorded yet.", 14f, ItachiColors.FaintFlat)
            } else {
                stats.forEach { s ->
                    val summary = "${s.successes}/${s.requests} ok • ${s.tokensIn} in / ${s.tokensOut} out • avg ${s.avgLatencyMs} ms" +
                        if (s.lastError.isNotBlank()) "\nLast error: ${s.lastError}" else ""
                    KitRow(
                        title = s.providerId.uppercase(),
                        about = summary,
                        right = {
                            Text(
                                "${s.requests} req",
                                fontFamily = AnekFontFamily,
                                fontSize = 14.sp,
                                color = if (s.failures > 0 && s.successes == 0) ItachiColors.AmberFlat else ItachiColors.Good
                            )
                        }
                    )
                }
            }
        }

        SettingsPage.About -> {
            KitRow(
                title = "TONI Android Assistant",
                about = "Integrates judejulius/jarvis (GPL-3.0-only), fazakis/magicphone (MIT OR Apache-2.0), and msnilsen/openwakeword-android (Apache-2.0).",
                right = { Text("1.0.0", fontFamily = AnekFontFamily, fontSize = 15.sp, color = ItachiColors.MistFlat) }
            )
            KitRow("Security", "API keys encrypted in Android Keystore (AES-256-GCM). HTTPS/SSRF validation enforced on outbound requests.", null)
            KitRow("Local models", "Built-in llama.cpp (arm64-v8a) runs downloaded GGUF models directly in-app. ONNX Runtime (1.17.1) handles custom wake-word models.", null)
            KitRow("Voice", "Neural cloud TTS (Gemini / OpenAI) with automatic fallback to language-matched Android TTS.", null)
            KitRow("Third-party notices", "See THIRD_PARTY_NOTICES.md for exact repository commits and licenses.", null)
        }
    }
}
