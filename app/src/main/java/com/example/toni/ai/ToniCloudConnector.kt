package com.example.toni.ai

import com.example.toni.network.ToniDestinations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ProviderSpec(
    val id: String,
    val baseUrl: String,
    val defaultModel: String,
    val isAnthropicNative: Boolean = false
)

data class AiReplyResult(
    val text: String,
    val providerId: String,
    val model: String,
    val isLocal: Boolean,
    val tokensIn: Long = 0L,
    val tokensOut: Long = 0L,
    val latencyMs: Long = 0L
)

data class ConnectionCheckResult(
    val ok: Boolean,
    val latencyMs: Long,
    val summary: String,
    val models: List<String> = emptyList()
)

/**
 * Unified thin OkHttp AI connector supporting OpenAI, Google Gemini, Anthropic Claude,
 * OpenRouter, Groq, Together AI, and custom OpenAI-compatible endpoints (Ollama, LM Studio, llama.cpp).
 *
 * Why a thin adapter instead of copying the upstream Anthropic Java SDK:
 * avoids bundling large server SDK dependencies while speaking all 7 providers over
 * one audited OkHttp client with ToniDestinations HTTPS/SSRF validation and zero key logging.
 */
class ToniCloudConnector {

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .followRedirects(false)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    /**
     * Normalizes ANY custom gateway / OpenAI-compatible URL (e.g. strips trailing
     * `/chat/completions`, `/models`, or extra slashes so gateways just work).
     */
    fun normalizeOpenAiBaseUrl(raw: String): String {
        var cleaned = raw.trim().trimEnd('/')
        val suffixes = listOf("/chat/completions", "/models", "/completions")
        for (s in suffixes) {
            if (cleaned.endsWith(s, ignoreCase = true)) {
                cleaned = cleaned.dropLast(s.length).trimEnd('/')
            }
        }
        return cleaned
    }

    val specs: Map<String, ProviderSpec> = mapOf(
        "gemini" to ProviderSpec("gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
        "groq" to ProviderSpec("groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
        "cerebras" to ProviderSpec("cerebras", "https://api.cerebras.ai/v1", "llama-3.3-70b"),
        "openai" to ProviderSpec("openai", "https://api.openai.com/v1", "gpt-4.1-mini"),
        "anthropic" to ProviderSpec("anthropic", "https://api.anthropic.com/v1", "claude-sonnet-4-20250514", isAnthropicNative = true),
        "openrouter" to ProviderSpec("openrouter", "https://openrouter.ai/api/v1", "openrouter/auto"),
        "deepseek" to ProviderSpec("deepseek", "https://api.deepseek.com/v1", "deepseek-chat"),
        "mistral" to ProviderSpec("mistral", "https://api.mistral.ai/v1", "mistral-small-latest"),
        "xai" to ProviderSpec("xai", "https://api.x.ai/v1", "grok-3-mini"),
        "together" to ProviderSpec("together", "https://api.together.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct-Turbo"),
        "fireworks" to ProviderSpec("fireworks", "https://api.fireworks.ai/inference/v1", "accounts/fireworks/models/llama-v3p3-70b-instruct"),
        "sambanova" to ProviderSpec("sambanova", "https://api.sambanova.ai/v1", "Meta-Llama-3.3-70B-Instruct"),
        "perplexity" to ProviderSpec("perplexity", "https://api.perplexity.ai", "sonar")
    )

    suspend fun chat(
        providerId: String,
        apiKey: String,
        modelOverride: String,
        customBaseUrl: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        localOptIn: Boolean
    ): Result<AiReplyResult> = chatStream(
        providerId = providerId,
        apiKey = apiKey,
        modelOverride = modelOverride,
        customBaseUrl = customBaseUrl,
        systemPrompt = systemPrompt,
        history = history,
        userMessage = userMessage,
        localOptIn = localOptIn,
        onDelta = null
    )

    suspend fun chatStream(
        providerId: String,
        apiKey: String,
        modelOverride: String,
        customBaseUrl: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        localOptIn: Boolean,
        onDelta: ((String) -> Unit)? = null
    ): Result<AiReplyResult> = withContext(Dispatchers.IO) {
        runCatching {
            val isCustom = providerId == "custom"
            val spec = if (isCustom) {
                val cleaned = normalizeOpenAiBaseUrl(customBaseUrl)
                require(cleaned.isNotBlank()) { "Set a gateway or local OpenAI-compatible server URL first." }
                ProviderSpec("custom", cleaned, modelOverride.ifBlank { "local-model" })
            } else {
                specs[providerId] ?: error("Unsupported provider: $providerId")
            }

            val isLocal = isCustom && Endpoints.isLocal(spec.baseUrl)
            val validatedBase = ToniDestinations.url(spec.baseUrl, localOptIn = isLocal || localOptIn).toString().trimEnd('/')
            val host = Endpoints.host(validatedBase) ?: error("Invalid host")
            ToniDestinations.validateAddresses(host, localOptIn = isLocal || localOptIn)

            if (!isLocal && apiKey.isBlank()) {
                error("Add an API key for ${providerId.uppercase()} in Settings > AI.")
            }

            val model = modelOverride.trim().ifBlank { spec.defaultModel }
            val started = System.currentTimeMillis()
            val result = if (spec.isAnthropicNative) {
                callAnthropic(validatedBase, apiKey, model, systemPrompt, history, userMessage)
            } else if (onDelta != null) {
                callOpenAiCompatibleStream(validatedBase, apiKey, model, systemPrompt, history, userMessage, providerId, onDelta)
            } else {
                callOpenAiCompatible(validatedBase, apiKey, model, systemPrompt, history, userMessage, providerId)
            }
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
            result.copy(providerId = providerId, model = model, isLocal = isLocal, latencyMs = elapsed)
        }
    }

    private fun callOpenAiCompatibleStream(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        providerId: String,
        onDelta: (String) -> Unit
    ): AiReplyResult {
        val messages = JSONArray().put(
            JSONObject().put("role", "system").put("content", systemPrompt)
        )
        history.takeLast(2).forEach { (u, a) ->
            messages.put(JSONObject().put("role", "user").put("content", u))
            messages.put(JSONObject().put("role", "assistant").put("content", a))
        }
        messages.put(JSONObject().put("role", "user").put("content", userMessage))

        val bodyJson = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("max_tokens", 240)
            .put("temperature", 0.45)
            .put("stream", true)
            .toString()

        val reqBuilder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(bodyJson.toRequestBody(jsonMedia))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        if (providerId == "openrouter") {
            reqBuilder.header("X-Title", "TONI")
        }

        http.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} from ${providerId.uppercase()}.")
            }
            val contentType = resp.header("Content-Type").orEmpty()
            val body = resp.body ?: error("Empty response from provider.")
            if (!contentType.contains("event-stream", ignoreCase = true)) {
                val raw = body.string()
                val json = JSONObject(raw)
                val text = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim().orEmpty()
                if (text.isBlank()) error("Provider returned an empty message.")
                onDelta(text)
                return AiReplyResult(text = text, providerId = providerId, model = model, isLocal = false)
            }
            val accumulated = StringBuilder()
            val reader = body.byteStream().bufferedReader(Charsets.UTF_8)
            reader.useLines { lines ->
                for (line in lines) {
                    when (val ev = SseParser.parseLine(line)) {
                        is SseParser.Event.Text -> {
                            accumulated.append(ev.text)
                            onDelta(accumulated.toString())
                        }
                        SseParser.Event.Done -> break
                        SseParser.Event.Other -> Unit
                    }
                }
            }
            val finalStr = accumulated.toString().trim().ifBlank { error("Provider returned an empty stream.") }
            return AiReplyResult(text = finalStr, providerId = providerId, model = model, isLocal = false)
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        providerId: String
    ): AiReplyResult {
        val messages = JSONArray().put(
            JSONObject().put("role", "system").put("content", systemPrompt)
        )
        history.takeLast(2).forEach { (u, a) ->
            messages.put(JSONObject().put("role", "user").put("content", u))
            messages.put(JSONObject().put("role", "assistant").put("content", a))
        }
        messages.put(JSONObject().put("role", "user").put("content", userMessage))

        val bodyJson = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("max_tokens", 240)
            .put("temperature", 0.45)
            .put("stream", false)
            .toString()

        val reqBuilder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMedia))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        if (providerId == "openrouter") {
            reqBuilder.header("X-Title", "TONI")
        }

        http.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} from ${providerId.uppercase()}.")
            }
            val json = JSONObject(raw)
            val choices = json.optJSONArray("choices") ?: error("Malformed response from provider.")
            if (choices.length() == 0) error("Empty response from provider.")
            val text = choices.getJSONObject(0).getJSONObject("message").optString("content").trim()
                .ifBlank { error("Provider returned an empty message.") }
            val usage = json.optJSONObject("usage")
            return AiReplyResult(
                text = text,
                providerId = providerId,
                model = model,
                isLocal = false,
                tokensIn = usage?.optLong("prompt_tokens", 0L) ?: 0L,
                tokensOut = usage?.optLong("completion_tokens", 0L) ?: 0L
            )
        }
    }

    private fun callAnthropic(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String
    ): AiReplyResult {
        val messages = JSONArray()
        history.takeLast(2).forEach { (u, a) ->
            messages.put(JSONObject().put("role", "user").put("content", u))
            messages.put(JSONObject().put("role", "assistant").put("content", a))
        }
        messages.put(JSONObject().put("role", "user").put("content", userMessage))

        val bodyJson = JSONObject()
            .put("model", model)
            .put("max_tokens", 280)
            .put("system", systemPrompt)
            .put("messages", messages)
            .toString()

        val req = Request.Builder()
            .url("$baseUrl/messages")
            .header("Content-Type", "application/json")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(bodyJson.toRequestBody(jsonMedia))
            .build()

        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} from ANTHROPIC.")
            }
            val content = JSONObject(raw).optJSONArray("content") ?: error("Malformed Anthropic response.")
            val sb = StringBuilder()
            for (i in 0 until content.length()) {
                val block = content.getJSONObject(i)
                if (block.optString("type") == "text") {
                    sb.append(block.optString("text"))
                }
            }
            val text = sb.toString().trim().ifBlank { error("Anthropic returned an empty message.") }
            val usage = JSONObject(raw).optJSONObject("usage")
            return AiReplyResult(
                text = text,
                providerId = "anthropic",
                model = model,
                isLocal = false,
                tokensIn = usage?.optLong("input_tokens", 0L) ?: 0L,
                tokensOut = usage?.optLong("output_tokens", 0L) ?: 0L
            )
        }
    }

    suspend fun testConnection(
        providerId: String,
        apiKey: String,
        customBaseUrl: String,
        localOptIn: Boolean
    ): ConnectionCheckResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        runCatching {
            val isCustom = providerId == "custom"
            val spec = if (isCustom) {
                val cleaned = normalizeOpenAiBaseUrl(customBaseUrl)
                require(cleaned.isNotBlank()) { "Enter a gateway or local server URL first." }
                ProviderSpec("custom", cleaned, "local-model")
            } else {
                specs[providerId] ?: error("Unsupported provider: $providerId")
            }
            val isLocal = isCustom && Endpoints.isLocal(spec.baseUrl)
            val validated = ToniDestinations.url(spec.baseUrl, localOptIn = isLocal || localOptIn).toString().trimEnd('/')
            val host = Endpoints.host(validated) ?: error("Invalid host")
            ToniDestinations.validateAddresses(host, localOptIn = isLocal || localOptIn)

            if (!isLocal && apiKey.isBlank()) {
                return@runCatching ConnectionCheckResult(false, 0L, "No API key saved for ${providerId.uppercase()}.")
            }

            val reqBuilder = Request.Builder().url("$validated/models").get()
            if (spec.isAnthropicNative) {
                reqBuilder.header("x-api-key", apiKey)
                reqBuilder.header("anthropic-version", "2023-06-01")
            } else if (apiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $apiKey")
            }
            val probeClient = http.newBuilder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
            probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
                if (!resp.isSuccessful) {
                    return@runCatching ConnectionCheckResult(
                        ok = false,
                        latencyMs = elapsed,
                        summary = "HTTP ${resp.code} from ${providerId.uppercase()} (${elapsed} ms)."
                    )
                }
                val raw = resp.body?.string().orEmpty()
                val modelIds = parseOpenAiModelIds(raw)
                val detail = if (modelIds.isNotEmpty()) "${modelIds.size} models reachable" else "Endpoint responded"
                ConnectionCheckResult(true, elapsed, "Connected (${elapsed} ms) • $detail", modelIds)
            }
        }.getOrElse { err ->
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
            ConnectionCheckResult(false, elapsed, err.message ?: "Connection failed.")
        }
    }

    suspend fun fetchAvailableModels(
        providerId: String,
        apiKey: String,
        customBaseUrl: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val isCustom = providerId == "custom"
            val isLocal = isCustom && Endpoints.isLocal(customBaseUrl.trim())
            if (!isLocal && apiKey.isBlank()) {
                error("Enter or save an API key for ${providerId.uppercase()} first.")
            }
            val probeClient = http.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(18, TimeUnit.SECONDS)
                .build()

            if (providerId == "gemini") {
                val url = ToniDestinations.url(
                    "https://generativelanguage.googleapis.com/v1beta/models?pageSize=200",
                    localOptIn = false,
                    allowQuery = true
                )
                ToniDestinations.validateAddresses(url.host, localOptIn = false)
                val req = Request.Builder()
                    .url(url)
                    .header("x-goog-api-key", apiKey.trim())
                    .get()
                    .build()
                probeClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("HTTP ${resp.code} fetching Gemini models.")
                    val arr = JSONObject(raw).optJSONArray("models") ?: return@runCatching emptyList()
                    val ids = ArrayList<String>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val methods = obj.optJSONArray("supportedGenerationMethods")
                        val supportsChat = methods == null || (0 until methods.length()).any {
                            methods.optString(it) == "generateContent"
                        }
                        if (!supportsChat) continue
                        val name = obj.optString("name").removePrefix("models/").trim()
                        if (name.isNotBlank()) ids += name
                    }
                    return@runCatching ids.distinct().sorted()
                }
            }

            val spec = if (isCustom) {
                val cleaned = normalizeOpenAiBaseUrl(customBaseUrl)
                require(cleaned.isNotBlank()) { "Enter a gateway or local server URL first." }
                ProviderSpec("custom", cleaned, "local-model")
            } else {
                specs[providerId] ?: error("Unsupported provider: $providerId")
            }
            val validated = ToniDestinations.url(spec.baseUrl, localOptIn = isLocal).toString().trimEnd('/')
            val host = Endpoints.host(validated) ?: error("Invalid host")
            ToniDestinations.validateAddresses(host, localOptIn = isLocal)

            val reqBuilder = Request.Builder().url("$validated/models").get()
            if (spec.isAnthropicNative) {
                reqBuilder.header("x-api-key", apiKey.trim())
                reqBuilder.header("anthropic-version", "2023-06-01")
            } else if (apiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            if (providerId == "openrouter") {
                reqBuilder.header("X-Title", "TONI")
            }
            probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code} fetching ${providerId.uppercase()} models.")
                parseOpenAiModelIds(raw).distinct().sorted()
            }
        }
    }

    suspend fun testSpecificModel(
        providerId: String,
        apiKey: String,
        modelId: String,
        customBaseUrl: String
    ): ConnectionCheckResult = withContext(Dispatchers.IO) {
        val targetModel = modelId.trim()
        if (targetModel.isEmpty()) {
            return@withContext ConnectionCheckResult(false, 0L, "Select or enter a model ID first.")
        }
        val isLocal = providerId == "custom" && Endpoints.isLocal(customBaseUrl.trim())
        val res = chat(
            providerId = providerId,
            apiKey = apiKey.trim(),
            modelOverride = targetModel,
            customBaseUrl = customBaseUrl,
            systemPrompt = "You are a connectivity test. Reply with OK.",
            history = emptyList(),
            userMessage = "OK",
            localOptIn = isLocal
        )
        res.fold(
            onSuccess = { r ->
                ConnectionCheckResult(
                    ok = true,
                    latencyMs = r.latencyMs,
                    summary = "Model OK: ${r.model} (${r.latencyMs} ms) — \"${r.text.take(40)}\""
                )
            },
            onFailure = { err ->
                ConnectionCheckResult(
                    ok = false,
                    latencyMs = 0L,
                    summary = err.message ?: "Model test failed."
                )
            }
        )
    }

    private fun parseOpenAiModelIds(raw: String): List<String> =
        runCatching {
            val data = JSONObject(raw).optJSONArray("data") ?: return@runCatching emptyList()
            (0 until data.length()).mapNotNull { i ->
                data.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }
            }
        }.getOrDefault(emptyList())

    suspend fun probeLocalServer(baseUrl: String): ConnectionCheckResult = withContext(Dispatchers.IO) {
        val cleaned = baseUrl.trim().trimEnd('/')
        if (cleaned.isBlank()) {
            return@withContext ConnectionCheckResult(false, 0L, "Enter a local server URL (for example http://127.0.0.1:8080/v1).")
        }
        testConnection(providerId = "custom", apiKey = "", customBaseUrl = cleaned, localOptIn = Endpoints.isLocal(cleaned))
    }

    suspend fun checkLocalHealth(baseUrl: String): Boolean = probeLocalServer(baseUrl).ok
}
