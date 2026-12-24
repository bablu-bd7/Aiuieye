package com.example.toni.ai

import com.example.toni.network.ToniDestinations
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DownloadableModel(
    val id: String,
    val name: String,
    val fileName: String,
    val kind: String,
    val category: String,
    val exactBytes: Long,
    val sizeLabel: String,
    val minRamMb: Long,
    val url: String,
    val notes: String
) {
    val approxSizeMb: Long get() = (exactBytes / (1024L * 1024L)).coerceAtLeast(1L)
}

enum class DownloadStatus {
    Downloading,
    Completed,
    Cancelled,
    Failed
}

data class ModelDownloadState(
    val modelId: String,
    val fileName: String,
    val status: DownloadStatus,
    val bytesRead: Long = 0L,
    val totalBytes: Long = -1L,
    val message: String = ""
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Downloads verified public .gguf or .onnx models directly into app-private filesDir/models/
 * over validated HTTPS (allows signed Hugging Face XetHub/CDN query strings while blocking
 * embedded credentials, fragments, HTTP downgrades, and private/loopback SSRF targets).
 * All 21 catalog URLs and byte sizes verified via live HTTP/2 200 Content-Length on 2026-12-24.
 */
class ToniModelDownloader(private val localRuntime: ToniLocalRuntimeManager) {

    val categories: List<String> = listOf("All", "Fast", "Chat", "Coding", "Reasoning")

    val catalog: List<DownloadableModel> = listOf(
        DownloadableModel(
            id = "smollm2-135m-q4",
            name = "SmolLM2 135M Instruct (Q4_K_M)",
            fileName = "SmolLM2-135M-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Ultra-tiny",
            category = "Fast",
            exactBytes = 105_454_432L,
            sizeLabel = "105 MB",
            minRamMb = 768L,
            url = "https://huggingface.co/bartowski/SmolLM2-135M-Instruct-GGUF/resolve/main/SmolLM2-135M-Instruct-Q4_K_M.gguf",
            notes = "Smallest & fastest. Great for very low-RAM phones."
        ),
        DownloadableModel(
            id = "smollm2-360m-q4",
            name = "SmolLM2 360M Instruct (Q4_K_M)",
            fileName = "SmolLM2-360M-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Tiny",
            category = "Fast",
            exactBytes = 270_590_880L,
            sizeLabel = "271 MB",
            minRamMb = 1024L,
            url = "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q4_K_M.gguf",
            notes = "Very fast light chat directly inside TONI."
        ),
        DownloadableModel(
            id = "qwen3-0.6b-q4",
            name = "Qwen3 0.6B (Q4_K_M)",
            fileName = "Qwen3-0.6B-Q4_K_M.gguf",
            kind = "GGUF • Modern tiny",
            category = "Fast",
            exactBytes = 396_705_472L,
            sizeLabel = "397 MB",
            minRamMb = 1280L,
            url = "https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf",
            notes = "Next-gen compact multilingual model, very snappy on phone CPUs."
        ),
        DownloadableModel(
            id = "qwen2.5-0.5b-q4",
            name = "Qwen2.5 0.5B Instruct (Q4_K_M)",
            fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            kind = "GGUF • Small",
            category = "Fast",
            exactBytes = 491_400_032L,
            sizeLabel = "491 MB",
            minRamMb = 1536L,
            url = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
            notes = "Fast Hindi & English assistant directly in-app."
        ),
        DownloadableModel(
            id = "qwen3-0.6b-q8",
            name = "Qwen3 0.6B (Q8_0)",
            fileName = "Qwen3-0.6B-Q8_0.gguf",
            kind = "GGUF • High-precision tiny",
            category = "Chat",
            exactBytes = 639_446_688L,
            sizeLabel = "639 MB",
            minRamMb = 1792L,
            url = "https://huggingface.co/Qwen/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q8_0.gguf",
            notes = "Higher-precision 8-bit quantization of Qwen3 0.6B."
        ),
        DownloadableModel(
            id = "tinyllama-1.1b-q4",
            name = "TinyLlama 1.1B Chat v1.0 (Q4_K_M)",
            fileName = "tinyllama-1.1b-chat-v1.0.Q4_K_M.gguf",
            kind = "GGUF • Classic small",
            category = "Fast",
            exactBytes = 668_788_096L,
            sizeLabel = "669 MB",
            minRamMb = 2048L,
            url = "https://huggingface.co/TheBloke/TinyLlama-1.1B-Chat-v1.0-GGUF/resolve/main/tinyllama-1.1b-chat-v1.0.Q4_K_M.gguf",
            notes = "Lightweight English chat with low latency."
        ),
        DownloadableModel(
            id = "llama3.2-1b-q4",
            name = "Llama 3.2 1B Instruct (Q4_K_M)",
            fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Compact",
            category = "Chat",
            exactBytes = 807_694_464L,
            sizeLabel = "808 MB",
            minRamMb = 2048L,
            url = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            notes = "Balanced instruction following for 3–4+ GB RAM phones."
        ),
        DownloadableModel(
            id = "qwen2.5-coder-1.5b-q4",
            name = "Qwen2.5 Coder 1.5B Instruct (Q4_K_M)",
            fileName = "Qwen2.5-Coder-1.5B-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Coding small",
            category = "Coding",
            exactBytes = 986_048_800L,
            sizeLabel = "986 MB",
            minRamMb = 3072L,
            url = "https://huggingface.co/bartowski/Qwen2.5-Coder-1.5B-Instruct-GGUF/resolve/main/Qwen2.5-Coder-1.5B-Instruct-Q4_K_M.gguf",
            notes = "Fast offline code helper for Kotlin, Python, C++, JS."
        ),
        DownloadableModel(
            id = "smollm2-1.7b-q4",
            name = "SmolLM2 1.7B Instruct (Q4_K_M)",
            fileName = "SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Medium",
            category = "Chat",
            exactBytes = 1_055_609_824L,
            sizeLabel = "1.06 GB",
            minRamMb = 3072L,
            url = "https://huggingface.co/bartowski/SmolLM2-1.7B-Instruct-GGUF/resolve/main/SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
            notes = "Clean everyday assistant on 4+ GB RAM phones."
        ),
        DownloadableModel(
            id = "qwen3-1.7b-q4",
            name = "Qwen3 1.7B (Q4_K_M)",
            fileName = "Qwen3-1.7B-Q4_K_M.gguf",
            kind = "GGUF • Modern medium",
            category = "Chat",
            exactBytes = 1_107_409_472L,
            sizeLabel = "1.11 GB",
            minRamMb = 3072L,
            url = "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf",
            notes = "Recommended balance of speed, Hindi/English, and intelligence."
        ),
        DownloadableModel(
            id = "qwen2.5-1.5b-q4",
            name = "Qwen2.5 1.5B Instruct (Q4_K_M)",
            fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            kind = "GGUF • Medium",
            category = "Chat",
            exactBytes = 1_117_320_736L,
            sizeLabel = "1.12 GB",
            minRamMb = 3072L,
            url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            notes = "Strong multilingual Hindi/English replies for 4+ GB RAM phones."
        ),
        DownloadableModel(
            id = "deepseek-r1-qwen-1.5b-q4",
            name = "DeepSeek-R1 Distill Qwen 1.5B (Q4_K_M)",
            fileName = "DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
            kind = "GGUF • Reasoning",
            category = "Reasoning",
            exactBytes = 1_117_320_800L,
            sizeLabel = "1.12 GB",
            minRamMb = 3072L,
            url = "https://huggingface.co/bartowski/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
            notes = "Compact step-by-step reasoning model on device."
        ),
        DownloadableModel(
            id = "gemma2-2b-q4",
            name = "Gemma 2 2B Instruct (Q4_K_M)",
            fileName = "gemma-2-2b-it-Q4_K_M.gguf",
            kind = "GGUF • Balanced",
            category = "Chat",
            exactBytes = 1_708_582_752L,
            sizeLabel = "1.71 GB",
            minRamMb = 4096L,
            url = "https://huggingface.co/bartowski/gemma-2-2b-it-GGUF/resolve/main/gemma-2-2b-it-Q4_K_M.gguf",
            notes = "Natural conversational style for 6+ GB RAM phones."
        ),
        DownloadableModel(
            id = "qwen2.5-3b-q4",
            name = "Qwen2.5 3B Instruct (Q4_K_M)",
            fileName = "Qwen2.5-3B-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Large",
            category = "Chat",
            exactBytes = 1_929_903_264L,
            sizeLabel = "1.93 GB",
            minRamMb = 5120L,
            url = "https://huggingface.co/bartowski/Qwen2.5-3B-Instruct-GGUF/resolve/main/Qwen2.5-3B-Instruct-Q4_K_M.gguf",
            notes = "Very capable Hindi & English offline replies; 6+ GB RAM."
        ),
        DownloadableModel(
            id = "qwen2.5-coder-3b-q4",
            name = "Qwen2.5 Coder 3B Instruct (Q4_K_M)",
            fileName = "Qwen2.5-Coder-3B-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Coding large",
            category = "Coding",
            exactBytes = 1_929_903_360L,
            sizeLabel = "1.93 GB",
            minRamMb = 5120L,
            url = "https://huggingface.co/bartowski/Qwen2.5-Coder-3B-Instruct-GGUF/resolve/main/Qwen2.5-Coder-3B-Instruct-Q4_K_M.gguf",
            notes = "Strong offline coding & debugging model for 6+ GB RAM."
        ),
        DownloadableModel(
            id = "llama3.2-3b-q4",
            name = "Llama 3.2 3B Instruct (Q4_K_M)",
            fileName = "Llama-3.2-3B-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Large",
            category = "Chat",
            exactBytes = 2_019_377_696L,
            sizeLabel = "2.02 GB",
            minRamMb = 5120L,
            url = "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf",
            notes = "Strong English assistant for 6+ GB RAM phones."
        ),
        DownloadableModel(
            id = "phi3.5-mini-q4",
            name = "Phi-3.5 Mini Instruct (Q4_K_M)",
            fileName = "Phi-3.5-mini-instruct-Q4_K_M.gguf",
            kind = "GGUF • Reasoning & STEM",
            category = "Reasoning",
            exactBytes = 2_393_232_672L,
            sizeLabel = "2.39 GB",
            minRamMb = 6144L,
            url = "https://huggingface.co/bartowski/Phi-3.5-mini-instruct-GGUF/resolve/main/Phi-3.5-mini-instruct-Q4_K_M.gguf",
            notes = "Strong logic, math, and technical explanations; 8+ GB RAM."
        ),
        DownloadableModel(
            id = "qwen3-4b-q4",
            name = "Qwen3 4B (Q4_K_M)",
            fileName = "Qwen3-4B-Q4_K_M.gguf",
            kind = "GGUF • Modern flagship mid",
            category = "Reasoning",
            exactBytes = 2_497_280_256L,
            sizeLabel = "2.50 GB",
            minRamMb = 6144L,
            url = "https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf",
            notes = "Top mid-size multilingual reasoning & chat; 8+ GB RAM."
        ),
        DownloadableModel(
            id = "mistral-7b-v0.3-q4",
            name = "Mistral 7B Instruct v0.3 (Q4_K_M)",
            fileName = "Mistral-7B-Instruct-v0.3-Q4_K_M.gguf",
            kind = "GGUF • Flagship",
            category = "Chat",
            exactBytes = 4_372_812_000L,
            sizeLabel = "4.37 GB",
            minRamMb = 8192L,
            url = "https://huggingface.co/bartowski/Mistral-7B-Instruct-v0.3-GGUF/resolve/main/Mistral-7B-Instruct-v0.3-Q4_K_M.gguf",
            notes = "Classic 7B generalist for 10–12+ GB RAM devices only."
        ),
        DownloadableModel(
            id = "qwen2.5-7b-q4",
            name = "Qwen2.5 7B Instruct (Q4_K_M)",
            fileName = "Qwen2.5-7B-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Flagship",
            category = "Chat",
            exactBytes = 4_683_074_240L,
            sizeLabel = "4.68 GB",
            minRamMb = 8192L,
            url = "https://huggingface.co/bartowski/Qwen2.5-7B-Instruct-GGUF/resolve/main/Qwen2.5-7B-Instruct-Q4_K_M.gguf",
            notes = "Largest flagship multilingual model; 10–12+ GB RAM only."
        ),
        DownloadableModel(
            id = "qwen2.5-coder-7b-q4",
            name = "Qwen2.5 Coder 7B Instruct (Q4_K_M)",
            fileName = "Qwen2.5-Coder-7B-Instruct-Q4_K_M.gguf",
            kind = "GGUF • Coding flagship",
            category = "Coding",
            exactBytes = 4_683_074_336L,
            sizeLabel = "4.68 GB",
            minRamMb = 8192L,
            url = "https://huggingface.co/bartowski/Qwen2.5-Coder-7B-Instruct-GGUF/resolve/main/Qwen2.5-Coder-7B-Instruct-Q4_K_M.gguf",
            notes = "Flagship offline coding assistant; 10–12+ GB RAM only."
        )
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeCalls = ConcurrentHashMap<String, Call>()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, ModelDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, ModelDownloadState>> = _downloads.asStateFlow()

    private val http: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    fun isInstalled(fileName: String): Boolean {
        val safe = sanitizeFileName(fileName) ?: return false
        val target = resolveInsideModelsDir(safe) ?: return false
        return target.isFile && target.length() > 1024L
    }

    fun startCatalogDownload(model: DownloadableModel) {
        startDownload(
            id = model.id,
            rawUrl = model.url,
            requestedFileName = model.fileName,
            requiredStorageMb = model.approxSizeMb + 192L,
            expectedBytes = model.exactBytes
        )
    }

    fun startCustomDownload(rawUrl: String, requestedFileName: String? = null): Result<String> {
        val trimmed = rawUrl.trim()
        val guessed = requestedFileName?.trim()?.takeIf { it.isNotEmpty() }
            ?: trimmed.substringBefore('?').substringAfterLast('/')
        val safeName = sanitizeFileName(guessed)
            ?: return Result.failure(IllegalArgumentException("URL must point to a .gguf or .onnx file."))
        val validated = runCatching { ToniDestinations.url(trimmed, localOptIn = false, allowQuery = true) }
            .getOrElse { return Result.failure(it) }
        startDownload(
            id = "custom_${safeName.lowercase(Locale.ROOT)}",
            rawUrl = validated.toString(),
            requestedFileName = safeName,
            requiredStorageMb = 64L,
            expectedBytes = -1L
        )
        return Result.success(safeName)
    }

    fun cancel(modelId: String) {
        activeCalls.remove(modelId)?.cancel()
        activeJobs.remove(modelId)?.cancel()
        _downloads.update { map ->
            val prev = map[modelId] ?: return@update map
            map + (modelId to prev.copy(status = DownloadStatus.Cancelled, message = "Cancelled."))
        }
    }

    fun deleteModel(fileName: String): Boolean {
        val safe = sanitizeFileName(fileName) ?: return false
        val target = resolveInsideModelsDir(safe) ?: return false
        return if (target.exists()) target.delete() else false
    }

    private fun startDownload(
        id: String,
        rawUrl: String,
        requestedFileName: String,
        requiredStorageMb: Long,
        expectedBytes: Long
    ) {
        if (activeJobs[id]?.isActive == true) return
        val safeName = sanitizeFileName(requestedFileName) ?: run {
            _downloads.update {
                it + (id to ModelDownloadState(id, requestedFileName, DownloadStatus.Failed, message = "Only .gguf and .onnx files are allowed."))
            }
            return
        }
        val caps = localRuntime.inspectDevice()
        if (caps.freeStorageMb < requiredStorageMb) {
            _downloads.update {
                it + (id to ModelDownloadState(
                    id, safeName, DownloadStatus.Failed,
                    message = "Need at least ${formatMbOrGb(requiredStorageMb)} free (have ${formatMbOrGb(caps.freeStorageMb)})."
                ))
            }
            return
        }
        val targetFile = resolveInsideModelsDir(safeName) ?: return
        val partFile = File(targetFile.parentFile, "$safeName.part")

        _downloads.update {
            it + (id to ModelDownloadState(id, safeName, DownloadStatus.Downloading, message = "Connecting..."))
        }

        val job = scope.launch {
            try {
                var currentUrl = ToniDestinations.url(rawUrl, localOptIn = false, allowQuery = true).toString()
                var redirects = 0
                var response = executeCall(id, currentUrl)
                while (response.code in listOf(301, 302, 303, 307, 308)) {
                    val location = response.header("Location")
                    response.close()
                    if (location.isNullOrBlank() || redirects >= 8) {
                        error("Too many redirects or missing Location header.")
                    }
                    val nextUrl = resolveRedirect(currentUrl, location)
                    val checked = ToniDestinations.url(nextUrl, localOptIn = false, allowQuery = true)
                    ToniDestinations.validateAddresses(checked.host, localOptIn = false)
                    currentUrl = checked.toString()
                    redirects++
                    response = executeCall(id, currentUrl)
                }

                response.use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} while downloading $safeName.")
                    val body = resp.body ?: error("Empty download response.")
                    val total = body.contentLength().takeIf { it > 0L } ?: expectedBytes
                    var readTotal = 0L
                    var lastEmit = 0L
                    FileOutputStream(partFile).use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(128 * 1024)
                            while (isActive) {
                                val n = input.read(buf)
                                if (n == -1) break
                                out.write(buf, 0, n)
                                readTotal += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 200L) {
                                    lastEmit = now
                                    _downloads.update {
                                        it + (id to ModelDownloadState(
                                            id, safeName, DownloadStatus.Downloading,
                                            bytesRead = readTotal,
                                            totalBytes = total,
                                            message = formatBytes(readTotal, total)
                                        ))
                                    }
                                }
                            }
                        }
                    }
                    if (!isActive) {
                        partFile.delete()
                        return@launch
                    }
                    if (readTotal < 1024L || (expectedBytes > 0L && readTotal < (expectedBytes * 95L) / 100L)) {
                        error("Incomplete download (${formatSingleBytes(readTotal)}). Check connection and retry.")
                    }
                    if (safeName.endsWith(".gguf", ignoreCase = true) && !hasGgufMagic(partFile)) {
                        error("Downloaded file is not a valid GGUF model.")
                    }
                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        error("Could not move downloaded model into models folder.")
                    }
                    _downloads.update {
                        it + (id to ModelDownloadState(
                            id, safeName, DownloadStatus.Completed,
                            bytesRead = readTotal,
                            totalBytes = readTotal,
                            message = "Saved (${formatSingleBytes(readTotal)})"
                        ))
                    }
                }
            } catch (e: Exception) {
                partFile.delete()
                val status = _downloads.value[id]?.status
                if (status != DownloadStatus.Cancelled) {
                    _downloads.update {
                        it + (id to ModelDownloadState(
                            id, safeName, DownloadStatus.Failed,
                            message = e.message ?: "Download failed."
                        ))
                    }
                }
            } finally {
                activeCalls.remove(id)
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
    }

    private fun executeCall(id: String, url: String): okhttp3.Response {
        val checked = ToniDestinations.url(url, localOptIn = false, allowQuery = true)
        ToniDestinations.validateAddresses(checked.host, localOptIn = false)
        val req = Request.Builder().url(checked).get().build()
        val call = http.newCall(req)
        activeCalls[id] = call
        return call.execute()
    }

    private fun resolveRedirect(baseUrl: String, location: String): String {
        val base = java.net.URI(baseUrl)
        return base.resolve(location).toString()
    }

    private fun sanitizeFileName(raw: String): String? {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base.isEmpty() || base.contains("..")) return null
        val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (!(cleaned.endsWith(".gguf", ignoreCase = true) || cleaned.endsWith(".onnx", ignoreCase = true))) {
            return null
        }
        return cleaned
    }

    private fun resolveInsideModelsDir(safeName: String): File? {
        val dir = localRuntime.modelsDir.canonicalFile
        val candidate = File(dir, safeName).canonicalFile
        return if (candidate.parentFile == dir) candidate else null
    }

    companion object {
        fun hasGgufMagic(file: File): Boolean = runCatching {
            val header = ByteArray(4)
            FileInputStream(file).use { it.read(header) == 4 && String(header, Charsets.US_ASCII) == "GGUF" }
        }.getOrDefault(false)

        fun formatSingleBytes(bytes: Long): String {
            val gb = bytes / 1_000_000_000.0
            return if (gb >= 1.0) String.format(Locale.US, "%.2f GB", gb)
            else "${(bytes / 1_000_000L).coerceAtLeast(1L)} MB"
        }

        fun formatMbOrGb(mb: Long): String =
            if (mb >= 1000L) String.format(Locale.US, "%.2f GB", mb / 1000.0) else "$mb MB"
    }

    private fun formatBytes(read: Long, total: Long): String {
        val readLabel = formatSingleBytes(read)
        return if (total > 0L) {
            val totalLabel = formatSingleBytes(total)
            val pct = ((read * 100L) / total).coerceIn(0L, 100L)
            "$readLabel / $totalLabel ($pct%)"
        } else {
            readLabel
        }
    }
}
