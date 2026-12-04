package ru.azimut.app.core.gpx

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.log.AppLog
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.Waypoint

data class GpxImportResult(
    val outcome: GpxImportOutcome,
    val tracks: List<Track> = emptyList(),
    val waypoints: List<Waypoint> = emptyList(),
)

object GpxImporter {
    /**
     * Export tools name tracks after the date in the device locale: "Wed 10 Jun 2026".
     * Such a name is machine-generated, not user-chosen, and reads as garbage in a
     * Russian UI, so it is replaced with "Трек ДД.ММ ЧЧ:ММ" (from the first point).
     */
    private val GENERATED_DATE_NAME = Regex("^(Mon|Tue|Wed|Thu|Fri|Sat|Sun) \\d{1,2} [A-Z][a-z]{2} \\d{4}")

    fun parse(
        fileName: String,
        xml: String,
        fallbackProfile: String,
        lang: String = "ru",
    ): GpxImportResult {
        val parsed =
            runCatching { Gpx.parseImport(xml, fallbackProfile) }
                .getOrElse {
                    AppLog.error("GpxImport", "Failed to parse $fileName", it)
                    return GpxImportResult(GpxImportOutcome(failed = true))
                }
        val sourceId = stableHash(xml)
        val baseName = fileName.substringBeforeLast('.').trim().ifBlank { "GPX" }
        val tracks =
            parsed.tracks.mapIndexed { index, track ->
                val fallbackName = if (parsed.tracks.size == 1) baseName else "$baseName ${index + 1}"
                val time = track.points.firstOrNull { it.timeMillis > 0 }?.timeMillis ?: track.startedAt
                track.copy(
                    id = "gpx-$sourceId-$index",
                    name = readableName(track.name.ifBlank { fallbackName }, time, lang),
                )
            }
        val waypoints =
            parsed.waypoints.mapIndexed { index, waypoint ->
                waypoint.copy(id = "gpxw-$sourceId-$index")
            }
        return GpxImportResult(
            outcome =
                GpxImportOutcome(
                    tracks = tracks.size,
                    waypoints = waypoints.size,
                    empty = tracks.isEmpty() && waypoints.isEmpty(),
                ),
            tracks = tracks,
            waypoints = waypoints,
        )
    }

    /** True when the name is the locale date template written by an export tool. */
    fun isGeneratedDateName(name: String): Boolean = GENERATED_DATE_NAME.matches(name)

    /** "Трек 10.06 17:35" / "Track 10.06 17:35" — no meaning, but at least readable. */
    fun generatedDateName(
        timeMillis: Long,
        lang: String,
    ): String {
        val dt = Instant.fromEpochMilliseconds(timeMillis).toLocalDateTime(TimeZone.currentSystemDefault())

        fun two(value: Int) = value.toString().padStart(2, '0')
        val prefix = if (lang == "en") "Track " else "Трек "
        return prefix + two(dt.dayOfMonth) + "." + two(dt.monthNumber) + " " + two(dt.hour) + ":" + two(dt.minute)
    }

    /** Generated date names are localized; anything else is a user name and stays as is. */
    fun readableName(
        name: String,
        firstPointMillis: Long,
        lang: String,
    ): String = if (isGeneratedDateName(name)) generatedDateName(firstPointMillis, lang) else name

    private fun stableHash(value: String): String {
        var hash = -0x340d631b7bdddcdbL
        for (char in value) {
            hash = hash xor char.code.toLong()
            hash *= 0x100000001b3L
        }
        return hash.toULong().toString(16)
    }
}
