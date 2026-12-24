// Adapted from judejulius/jarvis (commit 855bdd0)
// SPDX-License-Identifier: GPL-3.0-only
package com.example.toni.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

interface VoiceEngine {
    fun speak(text: String, onDone: () -> Unit = {})
    fun shutdown()
}

/**
 * Android built-in Text-to-Speech wrapper with a SINGLE LOCKED VOICE invariant:
 * never switches between male/female or Hindi/English speakers mid-sentence.
 * The voice only changes when the user explicitly selects a voice or approves a language switch.
 */
class SystemVoice(context: Context) : VoiceEngine {
    private val main = Handler(Looper.getMainLooper())
    private val pending = ConcurrentHashMap<String, () -> Unit>()
    private var initDone = false
    private var ready = false
    private var generation = 0
    @Volatile var playbackFailed = false
        private set
    @Volatile var isSpeaking: Boolean = false
        private set
    private val queued = mutableListOf<Pair<String, () -> Unit>>()

    @Volatile var speechRate: Float = 0.98f
    @Volatile var speechPitch: Float = 0.98f
    @Volatile private var userSelectedVoice: String? = null
    @Volatile private var lockedLanguageTag: String = "hi-IN"
    @Volatile private var lockedVoiceName: String? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            initDone = true
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                resolveAndPinVoice(forceRefresh = true)
            }
            val copy = queued.toList()
            queued.clear()
            copy.forEach { (t, cb) ->
                if (ready) speak(t, cb) else {
                    playbackFailed = true
                    isSpeaking = false
                    cb()
                }
            }
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isSpeaking = true
            }

            override fun onDone(utteranceId: String?) = finish(utteranceId, failed = false)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId, failed = true)

            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId, failed = true)
        })
    }

    private fun finish(id: String?, failed: Boolean = false) {
        val cb = id?.let { pending.remove(it) } ?: return
        main.post {
            if (pending.isEmpty()) isSpeaking = false
            playbackFailed = failed
            cb()
        }
    }

    override fun speak(text: String, onDone: () -> Unit) {
        val ticket = generation
        val cleaned = cleanMarkdown(text)
        if (cleaned.isEmpty()) {
            onDone()
            return
        }
        main.post {
            if (generation != ticket) return@post
            playbackFailed = false
            if (!initDone) {
                queued += cleaned to onDone
                return@post
            }
            if (!ready) {
                playbackFailed = true
                isSpeaking = false
                onDone()
                return@post
            }
            tts.setSpeechRate(speechRate.coerceIn(0.65f, 1.8f))
            tts.setPitch(speechPitch.coerceIn(0.8f, 1.2f))
            resolveAndPinVoice(forceRefresh = false)

            val chunker = SentenceChunker(minLength = 24, maxLength = 260)
            val chunks = (chunker.feed("$cleaned ") + listOfNotNull(chunker.flush())).ifEmpty { listOf(cleaned) }
            val lastIndex = chunks.lastIndex
            isSpeaking = true
            chunks.forEachIndexed { idx, piece ->
                val id = UUID.randomUUID().toString()
                if (idx == lastIndex) pending[id] = onDone
                val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                if (tts.speak(piece, queueMode, null, id) == TextToSpeech.ERROR) {
                    if (idx == lastIndex) finish(id, failed = true)
                }
            }
        }
    }

    fun setLockedLanguage(bcp47: String) {
        val normalized = bcp47.trim().ifBlank { "en-IN" }
        if (!normalized.equals(lockedLanguageTag, ignoreCase = true)) {
            lockedLanguageTag = normalized
            lockedVoiceName = null
            if (ready) {
                main.post { resolveAndPinVoice(forceRefresh = true) }
            }
        }
    }

    fun getLockedVoiceName(): String = lockedVoiceName ?: userSelectedVoice.orEmpty()

    private fun resolveAndPinVoice(forceRefresh: Boolean) {
        if (!ready) return
        val voices = runCatching { tts.voices.orEmpty().toList() }.getOrDefault(emptyList())
        if (voices.isEmpty()) {
            applyFallbackLocale()
            return
        }

        val manual = userSelectedVoice
        if (!manual.isNullOrBlank()) {
            val match = voices.firstOrNull { it.name == manual }
            if (match != null) {
                lockedVoiceName = match.name
                runCatching { tts.voice = match }
                return
            }
        }

        if (!forceRefresh && !lockedVoiceName.isNullOrBlank()) {
            val pinned = voices.firstOrNull { it.name == lockedVoiceName }
            if (pinned != null) {
                runCatching { tts.voice = pinned }
                return
            }
        }

        val targetLocale = Locale.forLanguageTag(lockedLanguageTag)
        val wantedLang = targetLocale.language.ifBlank { "en" }
        val chosen = pickBestVoice(voices, wantedLang) ?: pickBestVoice(voices, "en")
        if (chosen != null) {
            lockedVoiceName = chosen.name
            runCatching { tts.voice = chosen }
        } else {
            applyFallbackLocale()
        }
    }

    private fun pickBestVoice(voices: List<Voice>, lang: String): Voice? =
        voices
            .filter { it.locale.language.equals(lang, ignoreCase = true) }
            .sortedWith(
                compareByDescending<Voice> { it.quality }
                    .thenByDescending { !it.isNetworkConnectionRequired }
                    .thenByDescending { it.locale.country.equals("IN", ignoreCase = true) }
                    .thenByDescending { it.name.contains("neural", true) || it.name.contains("natural", true) }
                    .thenBy { it.name }
            )
            .firstOrNull()

    private fun applyFallbackLocale() {
        val loc = Locale.forLanguageTag(lockedLanguageTag)
        runCatching {
            if (tts.isLanguageAvailable(loc) >= TextToSpeech.LANG_AVAILABLE) {
                tts.language = loc
            } else if (tts.isLanguageAvailable(Locale("en", "IN")) >= TextToSpeech.LANG_AVAILABLE) {
                tts.language = Locale("en", "IN")
            }
        }
    }

    fun availableVoiceNames(): List<String> {
        if (!ready) return emptyList()
        return runCatching {
            tts.voices.orEmpty()
                .filter { it.locale.language.equals("en", true) || it.locale.language.equals("hi", true) }
                .sortedWith(
                    compareByDescending<Voice> { it.quality }
                        .thenByDescending { it.locale.country.equals("IN", true) }
                        .thenByDescending { !it.isNetworkConnectionRequired }
                        .thenBy { it.name }
                )
                .map { it.name }
                .distinct()
                .take(12)
        }.getOrDefault(emptyList())
    }

    fun setVoiceByName(name: String): Boolean {
        val cleaned = name.trim()
        userSelectedVoice = cleaned.ifBlank { null }
        lockedVoiceName = null
        if (!ready) return cleaned.isBlank()
        if (cleaned.isBlank()) {
            resolveAndPinVoice(forceRefresh = true)
            return true
        }
        return runCatching {
            val match = tts.voices.orEmpty().firstOrNull { it.name == cleaned } ?: return false
            lockedVoiceName = match.name
            tts.voice = match
            true
        }.getOrDefault(false)
    }

    private fun cleanMarkdown(raw: String): String =
        raw.replace(Regex("""```[\s\S]*?```"""), " ")
            .replace(Regex("""[*_`#>]+"""), "")
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun stop() {
        generation++
        pending.clear()
        queued.clear()
        isSpeaking = false
        runCatching { tts.stop() }
    }

    override fun shutdown() {
        stop()
        runCatching { tts.shutdown() }
    }
}
