package ru.azimut.app.core.import

import kotlin.time.Clock
import ru.azimut.app.core.gpx.XmlEvent
import ru.azimut.app.core.gpx.XmlPullReader
import ru.azimut.app.core.gpx.GpxImportOutcome
import ru.azimut.app.core.gpx.GpxImporter
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.protected.ProtectedAreas
import ru.azimut.app.core.protected.ProtectedImportResult

/**
 * Unified multi-format track import: GPX, KML, KMZ (unzipped by the caller),
 * GeoJSON (tracks/routes as LineStrings), TCX. One outcome shape for the UI.
 */
object TrackImport {
    enum class Kind { GPX, KML, KMZ, GEOJSON, TCX, OOPT_GEOJSON, UNKNOWN }

    /** Detects the format from extension first, then content. */
    fun detect(
        fileName: String,
        content: String,
    ): Kind {
        val lower = fileName.lowercase().substringAfterLast('/')
        return when {
            lower.endsWith(".gpx") -> Kind.GPX
            lower.endsWith(".kml") -> Kind.KML
            lower.endsWith(".kmz") -> Kind.KMZ
            lower.endsWith(".tcx") -> Kind.TCX
            lower.endsWith(".geojson") || lower.endsWith(".json") -> {
                if (content.contains("\"LineString\"") ||
                    content.contains("\"Track\"") ||
                    content.contains("\"MultiLineString\"") ||
                    content.contains("\"Polygon\"") ||
                    content.contains("\"MultiPolygon\"")
                ) {
                    if (content.contains("\"Polygon\"") || content.contains("\"MultiPolygon\"")) {
                        Kind.OOPT_GEOJSON
                    } else {
                        Kind.GEOJSON
                    }
                } else {
                    Kind.UNKNOWN
                }
            }
            content.contains("<gpx", ignoreCase = true) -> Kind.GPX
            content.contains("<kml", ignoreCase = true) -> Kind.KML
            content.contains("<TrainingCenterDatabase", ignoreCase = true) -> Kind.TCX
            else -> Kind.UNKNOWN
        }
    }

    data class Parsed(
        val outcome: GpxImportOutcome,
        val tracks: List<Track>,
        val waypoints: List<Waypoint>,
    )

    fun parse(
        fileName: String,
        content: String,
        fallbackProfile: String,
        lang: String = "ru",
    ): Parsed =
        when (detect(fileName, content)) {
            Kind.GPX ->
                GpxImporter.parse(fileName, content, fallbackProfile, lang).let {
                    Parsed(it.outcome, it.tracks, it.waypoints)
                }
            Kind.KML -> parseKml(fileName, content, fallbackProfile)
            Kind.TCX -> parseTcx(fileName, content, fallbackProfile)
            Kind.GEOJSON -> parseGeoJsonTracks(fileName, content, fallbackProfile)
            Kind.KMZ, Kind.OOPT_GEOJSON, Kind.UNKNOWN -> Parsed(GpxImportOutcome(failed = true), emptyList(), emptyList())
        }

    private fun parseKml(
        fileName: String,
        xml: String,
        fallbackProfile: String,
    ): Parsed {
        val reader = XmlPullReader(xml.removePrefix("\uFEFF"))
        val stack = ArrayList<String>()
        val tracks = mutableListOf<List<KmlPt>>()
        val places = mutableListOf<KmlPlace>()
        val text = StringBuilder()
        var lineCoords: StringBuilder? = null
        var trackCoords: MutableList<KmlPt>? = null
        var placeName = ""
        var placeDescription = ""
        var placeCoords: String? = null

        while (true) {
            val token = reader.next()
            when (token.event) {
                XmlEvent.EOF -> break
                XmlEvent.START -> {
                    text.setLength(0)
                    when (token.name) {
                        "LineString" -> lineCoords = StringBuilder()
                        "Track" -> trackCoords = mutableListOf()
                        "Placemark" -> {
                            placeName = ""
                            placeDescription = ""
                            placeCoords = null
                        }
                    }
                    if (!token.selfClosing) stack.add(token.name)
                }
                XmlEvent.TEXT -> text.append(token.text)
                XmlEvent.END -> {
                    val value = text.toString().trim()
                    val owner =
                        stack.asReversed().firstOrNull {
                            it == "LineString" || it == "Track" || it == "Placemark" || it == "Point"
                        }
                    when {
                        token.name == "coordinates" && owner == "LineString" -> lineCoords?.append(value)
                        token.name == "coordinates" && owner == "Point" -> placeCoords = value
                        token.name == "coord" && owner == "Track" -> {
                            parseCoordTriple(value)?.let { trackCoords?.add(it) }
                        }
                        token.name == "name" && owner == "Placemark" -> placeName = value
                        token.name == "description" && owner == "Placemark" -> placeDescription = value
                    }
                    when (token.name) {
                        "LineString" -> {
                            lineCoords?.let { parseCoords(it.toString()) }?.let { if (it.size >= 2) tracks.add(it) }
                            lineCoords = null
                        }
                        "Track" -> {
                            trackCoords?.let { if (it.size >= 2) tracks.add(it) }
                            trackCoords = null
                        }
                        "Placemark" -> {
                            placeCoords?.let { parseCoords(it).firstOrNull() }?.let { pt ->
                                places.add(KmlPlace(placeName.ifBlank { if (ru.azimut.app.core.text.UiLanguage.en) "Point" else "Точка" }, placeDescription, pt.lat, pt.lon, pt.altitude))
                            }
                        }
                    }
                    stack.removeLastOrNull()
                    text.setLength(0)
                }
            }
        }

        val sourceId = "kml-${Clock.System.now().toEpochMilliseconds()}"
        val parsedTracks =
            tracks
                .mapIndexed { index, pts ->
                    trackFromPoints(pts, "${fileName.substringBeforeLast('.')}-${index + 1}", sourceId, index, fallbackProfile)
                }.filterNotNull()
        val waypoints =
            places.mapIndexed { index, place ->
                Waypoint(
                    id = "kmlw-$sourceId-$index",
                    name = place.name,
                    description = place.description,
                    lat = place.lat,
                    lon = place.lon,
                    altitude = place.altitude,
                    createdAt = Clock.System.now().toEpochMilliseconds(),
                    kind = "imported",
                    isPoi = true,
                )
            }
        val outcome =
            GpxImportOutcome(
                tracks = parsedTracks.size,
                waypoints = waypoints.size,
                empty = parsedTracks.isEmpty() && waypoints.isEmpty(),
            )
        return Parsed(outcome, parsedTracks, waypoints)
    }

    private fun trackFromPoints(
        pts: List<KmlPt>,
        name: String,
        sourceId: String,
        index: Int,
        fallbackProfile: String,
    ): Track? {
        if (pts.size < 2) return null
        val points = pts.map { TrackPoint(lat = it.lat, lon = it.lon, altitude = it.altitude, timeMillis = 0L) }
        var distance = 0.0
        for (i in 1 until points.size) {
            distance +=
                distanceMeters(
                    ru.azimut.app.core.model
                        .GeoPoint(points[i - 1].lat, points[i - 1].lon),
                    ru.azimut.app.core.model
                        .GeoPoint(points[i].lat, points[i].lon),
                )
        }
        return Track(
            id = "$sourceId-$index",
            name = name,
            profile = fallbackProfile,
            startedAt = Clock.System.now().toEpochMilliseconds(),
            points = points,
            distanceMeters = distance,
        )
    }

    private class KmlPt(
        val lat: Double,
        val lon: Double,
        val altitude: Double?,
    )

    private class KmlPlace(
        val name: String,
        val description: String,
        val lat: Double,
        val lon: Double,
        val altitude: Double?,
    )

    private fun parseCoordTriple(raw: String): KmlPt? {
        val parts = raw.trim().split(Regex("\\s+"), limit = 3)
        if (parts.size < 2) return null
        val lon = parts[0].toDoubleOrNull() ?: return null
        val lat = parts[1].toDoubleOrNull() ?: return null
        return KmlPt(lat, lon, parts.getOrNull(2)?.toDoubleOrNull())
    }

    private fun parseCoords(raw: String): List<KmlPt> =
        raw
            .trim()
            .split(Regex("\\s+"))
            .mapNotNull { triple ->
                val parts = triple.split(',')
                if (parts.size < 2) return@mapNotNull null
                val lon = parts[0].toDoubleOrNull() ?: return@mapNotNull null
                val lat = parts[1].toDoubleOrNull() ?: return@mapNotNull null
                KmlPt(lat, lon, parts.getOrNull(2)?.toDoubleOrNull())
            }

    private fun parseTcx(
        fileName: String,
        xml: String,
        fallbackProfile: String,
    ): Parsed {
        val reader = XmlPullReader(xml.removePrefix("\uFEFF"))
        val stack = ArrayList<String>()
        val tracks = mutableListOf<Track>()
        val sourceId = "tcx-${Clock.System.now().toEpochMilliseconds()}"
        val text = StringBuilder()
        var sport: String? = null
        var lat: Double? = null
        var lon: Double? = null
        var altitude: Double? = null
        var timeMillis = 0L
        var points = mutableListOf<TrackPoint>()

        while (true) {
            val token = reader.next()
            when (token.event) {
                XmlEvent.EOF -> break
                XmlEvent.START -> {
                    text.setLength(0)
                    when (token.name) {
                        "Activity" -> {
                            sport = token.attributes["Sport"]
                            points = mutableListOf()
                        }
                        "Trackpoint" -> {
                            lat = null
                            lon = null
                            altitude = null
                            timeMillis = 0L
                        }
                    }
                    if (!token.selfClosing) stack.add(token.name)
                }
                XmlEvent.TEXT -> text.append(token.text)
                XmlEvent.END -> {
                    val value = text.toString().trim()
                    val owner = stack.asReversed().firstOrNull { it == "Activity" || it == "Trackpoint" }
                    if (owner == "Trackpoint") {
                        when (token.name) {
                            "LatitudeDegrees" -> lat = value.toDoubleOrNull()
                            "LongitudeDegrees" -> lon = value.toDoubleOrNull()
                            "AltitudeMeters" -> altitude = value.toDoubleOrNull()
                            "Time" -> timeMillis = parseIso(value)
                        }
                    }
                    when (token.name) {
                        "Trackpoint" -> {
                            val pointLat = lat
                            val pointLon = lon
                            if (pointLat != null && pointLon != null) {
                                points.add(
                                    TrackPoint(
                                        lat = pointLat,
                                        lon = pointLon,
                                        altitude = altitude,
                                        timeMillis = timeMillis,
                                    ),
                                )
                            }
                        }
                        "Activity" -> {
                            if (points.size >= 2) {
                                var distance = 0.0
                                for (i in 1 until points.size) {
                                    distance +=
                                        distanceMeters(
                                            ru.azimut.app.core.model
                                                .GeoPoint(points[i - 1].lat, points[i - 1].lon),
                                            ru.azimut.app.core.model
                                                .GeoPoint(points[i].lat, points[i].lon),
                                        )
                                }
                                tracks.add(
                                    Track(
                                        id = "$sourceId-${tracks.size}",
                                        name = "${fileName.substringBeforeLast('.')} ${tracks.size + 1}",
                                        profile = normalizeSport(sport ?: fallbackProfile, fallbackProfile),
                                        startedAt =
                                            points.firstOrNull { it.timeMillis > 0 }?.timeMillis
                                                ?: Clock.System.now().toEpochMilliseconds(),
                                        points = points.toList(),
                                        distanceMeters = distance,
                                    ),
                                )
                            }
                        }
                    }
                    stack.removeLastOrNull()
                    text.setLength(0)
                }
            }
        }
        val outcome = GpxImportOutcome(tracks = tracks.size, empty = tracks.isEmpty())
        return Parsed(outcome, tracks, emptyList())
    }

    private fun parseIso(raw: String): Long =
        runCatching {
            kotlin.time.Instant
                .parse(raw.trim())
                .toEpochMilliseconds()
        }.getOrDefault(0L)

    private fun normalizeSport(
        sport: String,
        fallback: String,
    ): String =
        when {
            sport.contains("hiking", true) || sport.contains("walk", true) -> "foot"
            sport.contains("biking", true) || sport.contains("cycl", true) -> "bike"
            sport.contains("run", true) -> "foot"
            sport.contains("motor", true) -> "motorcycle"
            else -> fallback
        }

    // ---- GeoJSON LineStrings (tracks/routes) ----

    private fun parseGeoJsonTracks(
        fileName: String,
        geoJson: String,
        fallbackProfile: String,
    ): Parsed {
        val sourceId = "gj-${Clock.System.now().toEpochMilliseconds()}"
        val root =
            runCatching {
                kotlinx.serialization.json.Json
                    .parseToJsonElement(geoJson)
            }.getOrNull()
                ?: return Parsed(GpxImportOutcome(failed = true), emptyList(), emptyList())
        val lines = mutableListOf<Triple<List<List<Double>>, String, Int>>() // coords, name, index

        fun collectLineString(
            coords: kotlinx.serialization.json.JsonArray,
            name: String,
        ): Boolean {
            val pts = mutableListOf<List<Double>>()
            for (p in coords) {
                val arr = (p as? kotlinx.serialization.json.JsonArray) ?: return false
                if (arr.size < 2) return false
                val lon = arr[0].doubleOrNull() ?: return false
                val lat = arr[1].doubleOrNull() ?: return false
                pts.add(listOf(lon, lat, arr.getOrNull(2)?.doubleOrNull() ?: Double.NaN))
            }
            if (pts.size >= 2) {
                lines.add(Triple(pts, name, lines.size))
                return true
            }
            return false
        }

        val obj = root as? kotlinx.serialization.json.JsonObject
        when (obj?.get("type")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }) {
            "FeatureCollection" ->
                (obj["features"] as? kotlinx.serialization.json.JsonArray)?.forEach { f ->
                    val fo = f as? kotlinx.serialization.json.JsonObject ?: return@forEach
                    val geom = fo["geometry"] as? kotlinx.serialization.json.JsonObject ?: return@forEach
                    val name =
                        (fo["properties"] as? kotlinx.serialization.json.JsonObject)
                            ?.get("name")
                            ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                            ?: fileName.substringBeforeLast('.')
                    when ((geom["type"] as? kotlinx.serialization.json.JsonPrimitive)?.content) {
                        "LineString" ->
                            (geom["coordinates"] as? kotlinx.serialization.json.JsonArray)?.let {
                                collectLineString(it, name)
                            }
                        "MultiLineString" ->
                            (geom["coordinates"] as? kotlinx.serialization.json.JsonArray)?.forEach {
                                (it as? kotlinx.serialization.json.JsonArray)?.let { line -> collectLineString(line, name) }
                            }
                    }
                }
            "LineString" ->
                (obj["coordinates"] as? kotlinx.serialization.json.JsonArray)?.let {
                    collectLineString(it, fileName.substringBeforeLast('.'))
                }
        }

        val tracks =
            lines.mapNotNull { (coords, name, index) ->
                val pts =
                    coords.mapNotNull { c ->
                        val alt = if (c.size > 2 && !c[2].isNaN()) c[2] else null
                        TrackPoint(lat = c[1], lon = c[0], altitude = alt, timeMillis = 0L)
                    }
                if (pts.size < 2) return@mapNotNull null
                var distance = 0.0
                for (i in 1 until pts.size) {
                    distance +=
                        distanceMeters(
                            ru.azimut.app.core.model
                                .GeoPoint(pts[i - 1].lat, pts[i - 1].lon),
                            ru.azimut.app.core.model
                                .GeoPoint(pts[i].lat, pts[i].lon),
                        )
                }
                Track(
                    id = "$sourceId-$index",
                    name = name,
                    profile = fallbackProfile,
                    startedAt = Clock.System.now().toEpochMilliseconds(),
                    points = pts,
                    distanceMeters = distance,
                )
            }
        val outcome = GpxImportOutcome(tracks = tracks.size, empty = tracks.isEmpty())
        return Parsed(outcome, tracks, emptyList())
    }

    private fun kotlinx.serialization.json.JsonElement.doubleOrNull(): Double? = (this as? kotlinx.serialization.json.JsonPrimitive)?.let { runCatching { it.content.toDoubleOrNull() }.getOrNull() }

    /** OOPT GeoJSON goes to the protected layer instead of tracks. */
    fun importOopt(
        fileName: String,
        geoJson: String,
    ): ProtectedImportResult = ProtectedAreas.import(fileName, geoJson, sourceLabel = fileName.substringBeforeLast('.'))
}
