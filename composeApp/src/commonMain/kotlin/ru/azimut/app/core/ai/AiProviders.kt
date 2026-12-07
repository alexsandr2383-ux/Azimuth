package ru.azimut.app.core.ai

/**
 * OpenAI-compatible cloud providers. The free ones are presets only: the user still needs a
 * personal API key from that service; nothing is sent until a key is saved.
 */
data class AiProvider(
    val id: String,
    val titleRu: String,
    val titleEn: String,
    val baseUrl: String,
    val model: String,
    val needsFolder: Boolean = false,
    val free: Boolean = false,
    val keyHintRu: String = "",
    val keyHintEn: String = "",
    val keyUrl: String = "",
) {
    fun title(lang: String): String = if (lang == "en") titleEn else titleRu

    fun keyHint(lang: String): String = if (lang == "en") keyHintEn else keyHintRu

    fun secretSlot(): String = "ai-key-$id"
}

object AiProviders {
    val gemini =
        AiProvider(
            id = "gemini",
            titleRu = "Google Gemini (free)",
            titleEn = "Google Gemini (free)",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai/",
            model = "gemini-2.5-flash",
            free = true,
            keyHintRu = "Ключ: aistudio.google.com → Get API key",
            keyUrl = "https://aistudio.google.com/app/apikey",
            keyHintEn = "Key: aistudio.google.com → Get API key",
        )

    val groq =
        AiProvider(
            id = "groq",
            titleRu = "Groq (free)",
            titleEn = "Groq (free)",
            baseUrl = "https://api.groq.com/openai/v1",
            model = "llama-3.3-70b-versatile",
            free = true,
            keyHintRu = "Ключ: console.groq.com → API Keys",
            keyUrl = "https://console.groq.com/keys",
            keyHintEn = "Key: console.groq.com → API Keys",
        )

    val openRouter =
        AiProvider(
            id = "openrouter",
            titleRu = "OpenRouter (free-модели)",
            titleEn = "OpenRouter (free models)",
            baseUrl = "https://openrouter.ai/api/v1",
            model = "meta-llama/llama-3.3-70b-instruct:free",
            free = true,
            keyHintRu = "Ключ: openrouter.ai/keys; модель должна содержать :free",
            keyUrl = "https://openrouter.ai/keys",
            keyHintEn = "Key: openrouter.ai/keys; the model must contain :free",
        )

    val github =
        AiProvider(
            id = "github",
            titleRu = "GitHub Models (free)",
            titleEn = "GitHub Models (free)",
            baseUrl = "https://models.github.ai/inference",
            model = "openai/gpt-4o-mini",
            free = true,
            keyHintRu = "Нужен GitHub PAT: github.com/settings/tokens",
            keyUrl = "https://github.com/settings/tokens",
            keyHintEn = "Needs a GitHub PAT: github.com/settings/tokens",
        )

    val ollama =
        AiProvider(
            id = "ollama",
            titleRu = "Ollama на ПК (локально)",
            titleEn = "Ollama on PC (local)",
            baseUrl = "http://192.168.1.10:11434/v1",
            model = "qwen2.5:7b",
            keyHintRu = "Ключ не нужен; впиши адрес ПК и запусти ollama serve",
            keyHintEn = "No key needed; set the PC address and run ollama serve",
        )

    val yandex =
        AiProvider(
            id = "yandex",
            titleRu = "YandexGPT (платный)",
            titleEn = "YandexGPT (paid)",
            baseUrl = "https://ai.api.cloud.yandex.net/v1",
            model = "yandexgpt/latest",
            needsFolder = true,
            keyHintRu = "Ключ и Folder ID: console.cloud.yandex.ru",
            keyUrl = "https://console.cloud.yandex.ru/",
            keyHintEn = "Key and Folder ID: console.cloud.yandex.ru",
        )

    val custom =
        AiProvider(
            id = "custom",
            titleRu = "Свой OpenAI-совместимый",
            titleEn = "Custom OpenAI-compatible",
            baseUrl = "",
            model = "",
            keyHintRu = "Base URL и модель впиши вручную",
            keyHintEn = "Enter Base URL and model manually",
        )

    val all = listOf(gemini, groq, openRouter, github, ollama, yandex, custom)

    val default: AiProvider = gemini

    fun byId(id: String): AiProvider = all.firstOrNull { it.id == id } ?: default

    /** Key slot for a provider; Ollama accepts any token, so a placeholder is enough. */
    fun keyFor(
        provider: AiProvider,
        stored: String?,
    ): String =
        when {
            !stored.isNullOrBlank() -> stored
            provider.id == ollama.id -> "ollama"
            else -> ""
        }
}
