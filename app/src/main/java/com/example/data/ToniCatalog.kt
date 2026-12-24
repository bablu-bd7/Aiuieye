package com.example.data

import com.example.data.models.AccountLink
import com.example.data.models.ProviderOption
import com.example.data.models.SystemReadings

/**
 * Structural app configuration catalogs (all supported AI providers & capability categories).
 * Zero mock user data, zero fake telemetry, zero demo lists.
 */
object ToniCatalog {

    val emptyReadings = SystemReadings()

    val disconnectedAccountSlots = listOf(
        AccountLink("github", "GitHub", "setup")
    )

    val providers = listOf(
        ProviderOption("gemini", "Google Gemini", "Free tier • Live voice & ultra-fast Flash", "gemini-2.5-flash"),
        ProviderOption("groq", "Groq", "Free tier • Fastest cloud inference", "llama-3.3-70b-versatile"),
        ProviderOption("cerebras", "Cerebras", "Free tier • Ultra-fast Llama/Qwen", "llama-3.3-70b"),
        ProviderOption("openai", "OpenAI (ChatGPT)", "Paid by use • GPT & Whisper/TTS", "gpt-4.1-mini"),
        ProviderOption("anthropic", "Anthropic (Claude)", "Paid by use • Native Messages API", "claude-sonnet-4-20250514"),
        ProviderOption("openrouter", "OpenRouter", "Free & paid • 300+ models, 1 key", "openrouter/auto"),
        ProviderOption("deepseek", "DeepSeek", "Paid by use • Chat & Reasoner", "deepseek-chat"),
        ProviderOption("mistral", "Mistral AI", "Free tier available • Fast EU models", "mistral-small-latest"),
        ProviderOption("xai", "xAI (Grok)", "Paid by use • Grok models", "grok-3-mini"),
        ProviderOption("together", "Together AI", "Paid by use • Open-weight cloud", "meta-llama/Llama-3.3-70B-Instruct-Turbo"),
        ProviderOption("fireworks", "Fireworks AI", "Fast serverless open models", "accounts/fireworks/models/llama-v3p3-70b-instruct"),
        ProviderOption("sambanova", "SambaNova", "Fast free/paid Llama cloud", "Meta-Llama-3.3-70B-Instruct"),
        ProviderOption("perplexity", "Perplexity (Sonar)", "Live web-search models", "sonar"),
        ProviderOption("custom", "Local / Custom URL", "Ollama, LM Studio, llama-server, or OpenAI-compatible", "local-model")
    )

    val capabilitiesReversible = listOf(
        "Open apps, websites & YouTube playback",
        "Control brightness, volume, media & flashlight",
        "Search web, contacts & device memory"
    )
    val capabilitiesConsequential = listOf(
        "Send WhatsApp messages & make calls",
        "Tap buttons, type & scroll in apps",
        "Multi-step screen automation"
    )
    val capabilitiesIrreversible = listOf(
        "Delete WhatsApp messages for everyone",
        "Modify protected system settings"
    )
}
