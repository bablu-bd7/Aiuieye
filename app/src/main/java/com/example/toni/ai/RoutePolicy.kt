// Adapted from judejulius/jarvis (commit 855bdd0)
// SPDX-License-Identifier: GPL-3.0-only
package com.example.toni.ai

enum class AiMode { AUTO, ONLINE, OFFLINE }

enum class TaskKind { CHAT, PHONE_ACTION, CODE_OR_ANALYSIS }

data class Candidate(val id: String, val local: Boolean)

/**
 * Remembers which providers failed recently so TONI skips failing endpoints briefly
 * with exponential backoff; a single success clears the breaker.
 */
class CircuitBreaker(
    private val now: () -> Long = System::currentTimeMillis,
    private val baseMs: Long = 30_000L,
    private val maxMs: Long = 300_000L
) {
    private class State(var failures: Int = 0, var openUntil: Long = 0L)
    private val states = HashMap<String, State>()

    @Synchronized
    fun isOpen(id: String): Boolean = (states[id]?.openUntil ?: 0L) > now()

    @Synchronized
    fun failure(id: String) {
        val s = states.getOrPut(id) { State() }
        s.failures++
        val backoff = (baseMs shl (s.failures - 1).coerceAtMost(10)).coerceAtMost(maxMs)
        s.openUntil = now() + backoff
    }

    @Synchronized
    fun success(id: String) {
        states.remove(id)
    }
}

/**
 * Hinglish- and complexity-aware cloud/local routing policy reused from judejulius/jarvis.
 */
object RoutePolicy {
    private val CURRENT_INFO = Regex(
        """\b(news|weather|score|scores|price|prices|stock|stocks|today|tonight|tomorrow|yesterday|latest|current|currently|""" +
            """right now|trending|result|results|aaj|kal|abhi|mausam|khabar|samachar|rate)\b"""
    )
    private val COMPLEX = Regex(
        """\b(explain|why|how does|how do|write|code|translate|summari[sz]e|compare|essay|story|poem|""" +
            """difference between|step by step|analy[sz]e|plan|recommend|samjhao|likho)\b"""
    )
    private val HINGLISH = setOf(
        "hai", "hain", "kya", "kaise", "kaisa", "kyun", "kyu", "kaun", "kab", "kahan", "mujhe", "mera", "meri", "mere",
        "batao", "bata", "aap", "tum", "tumhe", "hoon", "nahi", "nahin", "aur", "mein", "karo", "kitna", "kitne", "kuch",
        "hota", "hoti", "sakte", "sakta", "chahiye"
    )

    fun preferLocalForChat(text: String): Boolean {
        val t = text.lowercase().trim()
        if (t.isEmpty()) return true
        if (t.any { it in '\u0900'..'\u097F' }) return false
        val words = t.split(Regex("\\s+"))
        if (words.size > 14) return false
        if (CURRENT_INFO.containsMatchIn(t) || COMPLEX.containsMatchIn(t)) return false
        if (words.count { it.trim(',', '.', '?', '!') in HINGLISH } >= 2) return false
        return true
    }

    fun order(
        candidates: List<Candidate>,
        mode: AiMode,
        online: Boolean,
        kind: TaskKind,
        text: String,
        privacyLocalOnly: Boolean = false,
        breaker: CircuitBreaker? = null
    ): List<Candidate> {
        if (candidates.isEmpty()) return emptyList()
        val local = candidates.filter { it.local }
        val cloud = candidates.filter { !it.local }
        val ordered = when {
            privacyLocalOnly && local.isNotEmpty() -> local
            mode == AiMode.OFFLINE -> local
            mode == AiMode.ONLINE -> if (online) cloud + local else local.ifEmpty { cloud }
            else -> {
                if (!online) {
                    local.ifEmpty { cloud }
                } else if (kind == TaskKind.CHAT && preferLocalForChat(text) && local.isNotEmpty()) {
                    local + cloud
                } else {
                    cloud + local
                }
            }
        }
        if (breaker == null) return ordered
        return ordered.filterNot { breaker.isOpen(it.id) } + ordered.filter { breaker.isOpen(it.id) }
    }
}
