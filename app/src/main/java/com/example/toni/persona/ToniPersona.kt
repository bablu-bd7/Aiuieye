// Adapted from judejulius/jarvis (commit 855bdd0)
// SPDX-License-Identifier: GPL-3.0-only
package com.example.toni.persona

import java.util.Locale
import java.util.Random

enum class ConversationLanguage(
    val code: String,
    val label: String,
    val bcp47: String,
    val promptRule: String
) {
    ENGLISH(
        code = "en",
        label = "English",
        bcp47 = "en-IN",
        promptRule = "Respond strictly in clear, natural English."
    ),
    HINDI(
        code = "hi",
        label = "Hindi",
        bcp47 = "hi-IN",
        promptRule = "हमेशा सरल, साफ़ और स्वाभाविक हिंदी (देवनागरी) में ही जवाब दें।"
    ),
    HINGLISH(
        code = "hi-en",
        label = "Hinglish",
        bcp47 = "hi-IN",
        promptRule = "Respond in natural Hinglish (simple conversational Hindi written in Roman script, easy to speak aloud)."
    );

    companion object {
        fun fromCode(code: String?): ConversationLanguage =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: HINGLISH
    }
}

object ToniLanguagePolicy {
    private val SWITCH_TO_HINDI = Regex(
        """(switch|change|speak|talk|reply|bol|bolo|baat|करो|बोलो|बात).*(\bhindi\b|हिंदी|हिन्दी)|(\bhindi\b|हिंदी|हिन्दी).*(switch|change|mode|mein|me|mein baat|me baat|bolo|bol|करो|बोलो|बात)""",
        RegexOption.IGNORE_CASE
    )
    private val SWITCH_TO_ENGLISH = Regex(
        """(switch|change|speak|talk|reply|bol|bolo|baat|करो|बोलो|बात).*(\benglish\b|angrezi|अंग्रेज़ी|इंग्लिश)|(\benglish\b|angrezi|अंग्रेज़ी|इंग्लिश).*(switch|change|mode|mein|me|bolo|bol|करो|बोलो|बात)""",
        RegexOption.IGNORE_CASE
    )
    private val SWITCH_TO_HINGLISH = Regex(
        """(switch|change|speak|talk|reply|bol|bolo|baat|करो|बोलो|बात).*(\bhinglish\b|हिंग्लिश)|(\bhinglish\b|हिंग्लिश).*(switch|change|mode|mein|me|bolo|bol|करो|बोलो|बात)""",
        RegexOption.IGNORE_CASE
    )

    fun detectSwitchRequest(raw: String): ConversationLanguage? {
        val text = raw.trim()
        if (text.isEmpty() || text.length > 90) return null
        return when {
            SWITCH_TO_HINGLISH.containsMatchIn(text) -> ConversationLanguage.HINGLISH
            SWITCH_TO_HINDI.containsMatchIn(text) -> ConversationLanguage.HINDI
            SWITCH_TO_ENGLISH.containsMatchIn(text) -> ConversationLanguage.ENGLISH
            else -> null
        }
    }

    fun isAffirmative(raw: String): Boolean {
        val t = raw.trim().lowercase(Locale.ROOT).trimEnd('.', '!', '?')
        if (t.isEmpty()) return false
        val exact = setOf(
            "yes", "yeah", "yep", "sure", "ok", "okay", "confirm", "do it", "switch", "allow",
            "haan", "ha", "han", "haanji", "hanji", "kar do", "kardo", "theek hai", "thik hai", "chalega",
            "हाँ", "हां", "हा", "जी", "ठीक है", "कर दो", "बदल दो"
        )
        return t in exact || t.startsWith("yes ") || t.startsWith("haan ") || t.startsWith("ha ") || t.startsWith("ok ")
    }

    fun isNegative(raw: String): Boolean {
        val t = raw.trim().lowercase(Locale.ROOT).trimEnd('.', '!', '?')
        if (t.isEmpty()) return false
        val exact = setOf(
            "no", "nope", "cancel", "stop", "don't", "dont", "keep", "decline", "reject",
            "nahi", "nahin", "mat karo", "rehne do", "rahne do", "na",
            "नहीं", "ना", "मत करो", "रहने दो", "रद्द"
        )
        return t in exact || t.startsWith("no ") || t.startsWith("nahi ") || t.startsWith("nahin ")
    }
}

/**
 * TONI's assistant identity, system prompt, wake acknowledgement, and greetings.
 */
object ToniPersona {
    const val ASSISTANT_NAME = "TONI"
    const val DEFAULT_WAKE_PHRASE = "Hey Toni"
    const val WAKE_REPLY = "Yes, I'm here. How can I help you?"

    enum class Daypart(val word: String) {
        MORNING("morning"),
        AFTERNOON("afternoon"),
        EVENING("evening")
    }

    fun daypart(hour: Int): Daypart = when (hour) {
        in 4..11 -> Daypart.MORNING
        in 12..16 -> Daypart.AFTERNOON
        else -> Daypart.EVENING
    }

    fun greeting(hour: Int, userName: String = ""): String {
        val target = userName.trim().ifBlank { "there" }
        return "Hello $target, good ${daypart(hour).word}. I'm $ASSISTANT_NAME. How can I help you?"
    }

    fun systemPrompt(
        userName: String = "",
        userRole: String = "",
        humour: Boolean = false,
        language: ConversationLanguage = ConversationLanguage.HINGLISH
    ): String = buildString {
        append("You are $ASSISTANT_NAME, a capable, concise Android AI assistant. ")
        append("Always identify yourself as $ASSISTANT_NAME — never as any other assistant name. ")
        if (userName.isNotBlank()) append("Address the user as ${userName.trim()}. ")
        if (userRole.isNotBlank()) append("The user's context: ${userRole.trim()}. ")
        if (humour) append("Light dry humour is welcome once in a while on casual topics. ")
        append("Keep voice-friendly answers direct, clear, and concise (1 to 3 short sentences unless asked for detail). ")
        append("Do not use markdown symbols, bullet lists, or emojis. ")
        append(language.promptRule)
    }

    val ACKNOWLEDGEMENTS = listOf(
        "One moment.",
        "Let me check.",
        "Working on it.",
        "Give me a second."
    )

    class AckPicker(private val random: Random = Random()) {
        private var last = -1
        fun next(): String {
            var i = random.nextInt(ACKNOWLEDGEMENTS.size)
            if (i == last) i = (i + 1) % ACKNOWLEDGEMENTS.size
            last = i
            return ACKNOWLEDGEMENTS[i]
        }
    }
}
