// Adapted from fazakis/magicphone (commit a3a0293) & judejulius/jarvis (commit 855bdd0)
// Copyright 2026 Nikos Fazakis. SPDX-License-Identifier: MIT OR Apache-2.0
package com.example.toni.device

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

data class ScreenNodeSnapshot(
    val id: String,
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val editable: Boolean,
    val clickable: Boolean,
    val scrollable: Boolean,
    val bounds: Rect
) {
    val label: String get() = text.ifBlank { contentDescription }.trim()
}

/**
 * Android Accessibility Service for TONI device control.
 * Supports reading visible elements, tapping, scrolling, typing, and global navigation.
 * Enforces protected-package guards and never bypasses Android security prompts.
 */
class ToniAccessibilityService : AccessibilityService() {

    private var cachedNodes: Map<String, AccessibilityNodeInfo> = emptyMap()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        cachedNodes = emptyMap()
        super.onDestroy()
    }

    fun foregroundPackage(): String = rootInActiveWindow?.packageName?.toString().orEmpty()

    fun isProtectedPackage(pkg: String): Boolean =
        pkg == "android" ||
            pkg == "com.android.systemui" ||
            pkg.contains("permissioncontroller") ||
            pkg.contains("packageinstaller") ||
            pkg == "com.android.settings" ||
            pkg.endsWith(".settings")

    fun inspectScreen(maxNodes: Int = 80): List<ScreenNodeSnapshot> {
        val root = rootInActiveWindow ?: return emptyList()
        val out = ArrayList<ScreenNodeSnapshot>()
        val nodeMap = LinkedHashMap<String, AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || out.size >= maxNodes) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val txt = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val vid = node.viewIdResourceName.orEmpty()
            if (txt.isNotBlank() || desc.isNotBlank() || node.isClickable || node.isEditable || node.isScrollable) {
                val id = "n${out.size}"
                nodeMap[id] = node
                out += ScreenNodeSnapshot(
                    id = id,
                    text = txt,
                    contentDescription = desc,
                    viewId = vid,
                    editable = node.isEditable,
                    clickable = node.isClickable,
                    scrollable = node.isScrollable,
                    bounds = rect
                )
            }
            for (i in 0 until node.childCount) {
                if (out.size >= maxNodes) break
                walk(node.getChild(i))
            }
        }
        walk(root)
        cachedNodes = nodeMap
        return out
    }

    fun readScreenSummary(maxLines: Int = 20): String {
        val nodes = inspectScreen(maxNodes = 90)
        if (nodes.isEmpty()) return "Screen content is unavailable."
        val lines = nodes.mapNotNull { it.label.takeIf { s -> s.isNotBlank() } }
            .distinct()
            .take(maxLines)
        return if (lines.isEmpty()) "No readable text found on this screen."
        else lines.joinToString("\n")
    }

    fun tapByLabel(query: String): Result<String> {
        val q = query.trim()
        if (q.isEmpty()) return Result.failure(IllegalArgumentException("Empty tap target"))
        val nodes = inspectScreen()
        val match = nodes.firstOrNull { it.label.equals(q, ignoreCase = true) }
            ?: nodes.firstOrNull { it.label.contains(q, ignoreCase = true) }
            ?: return Result.failure(IllegalStateException("Could not find \"$q\" on screen."))
        if (SensitiveActions.needsConfirmation(match.label)) {
            return Result.failure(SecurityException("CONFIRM_REQUIRED:${match.label}"))
        }
        val info = cachedNodes[match.id]
            ?: return Result.failure(IllegalStateException("Target node is stale."))
        return if (clickNodeOrParent(info)) {
            Result.success("Tapped ${match.label.ifBlank { "element" }}.")
        } else {
            val cx = match.bounds.exactCenterX()
            val cy = match.bounds.exactCenterY()
            if (cx > 0f && cy > 0f && dispatchTap(cx, cy)) {
                Result.success("Tapped ${match.label.ifBlank { "element" }}.")
            } else {
                Result.failure(IllegalStateException("Tap gesture failed."))
            }
        }
    }

    fun typeText(text: String, targetHint: String? = null): Result<String> {
        val nodes = inspectScreen()
        val target = if (!targetHint.isNullOrBlank()) {
            nodes.firstOrNull { it.editable && it.label.contains(targetHint, ignoreCase = true) }
                ?: nodes.firstOrNull { it.editable && it.viewId.contains(targetHint, ignoreCase = true) }
                ?: nodes.firstOrNull { it.editable }
        } else {
            nodes.firstOrNull { node ->
                val info = cachedNodes[node.id]
                node.editable && info != null && SensitiveActions.isSearchField(info)
            } ?: nodes.firstOrNull { it.editable }
        } ?: return Result.failure(IllegalStateException("No editable text field found on screen."))

        val info = cachedNodes[target.id]
            ?: return Result.failure(IllegalStateException("Text field became stale."))
        info.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = info.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) Result.success("Typed \"$text\".")
        else Result.failure(IllegalStateException("Could not enter text."))
    }

    fun scroll(forward: Boolean): Boolean {
        val nodes = inspectScreen()
        val scrollable = nodes.firstOrNull { it.scrollable }
        if (scrollable != null) {
            val info = cachedNodes[scrollable.id]
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (info?.performAction(action) == true) return true
        }
        val dm = resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val startY = if (forward) dm.heightPixels * 0.72f else dm.heightPixels * 0.28f
        val endY = if (forward) dm.heightPixels * 0.28f else dm.heightPixels * 0.72f
        return dispatchSwipe(cx, startY, cx, endY)
    }

    fun navigateGlobal(action: Int): Boolean = performGlobalAction(action)

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            cur = cur.parent
            depth++
        }
        return false
    }

    private fun dispatchTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    companion object {
        @Volatile var instance: ToniAccessibilityService? = null
            private set

        fun isConnected(): Boolean = instance != null

        fun isEnabledInSettings(context: Context): Boolean {
            val expected = "${context.packageName}/${ToniAccessibilityService::class.java.name}"
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }
}
