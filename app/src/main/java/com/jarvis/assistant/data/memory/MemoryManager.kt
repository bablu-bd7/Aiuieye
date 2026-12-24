package com.jarvis.assistant.data.memory

import android.content.Context
import com.jarvis.assistant.data.model.ChatTurn
import com.jarvis.assistant.data.preferences.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Persistent SharedPreferences/JSON-backed MemoryManager matching Playlist Part 7's
 * public API (facts, routines, favorite song, birthday, short-term turns) without Room/kapt.
 */
class MemoryManager(
    context: Context,
    private val preferences: AppPreferences
) {
    private val prefs = context.applicationContext.getSharedPreferences("jarvis_memory_store", Context.MODE_PRIVATE)
    private val _shortTermHistory = MutableStateFlow<List<ChatTurn>>(emptyList())
    val shortTermHistory: StateFlow<List<ChatTurn>> = _shortTermHistory.asStateFlow()

    private val factsLock = Any()

    fun addShortTermTurn(userText: String, jarvisText: String) {
        val u = userText.trim()
        val a = jarvisText.trim()
        if (u.isEmpty() && a.isEmpty()) return
        val next = (_shortTermHistory.value + ChatTurn(userTranscript = u, jarvisResponse = a)).takeLast(30)
        _shortTermHistory.value = next
    }

    fun clearShortTermMemory() {
        _shortTermHistory.value = emptyList()
    }

    fun getShortTermContextSummary(): String =
        _shortTermHistory.value.takeLast(6).joinToString(" | ") { "${it.userTranscript} -> ${it.jarvisResponse}" }

    suspend fun rememberFact(rawInput: String): String {
        val clean = rawInput.trim()
        if (clean.isBlank()) return "Kya yaad rakhna hai? Mujhe batayiye."
        synchronized(factsLock) {
            val list = loadFactsMutable()
            if (list.none { it.equals(clean, ignoreCase = true) }) {
                list.add(clean)
                while (list.size > 100) list.removeAt(0)
                saveFacts(list)
            }
        }
        val lower = clean.lowercase(Locale.ROOT)
        if ("birthday" in lower) preferences.userBirthday = clean
        if ("favorite song" in lower || "favourite song" in lower) {
            val song = clean.substringAfter("is ", clean).trim()
            if (song.isNotBlank()) preferences.favoriteSong = song
        }
        return "Okay, main yaad rakhunga: $clean"
    }

    suspend fun forgetFact(query: String): String {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return "Kya bhoolna hai? Batayiye."
        var removed = 0
        synchronized(factsLock) {
            val list = loadFactsMutable()
            val it = list.iterator()
            while (it.hasNext()) {
                if (it.next().lowercase(Locale.ROOT).contains(q)) {
                    it.remove()
                    removed++
                }
            }
            if (removed > 0) saveFacts(list)
        }
        return if (removed > 0) "$removed yaad ki hui cheez hata di." else "Mujhe \"$query\" jaisa kuch yaad nahi mila."
    }

    suspend fun getWhatDoYouRemember(): String {
        val list = synchronized(factsLock) { loadFactsMutable() }
        if (list.isEmpty()) return "Abhi maine kuch khaas save nahi kiya hai. Kuch bhi bol sakte ho — \"remember ...\"."
        return "Mujhe yeh yaad hai: " + list.takeLast(8).joinToString("; ")
    }

    suspend fun getBirthdayResponse(): String {
        val b = preferences.userBirthday
        return if (b.isNotBlank()) "Aapka birthday info: $b" else "Aapne abhi apna birthday nahi bataya hai."
    }

    fun getFavoriteSongResponse(): String {
        val fav = preferences.favoriteSong
        return if (fav.isNotBlank()) "Aapka favorite song hai: $fav" else "Aapne abhi apna favorite song save nahi kiya hai."
    }

    fun getRoutineResponse(): String {
        val routines = synchronized(factsLock) {
            loadFactsMutable().filter {
                val l = it.lowercase(Locale.ROOT)
                "routine" in l || "wake" in l || "sleep" in l || "gym" in l || "study" in l || "morning" in l
            }
        }
        return if (routines.isNotEmpty()) {
            "Aapka routine: " + routines.joinToString("; ")
        } else {
            "Abhi koi routine save nahi hai. \"Remember my routine is ...\" bol kar save kar sakte ho."
        }
    }

    fun trackSongPlay(rawQuery: String) {
        val q = rawQuery.trim()
        if (q.isBlank()) return
        val counts = loadSongCounts()
        val key = q.lowercase(Locale.ROOT)
        counts.put(key, counts.optInt(key, 0) + 1)
        prefs.edit().putString(KEY_SONG_COUNTS, counts.toString()).apply()
        if (preferences.favoriteSong.isBlank()) {
            preferences.favoriteSong = q
        }
    }

    fun resolveSongQuery(rawQuery: String): String {
        val q = rawQuery.trim()
        val lower = q.lowercase(Locale.ROOT)
        if (lower.contains("favorite song") || lower.contains("favourite song") || lower.contains("my song")) {
            val saved = preferences.favoriteSong
            if (saved.isNotBlank()) return saved
            val counts = loadSongCounts()
            var bestKey = ""
            var bestCount = 0
            counts.keys().forEach { k ->
                val c = counts.optInt(k, 0)
                if (c > bestCount) {
                    bestCount = c
                    bestKey = k
                }
            }
            if (bestKey.isNotBlank()) return bestKey
            return "Arijit Singh top hits"
        }
        return q
    }

    suspend fun getSystemPromptContext(): String {
        val facts = synchronized(factsLock) { loadFactsMutable() }
        if (facts.isEmpty()) return ""
        return facts.takeLast(10).joinToString("\n") { "- $it" }
    }

    private fun loadFactsMutable(): MutableList<String> {
        val raw = prefs.getString(KEY_FACTS, null) ?: return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { i -> arr.getString(i) }
        }.getOrDefault(mutableListOf())
    }

    private fun saveFacts(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(KEY_FACTS, arr.toString()).apply()
    }

    private fun loadSongCounts(): JSONObject =
        runCatching { JSONObject(prefs.getString(KEY_SONG_COUNTS, "{}") ?: "{}") }.getOrDefault(JSONObject())

    companion object {
        private const val KEY_FACTS = "facts_json"
        private const val KEY_SONG_COUNTS = "song_counts_json"
    }
}
