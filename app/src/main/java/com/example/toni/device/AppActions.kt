// Adapted from judejulius/jarvis (commit 855bdd0)
// SPDX-License-Identifier: GPL-3.0-only
package com.example.toni.device

data class ScreenItem(val id: Int, val label: String, val clickable: Boolean)

interface AppAction {
    val packageName: String
    val appName: String
    fun pickResult(items: List<ScreenItem>): ScreenItem?
    fun titleOf(item: ScreenItem): String
}

/**
 * YouTube organic video result selector reused from judejulius/jarvis.
 */
object YouTubeAction : AppAction {
    override val packageName = "com.google.android.youtube"
    override val appName = "YouTube"
    private val DURATION = Regex("""\b\d+\s*(?:hours?|minutes?|seconds?)\b""", RegexOption.IGNORE_CASE)

    private fun score(label: String): Int {
        if (label.isBlank()) return 0
        var s = 0
        if (label.trim().endsWith("play video", ignoreCase = true)) s += 3
        if (DURATION.containsMatchIn(label)) s += 2
        if (label.count { it == '-' } >= 2) s += 1
        return s
    }

    override fun pickResult(items: List<ScreenItem>): ScreenItem? =
        items.firstOrNull { it.clickable && score(it.label) >= 3 && !isSkipped(it.label) }

    private fun isSkipped(label: String): Boolean =
        label.split(" - ").map { it.trim() }.any { part ->
            part.equals("Sponsored", true) || part.equals("Ad", true) || part.equals("Shorts", true) ||
                part.equals("Playlist", true) || part.startsWith("Sponsored", true)
        }

    override fun titleOf(item: ScreenItem): String = item.label.substringBefore(" - ").trim().take(80)

    fun cleanQuery(q: String): String =
        q.trim().replace(Regex("""\s+(?:song|video|gaana|gana|on youtube|youtube par|youtube pe)$""", RegexOption.IGNORE_CASE), "").trim()
}
