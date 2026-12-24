// Adapted from judejulius/jarvis (commit 855bdd0)
// SPDX-License-Identifier: GPL-3.0-only
package com.example.toni.voice

/**
 * Turns streamed LLM text into clean spoken sentence chunks (supports English & Hindi danda).
 */
class SentenceChunker(private val minLength: Int = 24, private val maxLength: Int = 240) {
    private val buf = StringBuilder()

    fun feed(delta: String): List<String> {
        buf.append(delta)
        val out = ArrayList<String>()
        while (true) {
            val cut = nextCut() ?: break
            val piece = clean(buf.substring(0, cut))
            buf.delete(0, cut)
            if (piece.isNotEmpty()) out += piece
        }
        return out
    }

    fun flush(): String? {
        val piece = clean(buf.toString())
        buf.setLength(0)
        return piece.ifEmpty { null }
    }

    private fun isEnd(c: Char) = c == '.' || c == '!' || c == '?' || c == '।' || c == '\n'

    private fun nextCut(): Int? {
        for (i in buf.indices) {
            if (!isEnd(buf[i])) continue
            val after = buf.getOrNull(i + 1) ?: break
            if (!after.isWhitespace() && buf[i] != '\n') continue
            if (clean(buf.substring(0, i + 1)).length >= minLength || buf[i] == '\n' && i + 1 >= minLength) {
                return i + 1
            }
        }
        if (buf.length > maxLength) {
            val at = (maxLength downTo minLength).firstOrNull { buf[it] == ',' || buf[it] == ';' }
                ?: (maxLength downTo minLength).firstOrNull { buf[it] == ' ' }
            if (at != null) return at + 1
        }
        return null
    }

    private fun clean(s: String): String =
        s.replace(Regex("""[*_`#>]+"""), "").replace(Regex("\\s+"), " ").trim()
}
