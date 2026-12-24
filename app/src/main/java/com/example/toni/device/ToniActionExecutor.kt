package com.example.toni.device

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.jarvis.assistant.JarvisApp
import com.jarvis.assistant.automation.accessibility.JarvisAccessibilityService
import com.jarvis.assistant.automation.command.CommandParser
import com.jarvis.assistant.automation.command.JarvisCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

enum class ToniPermissionKind(
    val title: String,
    val manifestPermission: String? = null,
    val isSpecialSettings: Boolean = false
) {
    MIC("Microphone permission", Manifest.permission.RECORD_AUDIO),
    CONTACTS("Contacts permission", Manifest.permission.READ_CONTACTS),
    CALL_PHONE("Phone call permission", Manifest.permission.CALL_PHONE),
    CAMERA("Camera / Flashlight permission", Manifest.permission.CAMERA),
    WRITE_SETTINGS("Modify brightness setting", isSpecialSettings = true),
    OVERLAY("Display over other apps", isSpecialSettings = true),
    ACCESSIBILITY("Device Automation (Accessibility)", isSpecialSettings = true)
}

sealed interface DeviceActionOutcome {
    data object NotHandled : DeviceActionOutcome
    data class Done(val reply: String) : DeviceActionOutcome
    data class NeedsPermission(
        val kind: ToniPermissionKind,
        val reason: String,
        val retryCommand: String?
    ) : DeviceActionOutcome
    data class NeedsApproval(val message: String, val detail: String, val pendingAction: () -> String) : DeviceActionOutcome
}

data class AiActionResult(
    val cleanText: String,
    val actionSummary: String?,
    val missingPermission: ToniPermissionKind? = null,
    val permissionReason: String? = null
)

/**
 * Unified automation bridge powered directly by techgptx/Playlist Part 7's ORIGINAL backend:
 *  - CommandParser (English + Hindi + Hinglish + Indian languages)
 *  - CommandExecutor + PhoneControlManager (flashlight, brightness, volume, calls, URLs, web, apps)
 *  - WhatsAppAssistant (messages, drafts, disambiguation, calls, delete)
 *  - YouTubeController & YouTubeAutomationManager (direct playback, subscribe, fullscreen, media)
 *  - JarvisAccessibilityService (back, home, recents, scroll, tap, type, screen read)
 *  - MemoryManager (remember/forget/recall)
 *
 * Emits DeviceActionOutcome.NeedsPermission so TONI immediately pops the exact runtime dialog
 * or one-tap Settings card on screen whenever an automation needs a missing permission.
 * Also supports a forgiving `[[ACTION:{...}]]` protocol across ALL cloud providers, gateways,
 * and tiny on-device GGUF models.
 */
class ToniActionExecutor(
    private val context: Context,
    private val playlist: JarvisApp = JarvisApp.ensureInitialized(context)
) {

    fun isPermissionGranted(kind: ToniPermissionKind): Boolean = when (kind) {
        ToniPermissionKind.MIC,
        ToniPermissionKind.CONTACTS,
        ToniPermissionKind.CALL_PHONE,
        ToniPermissionKind.CAMERA -> {
            val perm = kind.manifestPermission ?: return true
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
        ToniPermissionKind.WRITE_SETTINGS ->
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(context)
        ToniPermissionKind.OVERLAY ->
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        ToniPermissionKind.ACCESSIBILITY ->
            JarvisAccessibilityService.instance != null
    }

    fun openPermissionSettings(kind: ToniPermissionKind) {
        val intent = when (kind) {
            ToniPermissionKind.WRITE_SETTINGS -> Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
            ToniPermissionKind.OVERLAY -> Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            ToniPermissionKind.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            else -> Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openAccessibilitySettings() = openPermissionSettings(ToniPermissionKind.ACCESSIBILITY)

    /**
     * Direct zero-LLM fast path (<50 ms) using Playlist Part 7's CommandParser & CommandExecutor.
     * Works 100% offline AND online with ANY provider/gateway/local model.
     */
    suspend fun tryExecuteSuspend(rawCommand: String): DeviceActionOutcome = withContext(Dispatchers.Main) {
        val cmd = rawCommand.trim()
        val lower = cmd.lowercase(Locale.ROOT)
        if (lower.isEmpty()) return@withContext DeviceActionOutcome.NotHandled

        // Explicit voice requests to open/grant a specific permission
        detectDirectPermissionRequest(lower)?.let { kind ->
            return@withContext if (isPermissionGranted(kind)) {
                DeviceActionOutcome.Done("${kind.title} is already enabled.")
            } else {
                DeviceActionOutcome.NeedsPermission(
                    kind = kind,
                    reason = "${kind.title} on karne ke liye tap karo.",
                    retryCommand = null
                )
            }
        }

        // Skip internal UI mode switches so Talk/Chat never jumps to Menu
        if (lower.contains("mode") && (lower.contains("talk") || lower.contains("chat") || lower.contains("menu"))) {
            return@withContext DeviceActionOutcome.NotHandled
        }

        // 1. Original Playlist Part 7 CommandParser (high precision, English + Hindi/Hinglish + Indian langs)
        val parsed = CommandParser.parse(
            input = cmd,
            isAwaitingConfirmation = playlist.whatsAppAssistant.hasPendingDraft(),
            isAwaitingDisambiguation = playlist.whatsAppAssistant.isAwaitingDisambiguation()
        )
        if (parsed.command != null && parsed.confidence >= 0.90f) {
            missingPermissionFor(parsed.command)?.let { missing ->
                return@withContext DeviceActionOutcome.NeedsPermission(
                    kind = missing,
                    reason = permissionReasonFor(missing),
                    retryCommand = cmd
                )
            }
            val reply = runCatching { playlist.commandExecutor.execute(parsed.command) }
                .getOrElse { "Action failed: ${it.message}" }
            return@withContext DeviceActionOutcome.Done(reply)
        }

        // 2. Extra accessibility navigation & system shortcuts (via Playlist's JarvisAccessibilityService)
        val acc = JarvisAccessibilityService.instance
        when {
            lower == "go back" || lower == "back" || lower == "peeche jao" || lower == "wapas jao" -> {
                if (acc == null) return@withContext needsAccessibility(cmd)
                return@withContext DeviceActionOutcome.Done(
                    if (acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) "Went back." else "Could not go back."
                )
            }
            lower == "go home" || lower == "home" || lower == "home screen" -> {
                if (acc == null) return@withContext needsAccessibility(cmd)
                return@withContext DeviceActionOutcome.Done(
                    if (acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)) "Returned to Home screen." else "Could not go home."
                )
            }
            lower == "recents" || lower == "recent apps" -> {
                if (acc == null) return@withContext needsAccessibility(cmd)
                return@withContext DeviceActionOutcome.Done(
                    if (acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)) "Opened recent apps." else "Could not open recents."
                )
            }
            lower.contains("scroll down") || lower.contains("neeche scroll") -> {
                if (acc == null) return@withContext needsAccessibility(cmd)
                return@withContext DeviceActionOutcome.Done(if (acc.performSmartScroll("down")) "Scrolled down." else "Could not scroll down.")
            }
            lower.contains("scroll up") || lower.contains("upar scroll") -> {
                if (acc == null) return@withContext needsAccessibility(cmd)
                return@withContext DeviceActionOutcome.Done(if (acc.performSmartScroll("up")) "Scrolled up." else "Could not scroll up.")
            }
            lower.contains("skip ad") -> {
                if (acc == null) return@withContext needsAccessibility(cmd)
                return@withContext DeviceActionOutcome.Done(if (acc.skipAd()) "Skipped ad." else "No skip ad button found.")
            }
            lower.contains("like video") || lower == "like this video" -> {
                if (acc == null) return@withContext needsAccessibility(cmd)
                return@withContext DeviceActionOutcome.Done(if (acc.likeVideo()) "Liked the video." else "Could not find like button.")
            }
            lower.contains("open wifi settings") || lower.contains("wifi settings") -> {
                openSettingsScreen(Settings.ACTION_WIFI_SETTINGS)
                return@withContext DeviceActionOutcome.Done("Opening Wi-Fi settings.")
            }
            lower.contains("open bluetooth settings") || lower.contains("bluetooth settings") -> {
                openSettingsScreen(Settings.ACTION_BLUETOOTH_SETTINGS)
                return@withContext DeviceActionOutcome.Done("Opening Bluetooth settings.")
            }
            lower.contains("open android settings") || lower.contains("phone settings") -> {
                openSettingsScreen(Settings.ACTION_SETTINGS)
                return@withContext DeviceActionOutcome.Done("Opening Android Settings.")
            }
            lower.startsWith("tap ") || lower.startsWith("click ") -> {
                val label = cmd.substringAfter(' ').trim()
                if (label.isNotBlank()) {
                    if (acc == null) return@withContext needsAccessibility(cmd)
                    val ok = acc.clickNodeWithText(label)
                    return@withContext DeviceActionOutcome.Done(if (ok) "Tapped $label." else "Could not find \"$label\" on screen.")
                }
            }
            lower.startsWith("type ") -> {
                val text = cmd.substringAfter(' ').trim()
                if (text.isNotBlank()) {
                    if (acc == null) return@withContext needsAccessibility(cmd)
                    val ok = acc.smartTypeText(text, submit = false)
                    return@withContext DeviceActionOutcome.Done(if (ok) "Typed \"$text\"." else "No active text field found.")
                }
            }
            lower.contains("read screen") || lower.contains("screen pe kya hai") || lower.contains("what is on screen") -> {
                if (acc == null) return@withContext needsAccessibility(cmd)
                val text = collectScreenText(acc)
                return@withContext DeviceActionOutcome.Done(text.take(400).ifBlank { "Screen text is empty." })
            }
        }

        // 3. Direct Hinglish/English fallback for "open <app>"
        Regex("""^(?:open|launch|start|kholo|khol do)\s+(.+)$""", RegexOption.IGNORE_CASE).find(cmd)?.let { m ->
            val target = m.groupValues[1].trim()
            val tLower = target.lowercase(Locale.ROOT)
            if (tLower !in setOf("mode", "menu", "controls", "cockpit", "settings")) {
                val res = playlist.phoneControlManager.openApp(target)
                if (!res.contains("not found", ignoreCase = true) && !res.contains("could not", ignoreCase = true)) {
                    return@withContext DeviceActionOutcome.Done(res)
                }
            }
        }

        DeviceActionOutcome.NotHandled
    }

    private fun detectDirectPermissionRequest(lower: String): ToniPermissionKind? {
        val asksPerm = lower.contains("permission") || lower.contains("access") || lower.contains("enable ") ||
            lower.contains("on karo") || lower.contains("allow ") || lower.contains("grant ")
        if (!asksPerm) return null
        return when {
            lower.contains("accessibility") || lower.contains("automation") -> ToniPermissionKind.ACCESSIBILITY
            lower.contains("contact") -> ToniPermissionKind.CONTACTS
            lower.contains("call") || lower.contains("phone") -> ToniPermissionKind.CALL_PHONE
            lower.contains("camera") || lower.contains("flash") || lower.contains("torch") -> ToniPermissionKind.CAMERA
            lower.contains("brightness") || lower.contains("write settings") -> ToniPermissionKind.WRITE_SETTINGS
            lower.contains("overlay") || lower.contains("display over") -> ToniPermissionKind.OVERLAY
            lower.contains("mic") || lower.contains("microphone") -> ToniPermissionKind.MIC
            else -> null
        }
    }

    private fun missingPermissionFor(cmd: JarvisCommand): ToniPermissionKind? = when (cmd) {
        is JarvisCommand.PhoneCall -> when {
            !isPermissionGranted(ToniPermissionKind.CALL_PHONE) -> ToniPermissionKind.CALL_PHONE
            !isPhoneNumber(cmd.contactOrNumber) && !isPermissionGranted(ToniPermissionKind.CONTACTS) -> ToniPermissionKind.CONTACTS
            else -> null
        }
        is JarvisCommand.WhatsAppMessage ->
            if (!isPhoneNumber(cmd.contact) && !isPermissionGranted(ToniPermissionKind.CONTACTS)) ToniPermissionKind.CONTACTS else null
        is JarvisCommand.WhatsAppCall ->
            if (!isPhoneNumber(cmd.contact) && !isPermissionGranted(ToniPermissionKind.CONTACTS)) ToniPermissionKind.CONTACTS else null
        is JarvisCommand.Flash ->
            if (!isPermissionGranted(ToniPermissionKind.CAMERA)) ToniPermissionKind.CAMERA else null
        is JarvisCommand.Brightness ->
            if (!isPermissionGranted(ToniPermissionKind.WRITE_SETTINGS)) ToniPermissionKind.WRITE_SETTINGS else null
        is JarvisCommand.SubscribeChannel,
        is JarvisCommand.ToggleFullscreen,
        is JarvisCommand.WhatsAppDeleteMessage ->
            if (!isPermissionGranted(ToniPermissionKind.ACCESSIBILITY)) ToniPermissionKind.ACCESSIBILITY else null
        else -> null
    }

    private fun needsAccessibility(retryCommand: String): DeviceActionOutcome.NeedsPermission =
        DeviceActionOutcome.NeedsPermission(
            kind = ToniPermissionKind.ACCESSIBILITY,
            reason = permissionReasonFor(ToniPermissionKind.ACCESSIBILITY),
            retryCommand = retryCommand
        )

    private fun permissionReasonFor(kind: ToniPermissionKind): String = when (kind) {
        ToniPermissionKind.MIC -> "Sunne ke liye Microphone permission chahiye. Screen par Allow karo."
        ToniPermissionKind.CONTACTS -> "Contact dhoondhne ke liye Contacts permission chahiye. Screen par Allow karo."
        ToniPermissionKind.CALL_PHONE -> "Direct call lagane ke liye Phone permission chahiye. Screen par Allow karo."
        ToniPermissionKind.CAMERA -> "Flashlight/Torch control ke liye Camera permission chahiye. Screen par Allow karo."
        ToniPermissionKind.WRITE_SETTINGS -> "Brightness badalne ke liye Modify System Settings on karo."
        ToniPermissionKind.OVERLAY -> "Background automation ke liye Display Over Apps on karo."
        ToniPermissionKind.ACCESSIBILITY -> "App tap, scroll, WhatsApp send aur YouTube control ke liye Accessibility on karo."
    }

    private fun isPhoneNumber(text: String): Boolean {
        val cleaned = text.replace(Regex("[+\\s\\-()]"), "")
        return cleaned.length >= 6 && cleaned.all { it.isDigit() }
    }

    /**
     * Forgiving action parser for ALL cloud API providers, custom gateways, and tiny local GGUF models.
     * Supports `[[ACTION:{...}]]`, unclosed `[[ACTION:{...}`, and bare `ACTION: {...}`.
     */
    suspend fun extractAndExecuteAiAction(rawReply: String): AiActionResult = withContext(Dispatchers.Main) {
        val tagRegex = Regex(
            """(?:\[\[\s*ACTION\s*:\s*(\{.*?\})\s*\]\]|\[\[\s*ACTION\s*:\s*(\{[^\]\n]+\})|^\s*ACTION\s*:\s*(\{[^\n]+\})\s*$)""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL, RegexOption.MULTILINE)
        )
        val matches = tagRegex.findAll(rawReply).toList()
        if (matches.isEmpty()) {
            return@withContext AiActionResult(stripLeakedActionMarkers(rawReply), null)
        }
        val cleanText = stripLeakedActionMarkers(tagRegex.replace(rawReply, ""))
        val summaries = ArrayList<String>()
        var missingPerm: ToniPermissionKind? = null
        var permReason: String? = null

        for (m in matches) {
            val rawJson = m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { m.groupValues[3] }
            val normalizedJson = rawJson
                .replace("'", "\"")
                .replace(Regex(",\\s*\\}"), "}")
                .trim()
            val obj = runCatching { JSONObject(normalizedJson) }.getOrNull() ?: continue
            val (resultText, needed) = executeJsonAction(obj)
            if (needed != null && missingPerm == null) {
                missingPerm = needed
                permReason = permissionReasonFor(needed)
            }
            if (resultText.isNotBlank()) summaries += resultText
        }
        AiActionResult(
            cleanText = cleanText.ifBlank { summaries.joinToString(" ") },
            actionSummary = summaries.joinToString(" • ").takeIf { it.isNotBlank() },
            missingPermission = missingPerm,
            permissionReason = permReason
        )
    }

    fun stripLeakedActionMarkers(text: String): String =
        text.replace(Regex("""\[\[\s*ACTION\s*:[\s\S]*?(?:\]\]|$)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()

    private suspend fun executeJsonAction(obj: JSONObject): Pair<String, ToniPermissionKind?> {
        val rawCmd = obj.optString("cmd").trim().lowercase(Locale.ROOT)
        val cmd = when (rawCmd) {
            "app", "launch", "launch_app" -> "open_app"
            "browse", "url", "website" -> "open_url"
            "google", "search", "web_search" -> "search_web"
            "youtube", "youtube_play", "play_song" -> "play_youtube"
            "torch", "flashlight" -> "flash"
            "dial", "phone", "phone_call" -> "call"
            "whatsapp", "msg", "send_whatsapp", "message" -> "whatsapp_message"
            "wa_call" -> "whatsapp_call"
            else -> rawCmd
        }
        val exec = playlist.commandExecutor
        val phone = playlist.phoneControlManager
        val acc = JarvisAccessibilityService.instance

        return when (cmd) {
            "open_app" -> phone.openApp(obj.optString("name", obj.optString("app"))) to null
            "open_url" -> phone.openUrl(obj.optString("url")) to null
            "search_web" -> exec.execute(JarvisCommand.SearchWeb(obj.optString("query"))) to null
            "play_youtube" -> exec.execute(JarvisCommand.PlayYouTube(obj.optString("query"))) to null
            "search_youtube" -> exec.execute(JarvisCommand.SearchYouTube(obj.optString("query"))) to null
            "youtube_subscribe" -> {
                if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
                else exec.execute(JarvisCommand.SubscribeChannel) to null
            }
            "youtube_fullscreen" -> {
                if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
                else exec.execute(JarvisCommand.ToggleFullscreen) to null
            }
            "flash" -> {
                if (!isPermissionGranted(ToniPermissionKind.CAMERA)) {
                    permissionReasonFor(ToniPermissionKind.CAMERA) to ToniPermissionKind.CAMERA
                } else {
                    exec.execute(JarvisCommand.Flash(obj.optBoolean("enabled", true))) to null
                }
            }
            "brightness" -> {
                if (!isPermissionGranted(ToniPermissionKind.WRITE_SETTINGS)) {
                    permissionReasonFor(ToniPermissionKind.WRITE_SETTINGS) to ToniPermissionKind.WRITE_SETTINGS
                } else if (obj.has("delta")) {
                    exec.execute(JarvisCommand.Brightness(0, isRelative = true, delta = obj.optInt("delta"))) to null
                } else {
                    exec.execute(JarvisCommand.Brightness(obj.optInt("level", 50))) to null
                }
            }
            "volume" -> {
                if (obj.has("delta")) exec.execute(JarvisCommand.Volume(0, isRelative = true, delta = obj.optInt("delta"))) to null
                else exec.execute(JarvisCommand.Volume(obj.optInt("level", 50))) to null
            }
            "call" -> {
                val target = obj.optString("contact", obj.optString("number"))
                when {
                    !isPermissionGranted(ToniPermissionKind.CALL_PHONE) ->
                        permissionReasonFor(ToniPermissionKind.CALL_PHONE) to ToniPermissionKind.CALL_PHONE
                    !isPhoneNumber(target) && !isPermissionGranted(ToniPermissionKind.CONTACTS) ->
                        permissionReasonFor(ToniPermissionKind.CONTACTS) to ToniPermissionKind.CONTACTS
                    else -> exec.execute(JarvisCommand.PhoneCall(target)) to null
                }
            }
            "whatsapp_message" -> {
                val target = obj.optString("contact")
                if (!isPhoneNumber(target) && !isPermissionGranted(ToniPermissionKind.CONTACTS)) {
                    permissionReasonFor(ToniPermissionKind.CONTACTS) to ToniPermissionKind.CONTACTS
                } else {
                    exec.execute(JarvisCommand.WhatsAppMessage(target, obj.optString("message"))) to null
                }
            }
            "whatsapp_call" -> {
                val target = obj.optString("contact")
                if (!isPhoneNumber(target) && !isPermissionGranted(ToniPermissionKind.CONTACTS)) {
                    permissionReasonFor(ToniPermissionKind.CONTACTS) to ToniPermissionKind.CONTACTS
                } else {
                    exec.execute(JarvisCommand.WhatsAppCall(target, obj.optBoolean("video", false))) to null
                }
            }
            "whatsapp_delete" -> {
                if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
                else exec.execute(JarvisCommand.WhatsAppDeleteMessage(obj.optString("contact").ifBlank { null }, obj.optBoolean("for_everyone", false))) to null
            }
            "pause_media" -> exec.execute(JarvisCommand.PauseMedia) to null
            "resume_media", "play_media" -> exec.execute(JarvisCommand.ResumeMedia) to null
            "next_media" -> exec.execute(JarvisCommand.NextMedia) to null
            "previous_media" -> exec.execute(JarvisCommand.PreviousMedia) to null
            "remember" -> exec.execute(JarvisCommand.Remember(obj.optString("text"))) to null
            "forget" -> exec.execute(JarvisCommand.Forget(obj.optString("query"))) to null
            "what_remember" -> exec.execute(JarvisCommand.WhatDoYouRemember) to null
            "back" -> if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
            else (if (acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) "Went back." else "Could not go back.") to null
            "home" -> if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
            else (if (acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)) "Went home." else "Could not go home.") to null
            "scroll_down" -> if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
            else (if (acc.performSmartScroll("down")) "Scrolled down." else "Could not scroll.") to null
            "scroll_up" -> if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
            else (if (acc.performSmartScroll("up")) "Scrolled up." else "Could not scroll.") to null
            "skip_ad" -> if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
            else (if (acc.skipAd()) "Skipped ad." else "No skip ad button.") to null
            "like_video" -> if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
            else (if (acc.likeVideo()) "Liked video." else "Could not like video.") to null
            "tap" -> {
                val label = obj.optString("label", obj.optString("text"))
                if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
                else (if (acc.clickNodeWithText(label)) "Tapped $label." else "Could not tap $label.") to null
            }
            "type" -> {
                val text = obj.optString("text")
                if (acc == null) permissionReasonFor(ToniPermissionKind.ACCESSIBILITY) to ToniPermissionKind.ACCESSIBILITY
                else (if (acc.smartTypeText(text, submit = false)) "Typed text." else "No active field to type into.") to null
            }
            else -> "" to null
        }
    }

    private fun collectScreenText(acc: JarvisAccessibilityService): String {
        val root = acc.getActiveRootNode() ?: return ""
        val out = ArrayList<String>()
        fun walk(node: android.view.accessibility.AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 12 || out.size >= 40) return
            val t = node.text?.toString()?.trim().orEmpty()
            val d = node.contentDescription?.toString()?.trim().orEmpty()
            if (t.isNotBlank() && out.lastOrNull() != t) out += t
            else if (d.isNotBlank() && out.lastOrNull() != d) out += d
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        walk(root, 0)
        return out.joinToString(", ")
    }

    fun automationToolPrompt(compact: Boolean): String = if (compact) {
        """
        Phone automation is ENABLED. Emit ONE tag for actions:
        [[ACTION:{"cmd":"open_app","name":"WhatsApp"}]]
        cmds: open_app(name),open_url(url),search_web(query),play_youtube(query),flash(enabled),volume(level/delta),brightness(level/delta),call(contact),whatsapp_message(contact,message),whatsapp_call(contact,video),pause_media,resume_media,next_media,previous_media,remember(text),back,home,scroll_down,scroll_up,tap(label),type(text).
        Reply very briefly. Never refuse phone actions.
        """.trimIndent()
    } else {
        """
        [ANDROID AUTOMATION — ENABLED FOR ALL MODELS]:
        Never say "I cannot control your phone" or "I don't have access".
        Reply in 1 short sentence and append exact tag(s): [[ACTION:{"cmd":"..."}]]
        cmds: open_app(name), open_url(url), search_web(query), play_youtube(query), search_youtube(query), youtube_subscribe, youtube_fullscreen, skip_ad, like_video, flash(enabled), brightness(level|delta), volume(level|delta), call(contact), whatsapp_message(contact,message), whatsapp_call(contact,video), whatsapp_delete(contact,for_everyone), pause_media, resume_media, next_media, previous_media, remember(text), forget(query), back, home, scroll_down, scroll_up, tap(label), type(text).
        No markdown or asterisks.
        """.trimIndent()
    }

    private fun openSettingsScreen(action: String) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
