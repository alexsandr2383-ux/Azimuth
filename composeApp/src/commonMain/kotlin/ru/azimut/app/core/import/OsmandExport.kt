package ru.azimut.app.core.import

import ru.azimut.app.core.gpx.GpxImporter
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.Waypoint

/**
 * OsmAnd profile export (`.osf`): a zip with `favorites.gpx`, recorded track files and
 * settings. Points and tracks in modern OsmAnd live in its private database, not in
 * public folders, so this archive is the supported way to move them to Azimuth.
 */
object OsmandExport {
    data class Parsed(
        val tracks: List<Track>,
        val waypoints: List<Waypoint>,
    )

    // Only GPX entries are extracted, and the total is capped: an .osf can be a
    // multi-gigabyte archive with maps, which must not be unpacked in memory.
    private const val MAX_TOTAL_BYTES = 32L * 1024 * 1024

    fun parse(
        bytes: ByteArray,
        fallbackProfile: String,
        lang: String = "ru",
    ): Parsed {
        val entries = ZipKml.entries(bytes, MAX_TOTAL_BYTES, setOf("gpx"))
        val tracks = mutableListOf<Track>()
        val points = mutableListOf<Waypoint>()
        for ((name, data) in entries) {
            if (!name.lowercase().endsWith(".gpx")) continue
            val content = data.toString(Charsets.UTF_8)
            val parsed =
                runCatching {
                    GpxImporter.parse(name.substringAfterLast('/'), content, fallbackProfile, lang)
                }.getOrNull() ?: continue
            tracks += parsed.tracks
            points += parsed.waypoints
        }
        return Parsed(tracks, points)
    }
}
