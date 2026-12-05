package ru.azimut.app.core.import

import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.platform.PlatformText

/**
 * OziExplorer waypoint file (`.wpt`): a comma-separated table in windows-1251, one point
 * per line, prefixed by four header lines. Field order (1-based per the Ozi spec):
 * number, name, lat, lon, date, symbol, status, map display, fg, bg, description, …
 * Description may contain commas, so the tail is re-joined; altitude -777 means "none".
 */
object WptReader {
    private const val NO_ALTITUDE = -777.0

    fun parse(
        bytes: ByteArray,
        source: String = "",
    ): List<Waypoint> {
        val text = PlatformText.decodeCp1251(bytes)
        val now = System.currentTimeMillis()
        val result = mutableListOf<Waypoint>()
        var index = 0
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || !line[0].isDigit() || ',' !in line) continue
            val parts = line.split(',')
            if (parts.size < 4) continue
            val lat = parts[2].trim().toDoubleOrNull() ?: continue
            val lon = parts[3].trim().toDoubleOrNull() ?: continue
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
            val name = parts[1].trim().ifBlank { if (ru.azimut.app.core.text.UiLanguage.en) "Point ${index + 1}" else "Точка ${index + 1}" }
            val description = descriptionOf(parts)
            val altitude =
                parts
                    .getOrNull(14)
                    ?.trim()
                    ?.toDoubleOrNull()
                    ?.takeIf { it > NO_ALTITUDE && it in -500.0..9000.0 }
            // geocaching.su writes Ozi symbols 117 (available) and 118 (found) for caches.
            val symbol = parts.getOrNull(5)?.trim()
            val category = if (symbol == "117" || symbol == "118") PoiTypes.CACHE else PoiTypes.OTHER
            result.add(
                Waypoint(
                    // Stable id: re-importing the same file must not duplicate points.
                    id = "wpt-${source.hashCode().toUInt().toString(16)}-$lat-$lon-$index",
                    name = name,
                    description = description,
                    lat = lat,
                    lon = lon,
                    altitude = altitude,
                    createdAt = now,
                    kind = "imported",
                    category = category,
                    isPoi = true,
                ),
            )
            index++
        }
        return result
    }

    /** Field 11 (index 10) is the description; a comma inside it shifts the tail. */
    private fun descriptionOf(parts: List<String>): String {
        if (parts.size <= 10) return ""
        // Full Ozi line: description + 7 tail fields (direction, garmin, proximity,
        // altitude, font size, font style, symbol size).
        return if (parts.size >= 18) {
            parts.subList(10, parts.size - 7).joinToString(",").trim()
        } else {
            parts[10].trim()
        }
    }
}
