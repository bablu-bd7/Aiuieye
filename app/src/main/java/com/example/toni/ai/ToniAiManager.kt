package com.example.toni.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.toni.data.ProviderUsageStats
import com.example.toni.data.ToniSettingsStore
import com.example.toni.persona.ConversationLanguage
import com.example.toni.persona.ToniPersona
import com.example.toni.security.ToniVault
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Coordinates cloud/local AI routing for TONI using RoutePolicy and CircuitBreaker
 * (from judejulius/jarvis), encrypted key storage via ToniVault (from fazakis/magicphone),
 * and ToniCloudConnector. Never logs API keys or prompts containing secrets.
 */
class ToniAiManager(
    private val context: Context,
    private val vault: ToniVault,
    private val localRuntime: ToniLocalRuntimeManager,
    private val settingsStore: ToniSettingsStore,
    private val localLlm: ToniLocalLlmEngine
) {
    private val connector = ToniCloudConnector()
    private val breaker = CircuitBreaker()
    private val conversationHistory = CopyOnWriteArrayList<Pair<String, String>>()

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun saveApiKey(providerId: String, key: String) {
        val slot = keyVaultSlot(providerId)
        val trimmed = key.trim()
        if (trimmed.isEmpty()) vault.delete(slot) else vault.write(slot, trimmed)
    }

    fun hasApiKey(providerId: String): Boolean = vault.exists(keyVaultSlot(providerId))

    fun saveModelOverride(providerId: String, model: String) {
        val slot = modelVaultSlot(providerId)
        val trimmed = model.trim()
        if (trimmed.isEmpty()) vault.delete(slot) else vault.write(slot, trimmed)
    }

    fun getModelOverride(providerId: String): String =
        runCatching { vault.read(modelVaultSlot(providerId)).orEmpty() }.getOrDefault("")

    fun clearHistory() {
        conversationHistory.clear()
    }

    fun usageStats(): List<ProviderUsageStats> = settingsStore.loadUsage()

    fun clearUsage() = settingsStore.clearUsage()

    fun readApiKey(providerId: String): String =
        runCatching { vault.read(keyVaultSlot(providerId)).orEmpty() }.getOrDefault("")

    suspend fun fetchLiveModels(
        providerId: String,
        draftApiKey: String,
        customBaseUrl: String
    ): Result<List<String>> {
        val key = draftApiKey.trim().ifBlank { readApiKey(providerId) }
        return connector.fetchAvailableModels(providerId, key, customBaseUrl)
    }

    suspend fun testModel(
        providerId: String,
        draftApiKey: String,
        modelId: String,
        customBaseUrl: String
    ): ConnectionCheckResult {
        val key = draftApiKey.trim().ifBlank { readApiKey(providerId) }
        return connector.testSpecificModel(providerId, key, modelId, customBaseUrl)
    }

    suspend fun testProviderConnection(
        providerId: String,
        customBaseUrl: String
    ): ConnectionCheckResult {
        val isLocal = providerId == "custom" && Endpoints.isLocal(customBaseUrl)
        val key = readApiKey(providerId)
        return connector.testConnection(
            providerId = providerId,
            apiKey = key,
            customBaseUrl = customBaseUrl,
            localOptIn = isLocal
        )
    }

    suspend fun probeLocalServer(baseUrl: String): ConnectionCheckResult =
        connector.probeLocalServer(baseUrl)

    suspend fun askToni(
        userMessage: String,
        preferredProviderId: String,
        onlineAiEnabled: Boolean,
        offlineAiEnabled: Boolean,
        allowPrivateToCloud: Boolean,
        customServerUrl: String,
        userName: String,
        userRole: String,
        humourEnabled: Boolean,
        preferredLanguage: String = ConversationLanguage.HINGLISH.code,
        onStreamDelta: ((String) -> Unit)? = null
    ): Result<AiReplyResult> {
        val online = isOnline()
        val candidates = ArrayList<Candidate>()
        if (onlineAiEnabled && preferredProviderId != "custom" && hasApiKey(preferredProviderId)) {
            candidates += Candidate(preferredProviderId, local = false)
        }
        if (offlineAiEnabled && localLlm.isLoaded()) {
            candidates += Candidate("on_device", local = true)
        }
        val localUrl = customServerUrl.trim()
        if (offlineAiEnabled && localUrl.isNotBlank() && Endpoints.isLocal(localUrl)) {
            candidates += Candidate("custom", local = true)
        } else if (onlineAiEnabled && preferredProviderId == "custom" && localUrl.isNotBlank()) {
            candidates += Candidate("custom", local = Endpoints.isLocal(localUrl))
        }

        if (candidates.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    "TONI needs either a cloud API key (Settings > AI) or a downloaded GGUF model loaded in Settings > Offline."
                )
            )
        }

        val mode = when {
            offlineAiEnabled && !onlineAiEnabled -> AiMode.OFFLINE
            onlineAiEnabled && !offlineAiEnabled -> AiMode.ONLINE
            else -> AiMode.AUTO
        }
        val ordered = RoutePolicy.order(
            candidates = candidates,
            mode = mode,
            online = online,
            kind = TaskKind.CHAT,
            text = userMessage,
            privacyLocalOnly = !allowPrivateToCloud && looksPrivate(userMessage),
            breaker = breaker
        )

        val baseSystemPrompt = ToniPersona.systemPrompt(
            userName = userName,
            userRole = userRole,
            humour = humourEnabled,
            language = ConversationLanguage.fromCode(preferredLanguage)
        )
        val memoryCtx = runCatching {
            com.jarvis.assistant.JarvisApp.instance.memoryManager.getSystemPromptContext()
        }.getOrDefault("")
        val fullCloudPrompt = buildString {
            append(baseSystemPrompt)
            append("\n\n")
            if (com.example.toni.ToniBackend.isReady()) {
                append(com.example.toni.ToniBackend.actions.automationToolPrompt(compact = false))
            }
            if (memoryCtx.isNotBlank()) {
                append("\n\n[USER MEMORY]:\n").append(memoryCtx)
            }
        }
        val compactLocalPrompt = buildString {
            append("You are TONI, a fast, helpful voice assistant.")
            if (userName.isNotBlank()) append(" Address the user as ").append(userName).append('.')
            append(' ').append(ConversationLanguage.fromCode(preferredLanguage).promptRule)
            if (com.example.toni.ToniBackend.isReady()) {
                append('\n').append(com.example.toni.ToniBackend.actions.automationToolPrompt(compact = true))
            }
            if (memoryCtx.isNotBlank()) {
                append("\nMemory:\n").append(memoryCtx.take(240))
            }
        }

        var lastError: Throwable? = null
        for (candidate in ordered) {
            val res = if (candidate.id == "on_device") {
                localLlm.generate(
                    systemPrompt = compactLocalPrompt,
                    history = conversationHistory.toList(),
                    userMessage = userMessage
                )
            } else {
                if (candidate.local && !connector.checkLocalHealth(localUrl)) {
                    breaker.failure(candidate.id)
                    lastError = IllegalStateException("Local model server is unreachable at $localUrl.")
                    continue
                }
                val apiKey = readApiKey(candidate.id)
                val model = getModelOverride(candidate.id)
                connector.chatStream(
                    providerId = candidate.id,
                    apiKey = apiKey,
                    modelOverride = model,
                    customBaseUrl = localUrl,
                    systemPrompt = fullCloudPrompt,
                    history = conversationHistory.toList(),
                    userMessage = userMessage,
                    localOptIn = candidate.local,
                    onDelta = onStreamDelta
                )
            }
            if (res.isSuccess) {
                breaker.success(candidate.id)
                val reply = res.getOrThrow()
                settingsStore.recordUsage(
                    providerId = candidate.id,
                    success = true,
                    tokensIn = reply.tokensIn,
                    tokensOut = reply.tokensOut,
                    latencyMs = reply.latencyMs
                )
                conversationHistory.add(userMessage to reply.text)
                while (conversationHistory.size > 12) conversationHistory.removeAt(0)
                return res
            } else {
                breaker.failure(candidate.id)
                lastError = res.exceptionOrNull()
                settingsStore.recordUsage(
                    providerId = candidate.id,
                    success = false,
                    tokensIn = 0L,
                    tokensOut = 0L,
                    latencyMs = 0L,
                    error = lastError?.message.orEmpty()
                )
            }
        }
        return Result.failure(lastError ?: IllegalStateException("All configured AI providers failed."))
    }

    private fun looksPrivate(text: String): Boolean {
        val lower = text.lowercase()
        return listOf("password", "otp", "pin ", "bank", "card number", "private note").any { it in lower }
    }

    private fun keyVaultSlot(providerId: String): String =
        "api_key_${providerId.lowercase().replace(Regex("[^a-z0-9_-]"), "_")}"

    private fun modelVaultSlot(providerId: String): String =
        "model_${providerId.lowercase().replace(Regex("[^a-z0-9_-]"), "_")}"
}
