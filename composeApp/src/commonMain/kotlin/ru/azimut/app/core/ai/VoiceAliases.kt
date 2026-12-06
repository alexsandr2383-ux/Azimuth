package ru.azimut.app.core.ai

import kotlinx.serialization.json.Json
import ru.azimut.app.core.platform.PlatformFiles

/**
 * User-taught voice aliases: a spoken phrase mapped to a fixed [VoiceCommand].
 * Stored as a small JSON file in NavData, edited from the training dialog.
 */
object VoiceAliases {
    private const val FILE = "voice-aliases.json"
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): Map<String, String> {
        val text = PlatformFiles.readText(FILE) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(text) }.getOrDefault(emptyMap())
    }

    fun save(aliases: Map<String, String>) {
        runCatching { PlatformFiles.writeText(FILE, json.encodeToString(aliases)) }
    }
}
