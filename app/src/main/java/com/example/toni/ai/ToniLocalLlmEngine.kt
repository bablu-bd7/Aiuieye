package com.example.toni.ai

import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class LocalLlmStatus(
    val loadedModelName: String? = null,
    val loading: Boolean = false,
    val lastTokensPerSec: Float = 0f,
    val lastError: String = ""
)

/**
 * Direct in-app GGUF inference engine powered by prebuilt llama.cpp (dev.ffmpegkit-maintained:llama-android).
 * Runs downloaded .gguf models completely offline on 64-bit ARM64 devices with zero external apps or servers.
 */
class ToniLocalLlmEngine(private val localRuntime: ToniLocalRuntimeManager) {
    private val mutex = Mutex()
    private var activeModel: LlamaModel? = null
    private var activeFileName: String? = null

    private val _status = MutableStateFlow(LocalLlmStatus())
    val status: StateFlow<LocalLlmStatus> = _status.asStateFlow()

    fun isLoaded(): Boolean = activeModel?.isLoaded == true

    fun loadedModelName(): String? = if (isLoaded()) activeFileName else null

    suspend fun loadModel(file: File): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                require(file.isFile && file.length() > 1024L) { "Model file is missing or incomplete." }
                require(file.name.endsWith(".gguf", ignoreCase = true)) { "Only .gguf models can be loaded directly." }
                require(ToniModelDownloader.hasGgufMagic(file)) { "Invalid or corrupted GGUF file. Delete and re-download it." }
                val caps = localRuntime.inspectDevice()
                val contextSize = when {
                    caps.totalRamMb <= 2048L -> 768
                    caps.totalRamMb <= 5120L -> 1024
                    else -> 1536
                }
                val threads = caps.recommendedThreads.coerceIn(2, 6)

                _status.value = LocalLlmStatus(loading = true)
                releaseInternal()

                val config = LlamaConfig(
                    contextSize = contextSize,
                    threads = threads,
                    gpuLayers = 0,
                    temperature = 0.55f,
                    topP = 0.9f,
                    topK = 32,
                    seed = 42
                )
                val loaded = Llama.loadModel(file.absolutePath, config)
                activeModel = loaded
                activeFileName = file.name
                _status.value = LocalLlmStatus(loadedModelName = file.name)
                "Loaded ${file.name} directly in TONI ($threads threads, ctx $contextSize)."
            }.onFailure { err ->
                _status.value = LocalLlmStatus(lastError = err.message ?: "Failed to load model.")
            }
        }
    }

    suspend fun generate(
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        maxTokens: Int = 80
    ): Result<AiReplyResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val model = activeModel ?: error("No local GGUF model loaded. Tap \"Load & Use\" in Settings > Offline.")
                if (!model.isLoaded) error("Local model was released. Load it again in Settings > Offline.")
                val prompt = buildString {
                    history.takeLast(2).forEach { (u, a) ->
                        append("User: ").append(u.trim()).append('\n')
                        append("TONI: ").append(a.trim()).append('\n')
                    }
                    append("User: ").append(userMessage.trim()).append('\n')
                    append("TONI:")
                }
                val result = Llama.complete(
                    model = model,
                    prompt = prompt,
                    systemPrompt = systemPrompt,
                    maxTokens = maxTokens
                )
                val cleanText = result.text.trim().ifBlank { error("Local model returned an empty reply.") }
                _status.value = _status.value.copy(
                    lastTokensPerSec = result.tokensPerSecond,
                    lastError = ""
                )
                AiReplyResult(
                    text = cleanText,
                    providerId = "on_device",
                    model = activeFileName ?: "local-gguf",
                    isLocal = true,
                    tokensIn = (prompt.length / 4).toLong(),
                    tokensOut = result.tokensGenerated.toLong(),
                    latencyMs = (result.promptEvalTimeMs + result.generateTimeMs).coerceAtLeast(0L)
                )
            }
        }
    }

    suspend fun unload() = withContext(Dispatchers.IO) {
        mutex.withLock {
            releaseInternal()
            _status.value = LocalLlmStatus()
        }
    }

    private fun releaseInternal() {
        val old = activeModel
        activeModel = null
        activeFileName = null
        if (old != null && old.isLoaded) {
            runCatching { Llama.releaseModel(old) }
        }
    }
}
