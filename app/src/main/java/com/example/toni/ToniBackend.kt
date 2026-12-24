package com.example.toni

import android.content.Context
import com.example.toni.ai.ToniAiManager
import com.example.toni.ai.ToniLocalLlmEngine
import com.example.toni.ai.ToniLocalRuntimeManager
import com.example.toni.ai.ToniModelDownloader
import com.example.toni.data.ToniSettingsStore
import com.example.toni.device.ToniActionExecutor
import com.example.toni.github.ToniGitHubAnalyzer
import com.example.toni.security.ToniVault
import com.example.toni.voice.ToniVoiceManager
import com.jarvis.assistant.JarvisApp

/**
 * Single manual DI container holding TONI's backend modules plus Playlist Part 7's
 * original automation, audio, Vosk offline STT, and Gemini Live backend via JarvisApp.
 */
object ToniBackend {
    @Volatile private var initialized = false
    lateinit var vault: ToniVault
        private set
    lateinit var settingsStore: ToniSettingsStore
        private set
    lateinit var localRuntime: ToniLocalRuntimeManager
        private set
    lateinit var localLlm: ToniLocalLlmEngine
        private set
    lateinit var downloader: ToniModelDownloader
        private set
    lateinit var ai: ToniAiManager
        private set
    lateinit var actions: ToniActionExecutor
        private set
    lateinit var github: ToniGitHubAnalyzer
        private set
    lateinit var playlist: JarvisApp
        private set
    @Volatile var voice: ToniVoiceManager? = null
        private set

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val app = context.applicationContext
            playlist = JarvisApp.ensureInitialized(app)
            vault = ToniVault(app)
            settingsStore = ToniSettingsStore(app)
            localRuntime = ToniLocalRuntimeManager(app)
            localLlm = ToniLocalLlmEngine(localRuntime)
            downloader = ToniModelDownloader(localRuntime)
            ai = ToniAiManager(app, vault, localRuntime, settingsStore, localLlm)
            actions = ToniActionExecutor(app, playlist)
            github = ToniGitHubAnalyzer()
            initialized = true
        }
    }

    fun isReady(): Boolean = initialized

    fun ensureVoice(
        context: Context,
        onWakeDetected: () -> Unit,
        onTranscript: (String) -> Unit,
        onPartialTranscript: (String) -> Unit = {},
        onError: (String) -> Unit,
        onListeningChanged: (Boolean) -> Unit
    ): ToniVoiceManager {
        voice?.let { return it }
        return synchronized(this) {
            voice ?: ToniVoiceManager(
                context = context.applicationContext,
                onWakeDetected = onWakeDetected,
                onTranscript = onTranscript,
                onPartialTranscript = onPartialTranscript,
                onError = onError,
                onListeningChanged = onListeningChanged
            ).also { voice = it }
        }
    }

    fun releaseVoice() {
        voice?.shutdown()
        voice = null
    }
}
