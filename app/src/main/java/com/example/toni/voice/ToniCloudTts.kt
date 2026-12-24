package com.example.toni.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Base64
import com.example.toni.network.ToniDestinations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Natural neural TTS client supporting Gemini 2.5 Flash TTS (24kHz PCM via AudioTrack)
 * and OpenAI gpt-4o-mini-tts / tts-1 (MP3 via MediaPlayer).
 * Never logs API keys; validates HTTPS endpoints via ToniDestinations.
 */
class ToniCloudTts(private val context: Context) {

    companion object {
        val GEMINI_VOICES = listOf("Kore", "Aoede", "Puck", "Charon", "Fenrir", "Leda", "Zephyr")
        val OPENAI_VOICES = listOf("coral", "nova", "sage", "alloy", "onyx", "shimmer", "verse")
    }

    private val http = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val gen = AtomicInteger(0)
    @Volatile private var activeCall: Call? = null
    @Volatile private var activePlayer: MediaPlayer? = null
    @Volatile private var activeTrack: AudioTrack? = null

    suspend fun speakGemini(
        apiKey: String,
        text: String,
        voiceName: String = "Kore"
    ): Boolean = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || text.isBlank()) return@withContext false
        val ticket = startNewPlayback()
        val chosenVoice = if (voiceName in GEMINI_VOICES) voiceName else "Kore"
        val cleanText = cleanForSpeech(text)
        runCatching {
            val url = ToniDestinations.url(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent",
                localOptIn = false
            )
            ToniDestinations.validateAddresses(url.host, localOptIn = false)

            val payload = JSONObject()
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", cleanText))
                        )
                    )
                )
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("responseModalities", JSONArray().put("AUDIO"))
                        .put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", chosenVoice)
                                )
                            )
                        )
                )
                .toString()

            val req = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey.trim())
                .post(payload.toRequestBody(jsonMedia))
                .build()

            val call = http.newCall(req)
            activeCall = call
            call.execute().use { resp ->
                if (!resp.isSuccessful || gen.get() != ticket) return@runCatching false
                val raw = resp.body?.string().orEmpty()
                val candidates = JSONObject(raw).optJSONArray("candidates") ?: return@runCatching false
                val parts = candidates.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: return@runCatching false
                val inlineData = (0 until parts.length())
                    .mapNotNull { parts.optJSONObject(it)?.optJSONObject("inlineData") }
                    .firstOrNull() ?: return@runCatching false
                val b64 = inlineData.optString("data")
                if (b64.isBlank() || gen.get() != ticket) return@runCatching false
                val pcmBytes = Base64.decode(b64, Base64.DEFAULT)
                playPcm24k(pcmBytes, ticket)
                true
            }
        }.getOrDefault(false)
    }

    suspend fun speakOpenAi(
        apiKey: String,
        text: String,
        voiceName: String = "coral",
        speed: Float = 1.0f
    ): Boolean = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || text.isBlank()) return@withContext false
        val ticket = startNewPlayback()
        val chosenVoice = if (voiceName.lowercase() in OPENAI_VOICES) voiceName.lowercase() else "coral"
        val cleanText = cleanForSpeech(text)
        val modelsToTry = listOf("gpt-4o-mini-tts", "tts-1")

        for (modelId in modelsToTry) {
            if (gen.get() != ticket) return@withContext false
            val ok = runCatching {
                val url = ToniDestinations.url("https://api.openai.com/v1/audio/speech", localOptIn = false)
                ToniDestinations.validateAddresses(url.host, localOptIn = false)
                val body = JSONObject()
                    .put("model", modelId)
                    .put("voice", chosenVoice)
                    .put("input", cleanText)
                    .put("response_format", "mp3")
                    .put("speed", speed.coerceIn(0.75f, 1.5f).toDouble())
                if (modelId == "gpt-4o-mini-tts") {
                    body.put("instructions", "Speak naturally, warmly, and conversationally like a helpful human friend. Avoid robotic pacing.")
                }
                val req = Request.Builder()
                    .url(url)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer ${apiKey.trim()}")
                    .post(body.toString().toRequestBody(jsonMedia))
                    .build()

                val call = http.newCall(req)
                activeCall = call
                call.execute().use { resp ->
                    if (!resp.isSuccessful || gen.get() != ticket) return@runCatching false
                    val bytes = resp.body?.bytes() ?: return@runCatching false
                    if (bytes.isEmpty() || gen.get() != ticket) return@runCatching false
                    val tmpFile = File.createTempFile("toni_tts_", ".mp3", context.cacheDir)
                    FileOutputStream(tmpFile).use { it.write(bytes) }
                    playMp3File(tmpFile, ticket)
                    true
                }
            }.getOrDefault(false)
            if (ok) return@withContext true
        }
        false
    }

    fun stop() {
        gen.incrementAndGet()
        activeCall?.cancel()
        activeCall = null
        runCatching {
            activeTrack?.stop()
            activeTrack?.release()
        }
        activeTrack = null
        runCatching {
            activePlayer?.stop()
            activePlayer?.release()
        }
        activePlayer = null
    }

    private fun startNewPlayback(): Int {
        stop()
        return gen.get()
    }

    private fun playPcm24k(pcm: ByteArray, ticket: Int) {
        if (pcm.isEmpty() || gen.get() != ticket) return
        val sampleRate = 24000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, minOf(pcm.size, 64 * 1024)))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        activeTrack = track
        try {
            track.play()
            val totalFrames = pcm.size / 2
            var offset = 0
            val chunkSize = 8192
            while (offset < pcm.size && gen.get() == ticket) {
                val len = minOf(chunkSize, pcm.size - offset)
                val written = track.write(pcm, offset, len)
                if (written <= 0) break
                offset += written
            }
            if (gen.get() == ticket && totalFrames > 0) {
                val maxWaitMs = ((totalFrames.toLong() * 1000L) / sampleRate + 600L).coerceAtMost(90_000L)
                val deadline = System.currentTimeMillis() + maxWaitMs
                while (gen.get() == ticket && System.currentTimeMillis() < deadline) {
                    val played = runCatching { track.playbackHeadPosition }.getOrDefault(totalFrames)
                    if (played >= totalFrames - 256) break
                    Thread.sleep(40L)
                }
            }
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
            if (activeTrack === track) activeTrack = null
        }
    }

    private fun playMp3File(file: File, ticket: Int) {
        if (gen.get() != ticket) {
            file.delete()
            return
        }
        val player = MediaPlayer()
        activePlayer = player
        val latch = java.util.concurrent.CountDownLatch(1)
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener { latch.countDown() }
            player.setOnErrorListener { _, _, _ ->
                latch.countDown()
                true
            }
            player.prepare()
            if (gen.get() == ticket) {
                player.start()
                latch.await(90, TimeUnit.SECONDS)
            }
        } finally {
            runCatching { player.release() }
            if (activePlayer === player) activePlayer = null
            file.delete()
        }
    }

    private fun cleanForSpeech(raw: String): String =
        raw.replace(Regex("""```[\s\S]*?```"""), " ")
            .replace(Regex("""[*_`#>]+"""), "")
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(1500)
}
