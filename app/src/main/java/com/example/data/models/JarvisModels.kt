package com.example.data.models

import com.example.ui.theme.TypographyPreset

enum class AppRoute {
    Cockpit,
    Settings,
    Companion
}

enum class OculusState(val label: String) {
    Ambient("Standby"),
    Listening("Listening"),
    Thinking("Thinking"),
    Speaking("Speaking")
}

/**
 * MIT-licensed eye patterns from ITACHI:
 * - OriginalLattice: 3D golden 12-point lattice from src/Itachi.Spatial/Fx.hlsl (lattice)
 * - ApertureIris: 3D 9-blade mechanical iris from src/Itachi.Shell/Render/Aperture.hlsl & cloud/app/icon.svg
 */
enum class EyeKind(val label: String) {
    OriginalLattice("Original (3D orb)"),
    ApertureIris("Aperture (3D iris)")
}

enum class FocusTheme(val label: String) {
    Standard("Standard (Cyan)"),
    Crimson("Crimson (3D)"),
    DeepGold("Deep focus (Gold 3D)")
}

enum class ActiveScene(val id: String, val title: String) {
    Today("today", "Today"),
    Knowledge("knowledge", "Knowledge"),
    Guide("guide", "Explainer"),
    Steps("steps", "Task"),
    Research("research", "Research"),
    System("system", "System"),
    Answer("answer", "Answer"),
    Approval("approval", "Approval"),
    Review("review", "Controls")
}

enum class SettingsPage(val title: String) {
    AI("AI"),
    Offline("Offline"),
    Voice("Voice"),
    Permissions("Permissions"),
    Connections("Connections"),
    Start("Setup"),
    You("You"),
    Memory("Memory"),
    Day("Day"),
    Behaviour("Behaviour"),
    History("History"),
    Usage("Usage"),
    About("About")
}

data class AgendaItem(
    val title: String,
    val whenLabel: String? = null,
    val note: String? = null,
    val tone: String = "normal"
)

data class TimelineMark(
    val label: String,
    val startHour: Float,
    val endHour: Float?,
    val tone: String = "normal"
)

data class FactItem(val label: String, val value: String)

data class KnowledgeData(
    val title: String,
    val subtitle: String,
    val facts: List<FactItem>,
    val source: String,
    val credit: String
)

data class GuideCard(val label: String, val text: String)

data class GuideTab(val name: String, val cards: List<GuideCard>)

data class GuideData(
    val title: String,
    val subtitle: String,
    val tabs: List<GuideTab>,
    val source: String
)

data class ResearchSource(
    val name: String,
    val says: String,
    val holds: Boolean
)

data class ResearchData(
    val question: String,
    val finding: String,
    val sources: List<ResearchSource>
)

data class DriveReading(val letter: String, val usedGb: Double, val totalGb: Double) {
    val full: Float get() = if (totalGb <= 0.0) 0f else (usedGb / totalGb).toFloat().coerceIn(0f, 1f)
    val freeGb: Double get() = (totalGb - usedGb).coerceAtLeast(0.0)
}

data class AccountLink(val id: String, val name: String, val state: String) {
    val isConnected: Boolean get() = state in setOf("ready", "connected", "ok")
}

data class SystemReadings(
    val hasTelemetry: Boolean = false,
    val cpu: Float = 0f,
    val ram: Float = 0f,
    val gpu: Float = 0f,
    val gpuTempC: Int = 0,
    val downMbps: Double = 0.0,
    val upMbps: Double = 0.0,
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val cores: List<Float> = emptyList(),
    val coreHistory: List<List<Float>> = emptyList(),
    val drives: List<DriveReading> = emptyList()
)

data class ProviderOption(
    val id: String,
    val name: String,
    val cost: String,
    val modelPlaceholder: String,
    val keySaved: Boolean = false
)

data class MemoryEntry(
    val id: String,
    val entity: String,
    val key: String,
    val value: String,
    val certainty: String,
    val source: String
)

data class HistoryEntry(
    val id: String,
    val objective: String,
    val phase: String,
    val timestamp: String
)

data class UsageEntry(
    val provider: String,
    val requests: Int,
    val unitsIn: Int,
    val unitsOut: Int
)

data class CompanionTask(
    val id: String,
    val title: String,
    val due: String,
    val isLate: Boolean = false,
    val isNote: Boolean = false,
    val done: Boolean = false
)

data class JarvisUiState(
    val hudOpen: Boolean = true,
    val bootActive: Boolean = true,
    val bootProgress: Float = 0f,
    val oculusState: OculusState = OculusState.Ambient,
    val focusTheme: FocusTheme = FocusTheme.Standard,
    val talkOnlyMode: Boolean = false,
    val autoMoodEnabled: Boolean = false,
    val deepProgress: Float = 0f,
    val eyeKind: EyeKind = EyeKind.OriginalLattice,
    val typographyPreset: TypographyPreset = TypographyPreset.Futuristic,
    val lessMotion: Boolean = false,
    val dimVisor: Boolean = true,
    val muted: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val micOpen: Boolean = false,
    val typingOpen: Boolean = false,
    val typedText: String = "",
    val captionHeard: String = "",
    val captionSaid: String = "",
    val captionStep: String = "",
    val activeScene: ActiveScene? = null,
    val guideTabIndex: Int = 0,
    val guideCardIndex: Int = 0,
    val taskStepIndex: Int = 0,
    val taskState: String = "idle",
    val approvalMessage: String = "",
    val approvalDetail: String = "",
    val answerTitle: String = "",
    val answerBody: String = "",
    val lastSoundPreview: String = "",
    val agendaItems: List<AgendaItem> = emptyList(),
    val timelineMarks: List<TimelineMark> = emptyList(),
    val knowledgeData: KnowledgeData? = null,
    val researchData: ResearchData? = null,
    val guideData: GuideData? = null,
    val taskTitle: String = "",
    val taskSteps: List<String> = emptyList(),
    val readings: SystemReadings = SystemReadings(),
    val accounts: List<AccountLink> = emptyList(),
    val voiceLevels: List<Float> = List(56) { 0.04f },
    val settingsPage: SettingsPage = SettingsPage.AI,
    // Settings preferences (persisted in ToniSettingsStore; API keys live only in Android Keystore)
    val addressUserAs: String = "",
    val userRole: String = "",
    val humourEnabled: Boolean = false,
    val preferredProviderId: String = "gemini",
    val onlineAiEnabled: Boolean = false,
    val allowPrivateToCloud: Boolean = false,
    val customServerUrl: String = "",
    val offlineAiEnabled: Boolean = false,
    val pcMode: String = "eco",
    val headphonesMode: Boolean = false,
    val voiceService: String = "local",
    val preferredLanguage: String = "hi-en",
    val localVoiceName: String = "",
    val voiceSpeed: String = "0.98",
    val silenceWaitSec: String = "1.8",
    val autonomyMode: String = "balanced",
    val workStart: String = "09:00",
    val homeFrom: String = "18:00",
    val disciplineMode: String = "contextual",
    val startupSequence: String = "full",
    val searchFolders: String = "",
    val memorySearch: String = "",
    val memoryEntries: List<MemoryEntry> = emptyList(),
    val historyEntries: List<HistoryEntry> = emptyList(),
    val companionTasks: List<CompanionTask> = emptyList()
) {
    val deepFocus: Boolean get() = focusTheme != FocusTheme.Standard
    val isCrimson: Boolean get() = focusTheme == FocusTheme.Crimson
}
