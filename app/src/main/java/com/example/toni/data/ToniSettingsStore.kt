package com.example.toni.data

import android.content.Context
import com.example.data.models.EyeKind
import com.example.data.models.FocusTheme
import com.example.data.models.HistoryEntry
import com.example.data.models.JarvisUiState
import com.example.data.models.MemoryEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ProviderUsageStats(
    val providerId: String,
    val requests: Int,
    val successes: Int,
    val failures: Int,
    val tokensIn: Long,
    val tokensOut: Long,
    val totalLatencyMs: Long,
    val lastError: String = ""
) {
    val avgLatencyMs: Long get() = if (successes > 0) totalLatencyMs / successes else 0L
}

/**
 * Persists non-secret TONI settings, memory entries, session history, and real provider usage.
 * API keys are NEVER stored here; they live exclusively in ToniVault (Android Keystore AES-256-GCM).
 */
class ToniSettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("toni_settings", Context.MODE_PRIVATE)
    private val memoryFile = File(context.filesDir, "toni_memory.json")
    private val historyFile = File(context.filesDir, "toni_history.json")
    private val usageFile = File(context.filesDir, "toni_usage.json")
    private val lock = Any()

    fun applyTo(base: JarvisUiState): JarvisUiState {
        val eye = if (prefs.getString("eye_kind", base.eyeKind.name) == EyeKind.ApertureIris.name) {
            EyeKind.ApertureIris
        } else EyeKind.OriginalLattice
        val theme = runCatching {
            FocusTheme.valueOf(prefs.getString("focus_theme", base.focusTheme.name).orEmpty())
        }.getOrDefault(base.focusTheme)
        return base.copy(
            addressUserAs = prefs.getString("address_user_as", base.addressUserAs).orEmpty(),
            userRole = prefs.getString("user_role", base.userRole).orEmpty(),
            humourEnabled = prefs.getBoolean("humour_enabled", base.humourEnabled),
            searchFolders = prefs.getString("search_folders", base.searchFolders).orEmpty(),
            preferredProviderId = prefs.getString("preferred_provider_id", base.preferredProviderId).orEmpty().ifBlank { "gemini" },
            onlineAiEnabled = prefs.getBoolean("online_ai_enabled", base.onlineAiEnabled),
            allowPrivateToCloud = prefs.getBoolean("allow_private_to_cloud", base.allowPrivateToCloud),
            customServerUrl = prefs.getString("custom_server_url", base.customServerUrl).orEmpty(),
            offlineAiEnabled = prefs.getBoolean("offline_ai_enabled", base.offlineAiEnabled),
            pcMode = prefs.getString("pc_mode", base.pcMode).orEmpty().ifBlank { "eco" },
            headphonesMode = prefs.getBoolean("headphones_mode", base.headphonesMode),
            voiceService = prefs.getString("voice_service", base.voiceService).orEmpty().ifBlank { "local" },
            preferredLanguage = prefs.getString("preferred_language", base.preferredLanguage).orEmpty().ifBlank { "hi-en" },
            localVoiceName = prefs.getString("local_voice_name", base.localVoiceName).orEmpty(),
            voiceSpeed = prefs.getString("voice_speed", base.voiceSpeed).orEmpty().ifBlank { "0.98" },
            silenceWaitSec = prefs.getString("silence_wait_sec", base.silenceWaitSec).orEmpty().ifBlank { "1.8" },
            autonomyMode = prefs.getString("autonomy_mode", base.autonomyMode).orEmpty().ifBlank { "balanced" },
            workStart = prefs.getString("work_start", base.workStart).orEmpty().ifBlank { "09:00" },
            homeFrom = prefs.getString("home_from", base.homeFrom).orEmpty().ifBlank { "18:00" },
            disciplineMode = prefs.getString("discipline_mode", base.disciplineMode).orEmpty().ifBlank { "contextual" },
            startupSequence = prefs.getString("startup_sequence", base.startupSequence).orEmpty().ifBlank { "full" },
            eyeKind = eye,
            focusTheme = theme,
            talkOnlyMode = prefs.getBoolean("talk_only_mode", base.talkOnlyMode),
            lessMotion = prefs.getBoolean("less_motion", base.lessMotion),
            autoMoodEnabled = prefs.getBoolean("auto_mood_enabled", base.autoMoodEnabled),
            wakeWordEnabled = prefs.getBoolean("wake_word_enabled", base.wakeWordEnabled),
            memoryEntries = loadMemory(),
            historyEntries = loadHistory()
        )
    }

    fun savePreferences(state: JarvisUiState) {
        prefs.edit()
            .putString("address_user_as", state.addressUserAs)
            .putString("user_role", state.userRole)
            .putBoolean("humour_enabled", state.humourEnabled)
            .putString("search_folders", state.searchFolders)
            .putString("preferred_provider_id", state.preferredProviderId)
            .putBoolean("online_ai_enabled", state.onlineAiEnabled)
            .putBoolean("allow_private_to_cloud", state.allowPrivateToCloud)
            .putString("custom_server_url", state.customServerUrl)
            .putBoolean("offline_ai_enabled", state.offlineAiEnabled)
            .putString("pc_mode", state.pcMode)
            .putBoolean("headphones_mode", state.headphonesMode)
            .putString("voice_service", state.voiceService)
            .putString("preferred_language", state.preferredLanguage)
            .putString("local_voice_name", state.localVoiceName)
            .putString("voice_speed", state.voiceSpeed)
            .putString("silence_wait_sec", state.silenceWaitSec)
            .putString("autonomy_mode", state.autonomyMode)
            .putString("work_start", state.workStart)
            .putString("home_from", state.homeFrom)
            .putString("discipline_mode", state.disciplineMode)
            .putString("startup_sequence", state.startupSequence)
            .putString("eye_kind", state.eyeKind.name)
            .putString("focus_theme", state.focusTheme.name)
            .putBoolean("talk_only_mode", state.talkOnlyMode)
            .putBoolean("less_motion", state.lessMotion)
            .putBoolean("auto_mood_enabled", state.autoMoodEnabled)
            .putBoolean("wake_word_enabled", state.wakeWordEnabled)
            .apply()
    }

    fun getActiveLocalModel(): String = prefs.getString("active_local_model", "").orEmpty()
    fun setActiveLocalModel(fileName: String) {
        prefs.edit().putString("active_local_model", fileName).apply()
    }

    fun getVoiceEngine(): String = prefs.getString("voice_engine", "auto").orEmpty().ifBlank { "auto" }
    fun setVoiceEngine(mode: String) {
        prefs.edit().putString("voice_engine", mode).apply()
    }

    fun getCloudVoiceName(): String = prefs.getString("cloud_voice_name", "Kore").orEmpty().ifBlank { "Kore" }
    fun setCloudVoiceName(name: String) {
        prefs.edit().putString("cloud_voice_name", name).apply()
    }

    fun loadMemory(): List<MemoryEntry> = synchronized(lock) {
        runCatching {
            if (!memoryFile.exists()) return emptyList()
            val arr = JSONArray(memoryFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                MemoryEntry(
                    id = o.optString("id"),
                    entity = o.optString("entity", "User"),
                    key = o.optString("key"),
                    value = o.optString("value"),
                    certainty = o.optString("certainty", "Saved"),
                    source = o.optString("source", "Settings")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveMemory(entries: List<MemoryEntry>) = synchronized(lock) {
        val arr = JSONArray()
        entries.take(200).forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("entity", m.entity)
                    .put("key", m.key)
                    .put("value", m.value)
                    .put("certainty", m.certainty)
                    .put("source", m.source)
            )
        }
        atomicWrite(memoryFile, arr.toString())
    }

    fun loadHistory(): List<HistoryEntry> = synchronized(lock) {
        runCatching {
            if (!historyFile.exists()) return emptyList()
            val arr = JSONArray(historyFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryEntry(
                    id = o.optString("id"),
                    objective = o.optString("objective"),
                    phase = o.optString("phase", "backend"),
                    timestamp = o.optString("timestamp")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(entries: List<HistoryEntry>) = synchronized(lock) {
        val arr = JSONArray()
        entries.take(100).forEach { h ->
            arr.put(
                JSONObject()
                    .put("id", h.id)
                    .put("objective", h.objective)
                    .put("phase", h.phase)
                    .put("timestamp", h.timestamp)
            )
        }
        atomicWrite(historyFile, arr.toString())
    }

    fun loadUsage(): List<ProviderUsageStats> = synchronized(lock) {
        runCatching {
            if (!usageFile.exists()) return emptyList()
            val root = JSONObject(usageFile.readText())
            root.keys().asSequence().map { k ->
                val o = root.getJSONObject(k)
                ProviderUsageStats(
                    providerId = k,
                    requests = o.optInt("requests", 0),
                    successes = o.optInt("successes", 0),
                    failures = o.optInt("failures", 0),
                    tokensIn = o.optLong("tokensIn", 0L),
                    tokensOut = o.optLong("tokensOut", 0L),
                    totalLatencyMs = o.optLong("totalLatencyMs", 0L),
                    lastError = o.optString("lastError", "")
                )
            }.sortedByDescending { it.requests }.toList()
        }.getOrDefault(emptyList())
    }

    fun recordUsage(
        providerId: String,
        success: Boolean,
        tokensIn: Long,
        tokensOut: Long,
        latencyMs: Long,
        error: String = ""
    ) = synchronized(lock) {
        val root = runCatching {
            if (usageFile.exists()) JSONObject(usageFile.readText()) else JSONObject()
        }.getOrDefault(JSONObject())
        val prev = root.optJSONObject(providerId) ?: JSONObject()
        val updated = JSONObject()
            .put("requests", prev.optInt("requests", 0) + 1)
            .put("successes", prev.optInt("successes", 0) + if (success) 1 else 0)
            .put("failures", prev.optInt("failures", 0) + if (success) 0 else 1)
            .put("tokensIn", prev.optLong("tokensIn", 0L) + tokensIn.coerceAtLeast(0L))
            .put("tokensOut", prev.optLong("tokensOut", 0L) + tokensOut.coerceAtLeast(0L))
            .put("totalLatencyMs", prev.optLong("totalLatencyMs", 0L) + if (success) latencyMs.coerceAtLeast(0L) else 0L)
            .put("lastError", if (success) "" else error.take(140))
        root.put(providerId, updated)
        atomicWrite(usageFile, root.toString())
    }

    fun clearUsage() = synchronized(lock) {
        if (usageFile.exists()) usageFile.delete()
    }

    private fun atomicWrite(target: File, content: String) {
        runCatching {
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(content)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                target.writeText(content)
                tmp.delete()
            }
        }
    }
}
