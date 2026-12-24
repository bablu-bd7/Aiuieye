// Adapted from judejulius/jarvis (commit 855bdd0)
// SPDX-License-Identifier: GPL-3.0-only
package com.example.toni.device

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Sensitive action detection and English/Hindi/Hinglish explicit confirmation matching
 * reused from judejulius/jarvis.
 */
object SensitiveActions {
    const val MANUAL = "Please review and complete that action on your phone."

    private val navigationLabels = setOf(
        "search", "back", "home", "menu", "close", "next page", "previous page",
        "खोजें", "वापस", "मेन्यू"
    )

    fun canNavigate(label: String, editable: Boolean): Boolean =
        (editable && !needsConfirmation(label)) || label.trim().lowercase() in navigationLabels

    private val SENSITIVE = Regex(
        """^\s*(send|call|dial|post|tweet|publish|share|reply|pay|transfer|place order|buy now|confirm payment|delete|remove|erase|uninstall|submit)\b""",
        RegexOption.IGNORE_CASE
    )

    private val affirmative = setOf(
        "yes", "yeah", "yep", "yup", "sure", "ok", "okay", "confirm", "confirmed",
        "go ahead", "yes go ahead", "yeah go ahead", "do it", "send it", "ok send it",
        "haan", "han", "ha", "theek hai", "thik hai", "kar do", "bhej do",
        "हाँ", "हां", "ठीक है", "कर दो", "भेज दो", "हां कर दो"
    )

    fun isSearchField(node: AccessibilityNodeInfo): Boolean {
        val hint = if (Build.VERSION.SDK_INT >= 26) node.hintText?.toString().orEmpty() else ""
        val words = listOf(node.viewIdResourceName.orEmpty(), hint, node.contentDescription?.toString().orEmpty())
        return words.any { looksLikeSearch(it) }
    }

    fun looksLikeSearch(text: String): Boolean = SEARCH.containsMatchIn(text)

    private val SEARCH = Regex("""search|query|find|खोज""", RegexOption.IGNORE_CASE)

    fun needsConfirmation(label: String): Boolean = label.isNotBlank() && SENSITIVE.containsMatchIn(label)

    fun isYes(answer: String?): Boolean {
        val normalized = answer?.trim()?.trimEnd('.', '!', '?')?.lowercase()?.replace(Regex("\\s+"), " ")
        return normalized in affirmative
    }
}
