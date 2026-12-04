package ru.azimut.app

import java.io.File

/**
 * Remembers the desktop window size and position between launches: the app used to open
 * maximized every time, which is wrong on multi-monitor setups and for a window the user
 * has already arranged.
 */
internal object WindowStateStore {
    data class Saved(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val maximized: Boolean,
    )

    private fun file(): File? =
        runCatching {
            val home = System.getProperty("user.home") ?: return null
            File(home, "Documents/Azimut/NavData/window.json")
        }.getOrNull()

    fun load(): Saved? =
        runCatching {
            val f = file() ?: return null
            if (!f.isFile) return null
            val text = f.readText(Charsets.UTF_8).trim()
            if (text.isEmpty()) return null
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val obj = json.parseToJsonElement(text).let { it as? kotlinx.serialization.json.JsonObject } ?: return null

            fun int(key: String): Int? =
                (obj[key] as? kotlinx.serialization.json.JsonPrimitive)
                    ?.content
                    ?.toDoubleOrNull()
                    ?.toInt()
            val w = int("width") ?: return null
            val h = int("height") ?: return null
            if (w < 400 || h < 300) return null
            Saved(int("x") ?: 0, int("y") ?: 0, w, h, obj["maximized"]?.toString() == "true")
        }.getOrNull()

    fun save(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        maximized: Boolean,
    ) {
        runCatching {
            val f = file() ?: return
            f.parentFile?.mkdirs()
            f.writeText(
                """{"x":$x,"y":$y,"width":$width,"height":$height,"maximized":$maximized}""",
                Charsets.UTF_8,
            )
        }
    }
}
