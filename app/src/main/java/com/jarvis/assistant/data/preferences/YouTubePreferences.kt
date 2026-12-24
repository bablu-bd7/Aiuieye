package com.jarvis.assistant.data.preferences

import android.content.Context
import com.example.toni.security.ToniVault

/**
 * Lightweight YouTube preferences bridge wired to TONI's encrypted vault (no extra security-crypto dep).
 */
class YouTubePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("jarvis_youtube_prefs", Context.MODE_PRIVATE)
    private val vault = ToniVault(context.applicationContext)

    var youtubeApiKey: String
        get() = runCatching { vault.read(KEY_YOUTUBE_API_KEY).orEmpty() }.getOrDefault("")
        set(value) {
            val clean = value.trim()
            if (clean.isEmpty()) vault.delete(KEY_YOUTUBE_API_KEY)
            else vault.write(KEY_YOUTUBE_API_KEY, clean)
        }

    var isYouTubeEnabled: Boolean
        get() = prefs.getBoolean(KEY_YOUTUBE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_YOUTUBE_ENABLED, value).apply()

    companion object {
        private const val KEY_YOUTUBE_API_KEY = "api_key_youtube_data"
        private const val KEY_YOUTUBE_ENABLED = "key_youtube_enabled"
    }
}
