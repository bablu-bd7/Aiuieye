package com.jarvis.assistant

import android.content.Context
import com.jarvis.assistant.automation.command.CommandExecutor
import com.jarvis.assistant.automation.contacts.ContactResolver
import com.jarvis.assistant.automation.phone.PhoneControlManager
import com.jarvis.assistant.automation.whatsapp.WhatsAppAssistant
import com.jarvis.assistant.automation.youtube.YouTubeAutomationManager
import com.jarvis.assistant.data.memory.MemoryManager
import com.jarvis.assistant.data.preferences.AppPreferences
import com.jarvis.assistant.data.preferences.YouTubePreferences

/**
 * Lightweight singleton bridge so Playlist Part 7's original automation modules
 * (`YouTubeController`, `CommandExecutor`, `WhatsAppAssistant`, `PhoneControlManager`)
 * operate directly inside TONI without replacing TONI's Compose Activity/Application.
 */
class JarvisApp private constructor(context: Context) {
    private val appContext = context.applicationContext

    val appPreferences = AppPreferences(appContext)
    val youTubePreferences = YouTubePreferences(appContext)
    val contactResolver = ContactResolver(appContext)
    val phoneControlManager = PhoneControlManager(appContext, contactResolver)
    val youTubeAutomationManager = YouTubeAutomationManager(appContext, youTubePreferences)
    val whatsAppAssistant = WhatsAppAssistant(appContext, contactResolver)
    val memoryManager = MemoryManager(appContext, appPreferences)
    val commandExecutor = CommandExecutor(
        phoneManager = phoneControlManager,
        youtubeManager = youTubeAutomationManager,
        whatsappAssistant = whatsAppAssistant,
        memoryManager = memoryManager
    )

    companion object {
        @Volatile
        private var _instance: JarvisApp? = null

        val instance: JarvisApp
            get() = checkNotNull(_instance) { "JarvisApp bridge not initialized. Call JarvisApp.ensureInitialized(context)." }

        fun ensureInitialized(context: Context): JarvisApp {
            _instance?.let { return it }
            return synchronized(this) {
                _instance ?: JarvisApp(context).also { _instance = it }
            }
        }
    }
}
