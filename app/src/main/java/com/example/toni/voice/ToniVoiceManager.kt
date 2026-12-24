package com.example.toni.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.toni.ToniBackend
import com.example.toni.persona.ConversationLanguage
import com.example.toni.persona.ToniPersona
import com.example.toni.wakeword.OpenWakeWord
import com.jarvis.assistant.audio.AudioRecorder
import com.jarvis.assistant.audio.VoskModelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Recognizer
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class WakeMatch(val matched: Boolean, val remainder: String)

/**
 * Pure wake-phrase parser that handles Google Speech-to-Text's real spellings
 * ("hey Tony", "Tony", "hey Toni", "हे टोनी", "टोनी").
 */
object WakePhrase {
    private val LEADING_WAKE = Regex(
        """^(?:(?:hey|hi|ok|hello|हे|हाय|ओके)\s+)?(?:toni|tony|टोनी|टॉनी|टोन|तोनी)(?:[,:.\s]+(.*))?$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    fun match(heard: String): WakeMatch {
        val cleaned = heard.trim()
        if (cleaned.isEmpty()) return WakeMatch(false, "")
        val m = LEADING_WAKE.matchEntire(cleaned) ?: return WakeMatch(false, cleaned)
        return WakeMatch(true, m.groupValues[1].trim())
    }
}

/**
 * Continuous hands-free voice manager for TONI:
 * - Single locked voice across utterances (cloud neural voice with cooldown, else pinned local SystemVoice)
 * - Continuous conversation mode: automatically resumes listening after TONI finishes speaking
 *   and after silence/timeout/error 11 (ERROR_SERVER_DISCONNECTED) until the user taps Talk to stop
 * - Race-free AtomicInteger generation counter cancels stale SpeechRecognizer callbacks before TTS plays
 */
class ToniVoiceManager(
    private val context: Context,
    private val onWakeDetected: () -> Unit,
    private val onTranscript: (String) -> Unit,
    private val onPartialTranscript: (String) -> Unit = {},
    private val onError: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val voiceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val tts = SystemVoice(context)
    private val cloudTts = ToniCloudTts(context)
    private var recognizer: SpeechRecognizer? = null
    private var voskRecorder: AudioRecorder? = null
    private var voskRecognizer: Recognizer? = null
    private var wakeDetector: OpenWakeWord? = null

    @Volatile private var listening = false
    @Volatile private var voskListening = false
    @Volatile private var cloudSpeaking = false
    @Volatile private var wakeActive = false
    @Volatile private var continuousConversation = false
    @Volatile private var activeWakeMode = false
    @Volatile private var lockedLanguage: ConversationLanguage = ConversationLanguage.HINGLISH
    @Volatile private var cloudTtsCooldownUntilMs: Long = 0L
    @Volatile private var sessionEngineLock: String? = null
    @Volatile private var silenceWaitMs: Long = 1800L
    private var retryCount = 0
    private var fallbackEnForStt = false
    private val sttGeneration = AtomicInteger(0)

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun availableVoiceNames(): List<String> = tts.availableVoiceNames()

    fun selectVoice(name: String): Boolean {
        sessionEngineLock = null
        return tts.setVoiceByName(name)
    }

    fun setLockedLanguage(language: ConversationLanguage) {
        lockedLanguage = language
        fallbackEnForStt = false
        tts.setLockedLanguage(language.bcp47)
    }

    fun setSilenceWaitSeconds(seconds: Float) {
        silenceWaitMs = (seconds.coerceIn(1.2f, 5.0f) * 1000f).toLong()
    }

    fun isContinuousMode(): Boolean = continuousConversation

    fun isSpeaking(): Boolean = cloudSpeaking || tts.isSpeaking

    fun speak(text: String, speed: Float = 0.98f, onDone: () -> Unit = {}) {
        // Immediately invalidate any in-flight STT callbacks from any thread before stopping/destroying
        sttGeneration.incrementAndGet()
        main.post {
            listening = false
            stopVoskInternal()
            destroyRecognizer()
            onListeningChanged(false)
        }
        stopSpeaking()

        val finishAndResume: () -> Unit = {
            main.post {
                onDone()
                if (continuousConversation && !isSpeaking()) {
                    main.postDelayed({
                        if (continuousConversation && !isSpeaking() && !listening) {
                            startListening(
                                continuousWakeMode = activeWakeMode,
                                userInitiated = false,
                                keepContinuous = true
                            )
                        }
                    }, 280L)
                }
            }
        }

        val engineMode = if (ToniBackend.isReady()) ToniBackend.settingsStore.getVoiceEngine() else "auto"
        val cloudVoice = if (ToniBackend.isReady()) ToniBackend.settingsStore.getCloudVoiceName() else "Kore"
        val now = System.currentTimeMillis()
        val geminiKey = if (ToniBackend.isReady()) ToniBackend.ai.readApiKey("gemini") else ""
        val openAiKey = if (ToniBackend.isReady()) ToniBackend.ai.readApiKey("openai") else ""
        val hasCloudKey = geminiKey.isNotBlank() || openAiKey.isNotBlank()
        val cloudAllowed = engineMode != "device" &&
            hasCloudKey &&
            ToniBackend.isReady() &&
            ToniBackend.ai.isOnline() &&
            now >= cloudTtsCooldownUntilMs &&
            sessionEngineLock != "device"

        if (cloudAllowed) {
            cloudSpeaking = true
            voiceScope.launch {
                val spoke = when {
                    geminiKey.isNotBlank() && cloudVoice in ToniCloudTts.GEMINI_VOICES ->
                        cloudTts.speakGemini(geminiKey, text, cloudVoice)
                    openAiKey.isNotBlank() && cloudVoice.lowercase(Locale.ROOT) in ToniCloudTts.OPENAI_VOICES ->
                        cloudTts.speakOpenAi(openAiKey, text, cloudVoice, speed)
                    geminiKey.isNotBlank() ->
                        cloudTts.speakGemini(geminiKey, text, "Kore")
                    else ->
                        cloudTts.speakOpenAi(openAiKey, text, "coral", speed)
                }
                cloudSpeaking = false
                if (spoke) {
                    sessionEngineLock = "cloud"
                    finishAndResume()
                } else {
                    cloudTtsCooldownUntilMs = System.currentTimeMillis() + 60_000L
                    sessionEngineLock = "device"
                    tts.speechRate = speed
                    tts.speak(text, finishAndResume)
                }
            }
            return
        }

        tts.speechRate = speed
        tts.speak(text, finishAndResume)
    }

    fun resetVoiceEngineLock() {
        cloudTtsCooldownUntilMs = 0L
        sessionEngineLock = null
    }

    fun stopSpeaking() {
        cloudSpeaking = false
        cloudTts.stop()
        tts.stop()
    }

    fun startCustomOnnxWakeWord(modelFile: File, onReady: (Boolean, String) -> Unit) {
        if (!hasMicPermission()) {
            onReady(false, "Microphone permission is required for wake-word detection.")
            return
        }
        if (!OpenWakeWord.hasBaseAssets(context) || !modelFile.exists()) {
            onReady(false, "Custom ONNX wake model not found (place hey_toni.onnx in models folder).")
            return
        }
        stopWakeWord()
        runCatching {
            val detector = OpenWakeWord.Builder(context)
                .setModelFile(modelFile)
                .setThreshold(0.5f)
                .build()
            wakeDetector = detector
            wakeActive = true
            detector.start { onWakeDetected() }
            onReady(true, "Offline ONNX wake word active (${modelFile.name}).")
        }.onFailure {
            wakeActive = false
            onReady(false, "Could not start ONNX wake detector: ${it.message}")
        }
    }

    fun stopWakeWord() {
        wakeActive = false
        wakeDetector?.release()
        wakeDetector = null
    }

    fun isWakeWordRunning(): Boolean = wakeActive

    fun startListening(
        continuousWakeMode: Boolean = false,
        userInitiated: Boolean = true,
        keepContinuous: Boolean = true
    ) {
        main.post {
            if (!hasMicPermission()) {
                continuousConversation = false
                onError("Grant microphone permission to use voice input.")
                onListeningChanged(false)
                return@post
            }
            if (userInitiated) {
                continuousConversation = keepContinuous
                activeWakeMode = continuousWakeMode
                stopSpeaking()
                retryCount = 0
                fallbackEnForStt = false
            } else if (!continuousConversation || isSpeaking()) {
                return@post
            }

            val isOfflineNow = ToniBackend.isReady() && !ToniBackend.ai.isOnline()
            if (isOfflineNow && VoskModelManager.hasAnySpeechModel(context)) {
                startVoskListening(continuousWakeMode)
                return@post
            }

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                if (VoskModelManager.hasAnySpeechModel(context)) {
                    startVoskListening(continuousWakeMode)
                } else {
                    continuousConversation = false
                    onError("Speech service unavailable. Download an offline Vosk voice model in Settings > Offline.")
                    onListeningChanged(false)
                }
                return@post
            }

            val ticket = sttGeneration.incrementAndGet()
            stopVoskInternal()
            destroyRecognizer()
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (ticket != sttGeneration.get()) return
                    listening = true
                    retryCount = 0
                    onListeningChanged(true)
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    if (ticket != sttGeneration.get()) return
                    listening = false
                    onListeningChanged(false)
                    destroyRecognizer()
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                        SpeechRecognizer.ERROR_CLIENT -> {
                            scheduleContinuousRestart(ticket, delayMs = 420L)
                            return
                        }

                        10 /* ERROR_TOO_MANY_REQUESTS */ -> {
                            scheduleContinuousRestart(ticket, delayMs = 1500L)
                            return
                        }

                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        11 /* ERROR_SERVER_DISCONNECTED */ -> {
                            if (VoskModelManager.hasAnySpeechModel(context)) {
                                startVoskListening(activeWakeMode)
                                return
                            }
                            if (retryCount < 3) {
                                retryCount++
                                scheduleContinuousRestart(ticket, delayMs = 550L * retryCount)
                            }
                            return
                        }

                        12 /* ERROR_LANGUAGE_NOT_SUPPORTED */,
                        13 /* ERROR_LANGUAGE_UNAVAILABLE */ -> {
                            if (VoskModelManager.hasAnySpeechModel(context)) {
                                startVoskListening(activeWakeMode)
                                return
                            }
                            if (!fallbackEnForStt && !isSpeaking()) {
                                fallbackEnForStt = true
                                scheduleContinuousRestart(ticket, delayMs = 300L)
                            } else {
                                continuousConversation = false
                                onError("Download speech language pack or Vosk offline model in Settings > Offline.")
                            }
                            return
                        }

                        SpeechRecognizer.ERROR_AUDIO -> {
                            continuousConversation = false
                            onError("Audio recording error. Check mic access.")
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            continuousConversation = false
                            onError("Microphone permission required.")
                        }
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            if (VoskModelManager.hasAnySpeechModel(context)) {
                                startVoskListening(activeWakeMode)
                            } else {
                                onError("Offline: download Vosk voice model in Settings > Offline to listen without internet.")
                                scheduleContinuousRestart(ticket, delayMs = 2000L)
                            }
                        }
                        else -> {
                            onError("Voice service unavailable ($error). Retrying...")
                            scheduleContinuousRestart(ticket, delayMs = 1200L)
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (ticket != sttGeneration.get()) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        onPartialTranscript(partial)
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (ticket != sttGeneration.get()) return
                    listening = false
                    retryCount = 0
                    onListeningChanged(false)
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (heard.isEmpty()) {
                        scheduleContinuousRestart(ticket, delayMs = 350L)
                        return
                    }
                    if (continuousWakeMode) {
                        val hit = WakePhrase.match(heard)
                        if (hit.matched) {
                            onWakeDetected()
                            if (hit.remainder.isNotEmpty()) {
                                onTranscript(hit.remainder)
                            } else {
                                speak(ToniPersona.WAKE_REPLY)
                            }
                        } else {
                            // Keep listening silently until wake phrase is spoken
                            scheduleContinuousRestart(ticket, delayMs = 300L)
                        }
                    } else {
                        onTranscript(heard)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val langTag = if (fallbackEnForStt) "en-US" else lockedLanguage.bcp47
            val preferOffline = ToniBackend.isReady() && !ToniBackend.ai.isOnline()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceWaitMs)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceWaitMs + 400L)
                if (preferOffline) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            runCatching { sr.startListening(intent) }.onFailure { err ->
                listening = false
                onListeningChanged(false)
                onError("Could not start mic: ${err.message}")
            }
        }
    }

    private fun scheduleContinuousRestart(ticket: Int, delayMs: Long) {
        if (!continuousConversation || isSpeaking()) return
        main.postDelayed({
            if (ticket == sttGeneration.get() && continuousConversation && !isSpeaking() && !listening) {
                startListening(
                    continuousWakeMode = activeWakeMode,
                    userInitiated = false,
                    keepContinuous = true
                )
            }
        }, delayMs)
    }

    /**
     * Real offline speech recognition using Playlist Part 7's AudioRecorder (16 kHz PCM + AEC/NS/AGC)
     * and Vosk (com.alphacephei:vosk-android). Works completely offline with zero Google dependency.
     */
    private fun startVoskListening(continuousWakeMode: Boolean) {
        val ticket = sttGeneration.incrementAndGet()
        destroyRecognizer()
        stopVoskInternal()

        val preferredLang = if (lockedLanguage == ConversationLanguage.HINDI || lockedLanguage == ConversationLanguage.HINGLISH) "hi" else "en"
        voiceScope.launch {
            val ready = VoskModelManager.loadBestAvailableModel(context, preferredLang)
            val loadedModel = VoskModelManager.model
            if (!ready || loadedModel == null || ticket != sttGeneration.get()) {
                main.post {
                    if (ticket == sttGeneration.get()) {
                        listening = false
                        onListeningChanged(false)
                        onError("Download an offline Vosk voice model in Settings > Offline to listen offline.")
                    }
                }
                return@launch
            }

            val rec = runCatching { Recognizer(loadedModel, AudioRecorder.SAMPLE_RATE.toFloat()) }.getOrNull()
            if (rec == null || ticket != sttGeneration.get()) {
                main.post {
                    if (ticket == sttGeneration.get()) {
                        onError("Could not initialize Vosk offline recognizer.")
                        onListeningChanged(false)
                    }
                }
                return@launch
            }
            voskRecognizer = rec
            var lastPartial = ""

            val recorder = AudioRecorder { chunk, _, _ ->
                if (ticket != sttGeneration.get() || isSpeaking()) return@AudioRecorder
                val accepted = runCatching { rec.acceptWaveForm(chunk, chunk.size) }.getOrDefault(false)
                if (accepted) {
                    val text = extractVoskField(runCatching { rec.result }.getOrDefault(""), "text")
                    if (text.isNotBlank()) {
                        lastPartial = ""
                        main.post {
                            if (ticket != sttGeneration.get()) return@post
                            if (continuousWakeMode) {
                                val hit = WakePhrase.match(text)
                                if (hit.matched) {
                                    onWakeDetected()
                                    if (hit.remainder.isNotEmpty()) onTranscript(hit.remainder)
                                    else speak(ToniPersona.WAKE_REPLY)
                                }
                            } else {
                                onTranscript(text)
                            }
                        }
                    }
                } else {
                    val partial = extractVoskField(runCatching { rec.partialResult }.getOrDefault(""), "partial")
                    if (partial.isNotBlank() && partial != lastPartial) {
                        lastPartial = partial
                        main.post {
                            if (ticket == sttGeneration.get()) onPartialTranscript(partial)
                        }
                    }
                }
            }

            voskRecorder = recorder
            val started = recorder.start(voiceScope)
            main.post {
                if (ticket != sttGeneration.get()) {
                    recorder.stop()
                    return@post
                }
                voskListening = started
                listening = started
                onListeningChanged(started)
                if (!started) {
                    onError("Could not open microphone for offline Vosk listening.")
                }
            }
        }
    }

    private fun extractVoskField(json: String, field: String): String {
        if (json.isBlank()) return ""
        return runCatching { JSONObject(json).optString(field).trim() }.getOrDefault("")
    }

    private fun stopVoskInternal() {
        voskListening = false
        runCatching { voskRecorder?.stop() }
        voskRecorder = null
        runCatching { voskRecognizer?.close() }
        voskRecognizer = null
    }

    fun stopListening() {
        continuousConversation = false
        sttGeneration.incrementAndGet()
        main.post {
            listening = false
            retryCount = 0
            stopVoskInternal()
            runCatching { recognizer?.stopListening() }
            destroyRecognizer()
            onListeningChanged(false)
        }
    }

    fun isListening(): Boolean = listening || voskListening

    private fun destroyRecognizer() {
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    fun shutdown() {
        continuousConversation = false
        stopWakeWord()
        stopListening()
        stopSpeaking()
        voiceScope.cancel()
        tts.shutdown()
    }
}
