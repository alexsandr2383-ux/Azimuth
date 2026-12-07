package ru.azimut.app.core.gpx

import kotlin.time.Clock
import kotlin.time.Instant
import ru.azimut.app.core.log.AppLog
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.KIND_TRACK
import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.model.formatFixed
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.distanceMeters

data class ParsedGpx(
    val tracks: List<Track>,
    val waypoints: List<Waypoint>,
)

data class GpxImportOutcome(
    val tracks: Int = 0,
    val waypoints: Int = 0,
    val empty: Boolean = false,
    val failed: Boolean = false,
)

private class RawPoint(
    val lat: Double,
    val lon: Double,
    val segStart: Boolean = false,
) {
    var altitude: Double? = null
    var timeMillis: Long = 0L
    var accuracy: Float? = null
    var speed: Float? = null
    var bearing: Float? = null
    var susanin: Boolean = false
    var trail: Boolean = false

    fun assign(
        name: String,
        value: String,
    ) {
        when (name) {
            "ele" -> altitude = value.toDoubleOrNull()
            "time" -> timeMillis = parseIso(value)
            "accuracy" -> accuracy = value.toFloatOrNull()
            "speed" -> speed = value.toFloatOrNull()
            "bearing" -> bearing = value.toFloatOrNull()
            "susanin" -> susanin = value.equals("true", ignoreCase = true)
            "trail" -> trail = value.equals("true", ignoreCase = true) || value == "1"
        }
    }

    fun toTrackPoint() =
        TrackPoint(
            lat = lat,
            lon = lon,
            altitude = altitude,
            timeMillis = timeMillis,
            accuracy = accuracy,
            speed = speed,
            bearing = bearing,
            susanin = susanin,
            trail = trail,
            segStart = segStart,
        )

    fun toGeoPoint() = GeoPoint(lat, lon, altitude)
}

private class RawTrack {
    var name: String = ""
    var profile: String? = null
    var kind: String? = null
    var plannedTimeSeconds: String? = null
    val points = mutableListOf<RawPoint>()
    var segmentCount: Int = 0
    var pendingSegStart: Boolean = false

    fun assign(
        name: String,
        value: String,
    ) {
        when (name) {
            "name" -> if (value.isNotEmpty()) this.name = value
            "type" -> profile = value
            "kind" -> kind = value
            "plannedTimeSeconds" -> plannedTimeSeconds = value
        }
    }

    fun finish(
        fallbackProfile: String,
        metadataTime: Long?,
        index: Int,
    ): Track? {
        if (points.isEmpty()) return null
        val trackPoints = points.map { it.toTrackPoint() }
        val startedAt =
            trackPoints.firstOrNull { it.timeMillis > 0 }?.timeMillis
                ?: metadataTime
                ?: Clock.System.now().toEpochMilliseconds()
        var distance = 0.0
        for (i in 1 until trackPoints.size) {
            if (trackPoints[i].segStart) continue
            distance +=
                distanceMeters(
                    GeoPoint(trackPoints[i - 1].lat, trackPoints[i - 1].lon),
                    GeoPoint(trackPoints[i].lat, trackPoints[i].lon),
                )
        }
        return Track(
            id = "import-$startedAt-$index",
            name = name,
            profile = normalizeProfile(profile, fallbackProfile),
            startedAt = startedAt,
            points = trackPoints,
            distanceMeters = distance,
            susanin = trackPoints.any { it.susanin },
            kind = kind?.takeIf { it.isNotBlank() } ?: KIND_TRACK,
            plannedTimeSeconds = plannedTimeSeconds?.toDoubleOrNull(),
        )
    }
}

private class RawWaypoint(
    val lat: Double,
    val lon: Double,
) {
    var name: String = ""
    var description: String = ""
    var altitude: Double? = null
    var timeMillis: Long = 0L
    var sym: String? = null
    var type: String? = null

    fun assign(
        name: String,
        value: String,
    ) {
        when (name) {
            "name" -> if (value.isNotEmpty()) this.name = value
            "desc" -> description = value
            "ele" -> altitude = value.toDoubleOrNull()
            "time" -> timeMillis = parseIso(value)
            "sym" -> sym = value
            "type" -> type = value
        }
    }

    fun finish(index: Int): Waypoint =
        Waypoint(
            id = "import-$lat-$lon-$index",
            name = name.ifBlank { if (ru.azimut.app.core.text.UiLanguage.en) "Point" else "Точка" },
            description = description,
            lat = lat,
            lon = lon,
            altitude = altitude,
            createdAt = timeMillis.takeIf { it > 0 } ?: Clock.System.now().toEpochMilliseconds(),
            kind = "imported",
            category = PoiTypes.fromGpx(sym = sym, type = type, name = name),
            isPoi = true,
        )
}

private class ParsedDocument(
    val tracks: List<Track>,
    val waypoints: List<Waypoint>,
    val points: List<GeoPoint>,
)

private fun parseIso(raw: String): Long = runCatching { Instant.parse(raw).toEpochMilliseconds() }.getOrDefault(0L)

private fun normalizeProfile(
    raw: String?,
    fallback: String,
): String {
    val value = raw?.trim()?.lowercase().orEmpty()
    if (value.isBlank()) return fallback
    return when {
        value.contains("hiking") || value.contains("foot") || value.contains("walk") -> "foot"
        value.contains("mtb") -> "mtb"
        value.contains("bike") || value.contains("cycl") -> "bike"
        value.contains("motor") || value.contains("moto") -> "motorcycle"
        value.contains("atv") || value.contains("quad") -> "atv"
        value.contains("4x4") || value.contains("offroad") || value.contains("suv") -> "4x4"
        value.contains("car") || value.contains("auto") -> "car"
        value.contains("enduro") -> "enduro"
        else -> fallback
    }
}

object Gpx {
    private const val MAX_IMPORT_CHARS = 200_000_000

    /** Whole library in one file: one <trk> per track, shareable and importable anywhere. */
    fun writeTracks(
        tracks: List<Track>,
        name: String = "Azimuth library",
    ): String {
        val sb = StringBuilder()
        sb.append(header())
        sb.append("  <metadata>\n")
        sb.append("    <name>${escape(name)}</name>\n")
        sb.append("    <time>${iso(tracks.maxOfOrNull { it.startedAt } ?: 0L)}</time>\n")
        sb.append("  </metadata>\n")
        for (track in tracks) sb.append(trackBlock(track))
        sb.append("</gpx>\n")
        return sb.toString()
    }

    private fun header(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
            "<gpx version=\"1.1\" creator=\"Azimuth\" " +
            "xmlns=\"http://www.topografix.com/GPX/1/1\" " +
            "xmlns:azimut=\"https://azimuth.app/gpx/1\" " +
            "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" " +
            "xsi:schemaLocation=\"http://www.topografix.com/GPX/1/1 " +
            "http://www.topografix.com/GPX/1/1/gpx.xsd\">\n"

    fun writeTrack(track: Track): String {
        val sb = StringBuilder()
        sb.append(header())
        sb.append("  <metadata>\n")
        sb.append("    <name>${escape(track.name)}</name>\n")
        sb.append("    <time>${iso(track.startedAt)}</time>\n")
        sb.append("    <extensions><azimut:profile>${escape(track.profile)}</azimut:profile></extensions>\n")
        sb.append("  </metadata>\n")
        sb.append(trackBlock(track))
        sb.append("</gpx>\n")
        return sb.toString()
    }

    /** One <trk> element, without the document wrapper. */
    private fun trackBlock(track: Track): String {
        val sb = StringBuilder()
        sb.append("  <trk>\n")
        sb.append("    <name>${escape(track.name)}</name>\n")
        sb.append("    <type>${escape(track.profile)}</type>\n")
        if (track.kind != KIND_TRACK) {
            sb.append("    <extensions><azimut:kind>${escape(track.kind)}</azimut:kind></extensions>\n")
            track.plannedTimeSeconds?.let {
                sb.append("    <extensions><azimut:plannedTimeSeconds>${formatFixed(it, 0)}</azimut:plannedTimeSeconds></extensions>\n")
            }
        }
        sb.append("    <trkseg>\n")
        for ((idx, p) in track.points.withIndex()) {
            if (p.segStart && idx > 0) sb.append("    </trkseg>\n    <trkseg>\n")
            sb.append("      <trkpt lat=\"${coord(p.lat)}\" lon=\"${coord(p.lon)}\">\n")
            if (p.altitude != null) sb.append("        <ele>${formatFixed(p.altitude, 1)}</ele>\n")
            if (p.timeMillis > 0) sb.append("        <time>${iso(p.timeMillis)}</time>\n")
            sb.append("        <extensions>\n")
            if (p.accuracy != null) sb.append("          <azimut:accuracy>${p.accuracy}</azimut:accuracy>\n")
            if (p.speed != null) sb.append("          <azimut:speed>${p.speed}</azimut:speed>\n")
            if (p.bearing != null) sb.append("          <azimut:bearing>${p.bearing}</azimut:bearing>\n")
            sb.append("          <azimut:susanin>${p.susanin}</azimut:susanin>\n")
            if (p.trail) sb.append("          <azimut:trail>true</azimut:trail>\n")
            sb.append("        </extensions>\n")
            sb.append("      </trkpt>\n")
        }
        sb.append("    </trkseg>\n")
        sb.append("  </trk>\n")
        return sb.toString()
    }

    fun writeWaypoints(
        waypoints: List<Waypoint>,
        trackName: String = "Azimuth waypoints",
    ): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"Azimuth\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        sb.append("  <metadata><name>${escape(trackName)}</name></metadata>\n")
        for (w in waypoints) {
            sb.append("  <wpt lat=\"${coord(w.lat)}\" lon=\"${coord(w.lon)}\">\n")
            if (w.altitude != null) sb.append("    <ele>${formatFixed(w.altitude, 1)}</ele>\n")
            sb.append("    <name>${escape(w.name)}</name>\n")
            if (w.description.isNotBlank()) sb.append("    <desc>${escape(w.description)}</desc>\n")
            sb.append("    <type>${w.poiType}</type>\n")
            if (w.createdAt > 0) sb.append("    <time>${iso(w.createdAt)}</time>\n")
            sb.append(photoLinks(w))
            sb.append("  </wpt>\n")
        }
        sb.append("</gpx>\n")
        return sb.toString()
    }

    fun writeTrackWithWaypoints(
        track: Track,
        waypoints: List<Waypoint>,
    ): String {
        val base = writeTrack(track)
        if (waypoints.isEmpty()) return base
        val wptBlock =
            waypoints.joinToString("") { w ->
                buildString {
                    append("  <wpt lat=\"${coord(w.lat)}\" lon=\"${coord(w.lon)}\">\n")
                    if (w.altitude != null) append("    <ele>${formatFixed(w.altitude, 1)}</ele>\n")
                    append("    <name>${escape(w.name)}</name>\n")
                    if (w.description.isNotBlank()) append("    <desc>${escape(w.description)}</desc>\n")
                    append("    <type>${w.poiType}</type>\n")
                    if (w.createdAt > 0) append("    <time>${iso(w.createdAt)}</time>\n")
                    append(photoLinks(w))
                    append("  </wpt>\n")
                }
            }
        return base.replace("  <trk>\n", wptBlock + "  <trk>\n")
    }

    fun parseImport(
        xml: String,
        fallbackProfile: String = "enduro",
    ): ParsedGpx {
        val text = xml.removePrefix("\uFEFF")
        require(text.contains("<gpx", ignoreCase = true)) { "Not a GPX document" }
        require(text.length <= MAX_IMPORT_CHARS) { "GPX document is too large" }
        val document = readDocument(text, fallbackProfile)
        return ParsedGpx(document.tracks, document.waypoints)
    }

    fun parseTracks(
        xml: String,
        fallbackProfile: String = "enduro",
    ): List<Track> = readDocument(xml.removePrefix("\uFEFF"), fallbackProfile).tracks

    fun parseWaypoints(xml: String): List<Waypoint> = readDocument(xml.removePrefix("\uFEFF"), "enduro").waypoints

    fun parsePoints(xml: String): List<GeoPoint> = readDocument(xml.removePrefix("\uFEFF"), "enduro").points

    private fun readDocument(
        xml: String,
        fallbackProfile: String,
    ): ParsedDocument {
        val reader = XmlPullReader(xml)
        val stack = ArrayList<String>()
        val rawTracks = mutableListOf<RawTrack>()
        val rawWaypoints = mutableListOf<RawWaypoint>()
        val points = mutableListOf<GeoPoint>()
        var metadataTime: Long? = null
        var currentTrack: RawTrack? = null
        var currentWaypoint: RawWaypoint? = null
        var currentPoint: RawPoint? = null
        var dropped = 0
        val text = StringBuilder()

        fun finishPoint() {
            currentPoint?.let { points.add(it.toGeoPoint()) }
            currentPoint = null
        }

        fun finishWaypoint() {
            currentWaypoint?.let { rawWaypoints.add(it) }
            currentWaypoint = null
        }

        while (true) {
            val token = reader.next()
            when (token.event) {
                XmlEvent.EOF -> break
                XmlEvent.START -> {
                    text.setLength(0)
                    when (token.name) {
                        "trk", "rte" -> {
                            val track = RawTrack()
                            currentTrack = track
                            rawTracks.add(track)
                        }
                        "trkseg" ->
                            currentTrack?.let {
                                it.segmentCount++
                                if (it.segmentCount > 1) it.pendingSegStart = true
                            }
                        "trkpt", "rtept" -> {
                            val lat = token.attributes["lat"]?.toDoubleOrNull()
                            val lon = token.attributes["lon"]?.toDoubleOrNull()
                            if (lat == null || lon == null) {
                                dropped++
                                currentPoint = null
                            } else {
                                val point =
                                    RawPoint(
                                        lat = lat,
                                        lon = lon,
                                        segStart = if (token.name == "trkpt") currentTrack?.pendingSegStart == true else false,
                                    )
                                if (token.name == "trkpt") currentTrack?.pendingSegStart = false
                                currentPoint = point
                                currentTrack?.points?.add(point)
                            }
                        }
                        "wpt" -> {
                            val lat = token.attributes["lat"]?.toDoubleOrNull()
                            val lon = token.attributes["lon"]?.toDoubleOrNull()
                            currentWaypoint =
                                if (lat != null && lon != null) {
                                    RawWaypoint(lat, lon)
                                } else {
                                    dropped++
                                    null
                                }
                        }
                    }
                    if (token.selfClosing) {
                        when (token.name) {
                            "trkpt", "rtept" -> finishPoint()
                            "wpt" -> finishWaypoint()
                        }
                    } else {
                        stack.add(token.name)
                    }
                }
                XmlEvent.TEXT -> text.append(token.text)
                XmlEvent.END -> {
                    val value = text.toString().trim()
                    val owner =
                        stack.asReversed().firstOrNull {
                            it == "trkpt" || it == "rtept" || it == "wpt" || it == "trk" || it == "rte"
                        }
                    if (token.name == "time" && stack.contains("metadata")) {
                        metadataTime = parseIso(value).takeIf { it > 0 }
                    } else {
                        when (owner) {
                            "trkpt", "rtept" -> currentPoint?.assign(token.name, value)
                            "wpt" -> currentWaypoint?.assign(token.name, value)
                            "trk", "rte" -> currentTrack?.assign(token.name, value)
                        }
                    }
                    when (token.name) {
                        "trkpt", "rtept" -> finishPoint()
                        "wpt" -> finishWaypoint()
                        "trk", "rte" -> currentTrack = null
                    }
                    stack.removeLastOrNull()
                    text.setLength(0)
                }
            }
        }
        if (dropped > 0) AppLog.warn("Gpx", "Dropped $dropped malformed GPX elements")
        val tracks = rawTracks.mapIndexedNotNull { index, it -> it.finish(fallbackProfile, metadataTime, index) }
        val waypoints = rawWaypoints.mapIndexed { index, it -> it.finish(index) }
        return ParsedDocument(tracks, waypoints, points)
    }

    private fun photoLinks(w: Waypoint): String =
        w.photos.joinToString("") { photo ->
            "    <link href=\"photos/${escape(photo)}\"><type>image/jpeg</type></link>\n"
        }

    private fun coord(value: Double): String = formatFixed(value, 7)

    private fun iso(timeMillis: Long): String = Instant.fromEpochMilliseconds(timeMillis).toString()

    private fun escape(s: String): String =
        s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
