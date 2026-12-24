package com.jarvis.assistant.audio

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import com.example.toni.network.ToniDestinations
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.vosk.Model
import org.vosk.SpeakerModel
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream

data class VoskModelSpec(
    val id: String,
    val label: String,
    val langCode: String,
    val url: String,
    val exactBytes: Long,
    val sizeLabel: String,
    val folderName: String,
    val markerRelativePath: String,
    val isSpeakerModel: Boolean = false
)

/**
 * Playlist Part 7 VoskModelManager upgraded with verified on-demand downloads
 * (alphacephei.com HTTP 200) for English (~41 MB), Hindi (~44 MB), and Speaker ID (~14 MB)
 * so the APK stays lean while delivering 100% real offline speech recognition.
 * Also supports bundled assets/model-en-us and assets/model-spk if present.
 */
object VoskModelManager {
    private const val TAG = "VoskModelManager"

    val CATALOG: List<VoskModelSpec> = listOf(
        VoskModelSpec(
            id = "vosk-en",
            label = "Vosk English (Small)",
            langCode = "en",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            exactBytes = 41_205_931L,
            sizeLabel = "39 MB",
            folderName = "vosk-model-en",
            markerRelativePath = "am/final.mdl"
        ),
        VoskModelSpec(
            id = "vosk-hi",
            label = "Vosk Hindi (Small)",
            langCode = "hi",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip",
            exactBytes = 44_458_845L,
            sizeLabel = "42 MB",
            folderName = "vosk-model-hi",
            markerRelativePath = "am/final.mdl"
        ),
        VoskModelSpec(
            id = "vosk-spk",
            label = "Vosk Speaker ID",
            langCode = "spk",
            url = "https://alphacephei.com/vosk/models/vosk-model-spk-0.4.zip",
            exactBytes = 13_869_103L,
            sizeLabel = "13 MB",
            folderName = "vosk-spk-model",
            markerRelativePath = "final.ext.raw",
            isSpeakerModel = true
        )
    )

    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val _isModelReady = MutableStateFlow(false)
    val isModelReady: StateFlow<Boolean> = _isModelReady.asStateFlow()

    private val _isSpeakerModelReady = MutableStateFlow(false)
    val isSpeakerModelReady: StateFlow<Boolean> = _isSpeakerModelReady.asStateFlow()

    private val _activeLangCode = MutableStateFlow("")
    val activeLangCode: StateFlow<String> = _activeLangCode.asStateFlow()

    @Volatile
    var model: Model? = null
        private set

    @Volatile
    var speakerModel: SpeakerModel? = null
        private set

    private val isInitializing = AtomicBoolean(false)

    fun isInstalled(context: Context, spec: VoskModelSpec): Boolean {
        val dir = File(context.applicationContext.filesDir, spec.folderName)
        val marker = File(dir, spec.markerRelativePath)
        return marker.isFile && marker.length() > 0L
    }

    fun hasAnySpeechModel(context: Context): Boolean =
        CATALOG.filter { !it.isSpeakerModel }.any { isInstalled(context, it) }

    fun init(context: Context, scope: CoroutineScope, preferredLang: String = "en") {
        if (model != null && _activeLangCode.value == preferredLang) return
        if (!isInitializing.compareAndSet(false, true)) return
        val app = context.applicationContext
        scope.launch(Dispatchers.IO) {
            try {
                loadSpeechModelLocked(app, preferredLang)
                loadSpeakerModelLocked(app)
            } finally {
                isInitializing.set(false)
            }
        }
    }

    suspend fun loadBestAvailableModel(context: Context, preferredLang: String = "en"): Boolean =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val targetLang = if (preferredLang.startsWith("hi")) "hi" else "en"
            if (model != null && _activeLangCode.value == targetLang) return@withContext true
            if (!isInitializing.compareAndSet(false, true)) return@withContext model != null
            try {
                loadSpeechModelLocked(app, targetLang)
                loadSpeakerModelLocked(app)
                model != null
            } finally {
                isInitializing.set(false)
            }
        }

    private fun loadSpeechModelLocked(app: Context, preferredLang: String) {
        val order = if (preferredLang.startsWith("hi")) {
            listOf(CATALOG[1], CATALOG[0])
        } else {
            listOf(CATALOG[0], CATALOG[1])
        }

        val installed = order.firstOrNull { isInstalled(app, it) }
        val targetDir = if (installed != null) {
            File(app.filesDir, installed.folderName)
        } else {
            // Legacy fallback: check if assets/model-en-us is bundled
            val legacyDir = File(app.filesDir, "vosk-model")
            val legacyMarker = File(legacyDir, "am/final.mdl")
            if (!legacyMarker.exists() && hasAssetFolder(app.assets, "model-en-us")) {
                legacyDir.deleteRecursively()
                legacyDir.mkdirs()
                copyAssetFolder(app.assets, "model-en-us", legacyDir)
            }
            if (legacyMarker.exists() && legacyMarker.length() > 0L) legacyDir else null
        }

        if (targetDir == null) {
            Log.i(TAG, "No Vosk speech model installed yet. Download one in Settings > Offline.")
            _isModelReady.value = false
            return
        }

        runCatching {
            val newModel = Model(targetDir.absolutePath)
            val old = model
            model = newModel
            _activeLangCode.value = installed?.langCode ?: "en"
            _isModelReady.value = true
            runCatching { old?.close() }
            Log.i(TAG, "Vosk Model ready: ${targetDir.name} (lang=${_activeLangCode.value})")
        }.onFailure { err ->
            Log.e(TAG, "Failed to load Vosk speech model: ${err.message}", err)
            _isModelReady.value = false
        }
    }

    private fun loadSpeakerModelLocked(app: Context) {
        if (speakerModel != null) return
        val spec = CATALOG.firstOrNull { it.isSpeakerModel } ?: return
        val dir = if (isInstalled(app, spec)) {
            File(app.filesDir, spec.folderName)
        } else if (hasAssetFolder(app.assets, "model-spk")) {
            val d = File(app.filesDir, spec.folderName)
            d.deleteRecursively()
            d.mkdirs()
            copyAssetFolder(app.assets, "model-spk", d)
            d
        } else {
            return
        }
        runCatching {
            speakerModel = SpeakerModel(dir.absolutePath)
            _isSpeakerModelReady.value = true
            Log.i(TAG, "Vosk SpeakerModel ready: ${dir.name}")
        }.onFailure { err ->
            Log.e(TAG, "Failed to load Vosk SpeakerModel: ${err.message}", err)
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        spec: VoskModelSpec,
        onProgress: (Float, String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val app = context.applicationContext
            val validated = ToniDestinations.url(spec.url, localOptIn = false, allowQuery = true)
            ToniDestinations.validateAddresses(validated.host, localOptIn = false)

            val tempZip = File(app.cacheDir, "${spec.id}.zip.part")
            val stageDir = File(app.filesDir, "${spec.folderName}_staging")
            val targetDir = File(app.filesDir, spec.folderName)
            tempZip.delete()
            stageDir.deleteRecursively()
            stageDir.mkdirs()

            onProgress(0f, "Connecting…")
            val req = Request.Builder().url(validated).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} downloading ${spec.label}")
                val body = resp.body ?: error("Empty response body")
                val total = if (body.contentLength() > 0L) body.contentLength() else spec.exactBytes
                var done = 0L
                val buf = ByteArray(32 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tempZip).use { out ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            val pct = (done.toFloat() / total.toFloat()).coerceIn(0f, 0.9f)
                            onProgress(pct, "Downloading ${done / (1024 * 1024)} / ${total / (1024 * 1024)} MB")
                        }
                    }
                }
            }

            onProgress(0.92f, "Extracting offline voice model…")
            unzipSafe(tempZip, stageDir)
            tempZip.delete()

            // Vosk zips contain one top-level folder (e.g. vosk-model-small-en-us-0.15/)
            val extractedRoot = findModelRoot(stageDir, spec.markerRelativePath)
                ?: error("Downloaded archive did not contain ${spec.markerRelativePath}")

            targetDir.deleteRecursively()
            if (!extractedRoot.renameTo(targetDir)) {
                extractedRoot.copyRecursively(targetDir, overwrite = true)
            }
            stageDir.deleteRecursively()

            if (!isInstalled(app, spec)) {
                error("Extraction finished but model marker is missing.")
            }

            onProgress(0.98f, "Loading model…")
            if (spec.isSpeakerModel) {
                loadSpeakerModelLocked(app)
            } else {
                loadSpeechModelLocked(app, spec.langCode)
            }
            onProgress(1f, "Ready offline")
            "${spec.label} installed and ready for offline speech recognition."
        }
    }

    fun deleteModel(context: Context, spec: VoskModelSpec) {
        val dir = File(context.applicationContext.filesDir, spec.folderName)
        dir.deleteRecursively()
        if (spec.isSpeakerModel) {
            runCatching { speakerModel?.close() }
            speakerModel = null
            _isSpeakerModelReady.value = false
        } else if (_activeLangCode.value == spec.langCode) {
            runCatching { model?.close() }
            model = null
            _activeLangCode.value = ""
            _isModelReady.value = false
        }
    }

    private fun unzipSafe(zipFile: File, destDir: File) {
        val canonicalDest = destDir.canonicalPath + File.separator
        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val entry = zis.nextEntry ?: break
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalDest)) {
                    throw SecurityException("Blocked unsafe zip entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        while (true) {
                            val n = zis.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                    }
                }
                zis.closeEntry()
            }
        }
    }

    private fun findModelRoot(stageDir: File, markerRelativePath: String): File? {
        if (File(stageDir, markerRelativePath).isFile) return stageDir
        return stageDir.listFiles()?.firstOrNull { child ->
            child.isDirectory && File(child, markerRelativePath).isFile
        }
    }

    private fun hasAssetFolder(assetManager: AssetManager, path: String): Boolean =
        runCatching { !assetManager.list(path).isNullOrEmpty() }.getOrDefault(false)

    private fun copyAssetFolder(assetManager: AssetManager, fromAssetPath: String, toDir: File) {
        val list = assetManager.list(fromAssetPath)
        if (list.isNullOrEmpty()) {
            runCatching {
                assetManager.open(fromAssetPath).use { input ->
                    toDir.parentFile?.mkdirs()
                    FileOutputStream(toDir).use { output -> input.copyTo(output) }
                }
            }
        } else {
            toDir.mkdirs()
            for (item in list) {
                val childAsset = if (fromAssetPath.isEmpty()) item else "$fromAssetPath/$item"
                copyAssetFolder(assetManager, childAsset, File(toDir, item))
            }
        }
    }
}
