package com.jarvis.assistant.data.preferences

import android.content.Context
import org.json.JSONArray

/**
 * Lightweight AppPreferences bridge supplying the properties used by Playlist's
 * OwnerVoiceManager and MemoryManager without dragging in duplicate UI prefs.
 */
class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("jarvis_compat_prefs", Context.MODE_PRIVATE)

    var isOwnerVoiceEnabled: Boolean
        get() = prefs.getBoolean(KEY_OWNER_VOICE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_OWNER_VOICE_ENABLED, value).apply()

    var ownerVoiceThreshold: Float
        get() = prefs.getFloat(KEY_OWNER_VOICE_THRESHOLD, 0.55f)
        set(value) = prefs.edit().putFloat(KEY_OWNER_VOICE_THRESHOLD, value).apply()

    fun hasOwnerVoiceProfile(): Boolean = !prefs.getString(KEY_OWNER_VOICE_PROFILE, null).isNullOrBlank()

    fun getOwnerVoiceProfile(): FloatArray? {
        val raw = prefs.getString(KEY_OWNER_VOICE_PROFILE, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            FloatArray(arr.length()) { i -> arr.getDouble(i).toFloat() }
        }.getOrNull()
    }

    fun saveOwnerVoiceProfile(vector: FloatArray) {
        val arr = JSONArray()
        vector.forEach { arr.put(it.toDouble()) }
        prefs.edit().putString(KEY_OWNER_VOICE_PROFILE, arr.toString()).apply()
    }

    fun getOwnerVoiceSamples(): List<FloatArray> {
        val raw = prefs.getString(KEY_OWNER_VOICE_SAMPLES, null) ?: return emptyList()
        return runCatching {
            val outer = JSONArray(raw)
            (0 until outer.length()).map { i ->
                val inner = outer.getJSONArray(i)
                FloatArray(inner.length()) { j -> inner.getDouble(j).toFloat() }
            }
        }.getOrDefault(emptyList())
    }

    var favoriteSong: String
        get() = prefs.getString(KEY_FAVORITE_SONG, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_FAVORITE_SONG, value.trim()).apply()

    var userBirthday: String
        get() = prefs.getString(KEY_USER_BIRTHDAY, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_USER_BIRTHDAY, value.trim()).apply()

    companion object {
        private const val KEY_OWNER_VOICE_ENABLED = "owner_voice_enabled"
        private const val KEY_OWNER_VOICE_THRESHOLD = "owner_voice_threshold"
        private const val KEY_OWNER_VOICE_PROFILE = "owner_voice_profile"
        private const val KEY_OWNER_VOICE_SAMPLES = "owner_voice_samples"
        private const val KEY_FAVORITE_SONG = "favorite_song"
        private const val KEY_USER_BIRTHDAY = "user_birthday"
    }
}
