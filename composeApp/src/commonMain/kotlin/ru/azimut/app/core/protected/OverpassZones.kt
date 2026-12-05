package ru.azimut.app.core.protected

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import ru.azimut.app.core.platform.PlatformHttp

/**
 * Downloads protected-area polygons from the public Overpass API (OpenStreetMap):
 * boundary=protected_area / national_park and leisure=nature_reserve.
 * The user initiates every download (offline-first); OSM completeness is honest
 * — what OSM does not have, this layer will not show.
 *
 * The query asks for plain JSON (`out geom`) and converts the ways to GeoJSON here:
 * `[out:geojson]` is rejected with HTTP 400 by most public mirrors, which is why zone
 * downloads used to come back empty.
 */
object OverpassZones {
    /**
     * Mirrors in order. The mail.ru instance is the only one that answered reliably from
     * Russia in 2026-12; the others either report "at capacity" or return an HTML error page
     * (with status 200, which is why such bodies must be detected, not trusted).
     */
    private val ENDPOINTS =
        listOf(
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
            "https://overpass.osm.ch/api/interpreter",
            "https://overpass.openstreetmap.ru/api/interpreter",
            "https://overpass.osm.jp/api/interpreter",
        )

    enum class Outcome { OK, EMPTY, NO_NET, SERVER_BUSY, FAILED }

    data class Result(
        val outcome: Outcome,
        val zones: Int,
    )

    /**
     * Fetches zones around [lat]/[lon] for a +- [spanDeg] box. Closed ways become
     * polygons; multipolygon relations are not assembled (OSM complexity) — the
     * result may under-represent very large parks.
     */
    suspend fun fetchAround(
        lat: Double,
        lon: Double,
        spanDeg: Double = 0.5,
    ): Result {
        val latMin = (lat - spanDeg).coerceIn(-89.0, 89.0)
        val latMax = (lat + spanDeg).coerceIn(89.0 - 1e-9, 89.0)
        val lonMin = (lon - spanDeg).coerceIn(-179.0, 179.0)
        val lonMax = (lon + spanDeg).coerceIn(179.0 - 1e-9, 179.0)
        val bbox = "$latMin,$lonMin,$latMax,$lonMax"
        val query =
            "[out:json][timeout:60];" +
                "(" +
                "way[\"boundary\"=\"protected_area\"]($bbox);" +
                "way[\"boundary\"=\"national_park\"]($bbox);" +
                "way[\"leisure\"=\"nature_reserve\"]($bbox);" +
                ");out geom;"
        val headers = mapOf("Content-Type" to "application/x-www-form-urlencoded")
        val body = "data=${formEncode(query)}".toByteArray(Charsets.UTF_8)
        var sawNetwork = false
        var sawEmpty = false
        var sawBroken = false
        var busy = false
        // Three rounds: the mail.ru instance answers 504 under load and then succeeds a
        // couple of seconds later; zones are small, so retrying is cheaper than failing.
        for (round in 0 until 3) {
            if (round > 0) kotlinx.coroutines.delay(2500)
            for (endpoint in ENDPOINTS) {
                val resp = PlatformHttp.request("POST", endpoint, headers, body) ?: continue
                sawNetwork = true
                if (resp.status == 429 || resp.status == 502 || resp.status == 503 || resp.status == 504) {
                    busy = true
                    continue
                }
                if (resp.status !in 200..299) continue
                val text = resp.body.toString(Charsets.UTF_8)
                // Some mirrors answer 200 with an HTML error page ("runtime error", "at capacity").
                if (!text.trimStart().startsWith("{")) {
                    sawBroken = true
                    continue
                }
                val elements =
                    runCatching {
                        Json.parseToJsonElement(text).jsonObject["elements"]?.jsonArray
                    }.getOrNull()
                if (elements == null) {
                    sawBroken = true
                    continue
                }
                if (elements.isEmpty()) {
                    // Valid empty answer: this area simply has no mapped reserves.
                    sawEmpty = true
                    continue
                }
                val geoJson = runCatching { waysToGeoJson(text) }.getOrNull()
                if (geoJson == null) {
                    sawBroken = true
                    continue
                }
                val fileName = "osm-zones-" + System.currentTimeMillis() + ".json"
                val stored =
                    ProtectedAreas.import(fileName, geoJson, "Overpass / OpenStreetMap © OpenStreetMap contributors")
                return when (stored) {
                    ProtectedImportResult.OK -> {
                        val count =
                            runCatching { ProtectedAreas.parseGeoJson(geoJson, "Overpass").size }
                                .getOrDefault(0)
                        Result(Outcome.OK, count)
                    }
                    ProtectedImportResult.NO_SPACE -> Result(Outcome.FAILED, 0)
                    else -> Result(Outcome.FAILED, 0)
                }
            }
        }
        return when {
            !sawNetwork -> Result(Outcome.NO_NET, 0)
            busy -> Result(Outcome.SERVER_BUSY, 0)
            sawEmpty && !sawBroken -> Result(Outcome.EMPTY, 0)
            else -> Result(Outcome.FAILED, 0)
        }
    }

    /**
     * Overpass `out geom` ways → a GeoJSON FeatureCollection. Closed ways only; the tags
     * travel as properties so zone names survive into the layer.
     */
    internal fun waysToGeoJson(body: String): String? {
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull()?.jsonObject ?: return null
        val elements = root["elements"]?.jsonArray ?: return null
        val features = mutableListOf<JsonObject>()
        for (el in elements) {
            val o = el.jsonObject
            if (o["type"]?.jsonPrimitive?.content != "way") continue
            val geometry = o["geometry"]?.jsonArray ?: continue
            val coords =
                geometry.mapNotNull { g ->
                    val p = g.jsonObject
                    val latValue = p["lat"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                    val lonValue = p["lon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                    lonValue to latValue
                }
            if (coords.size < 4) continue
            // GeoJSON rings must be closed: OSM ways usually are, but not always.
            val ring = if (coords.first() == coords.last()) coords else coords + coords.first()
            val tags = o["tags"]?.jsonObject
            features +=
                buildJsonObject {
                    put("type", "Feature")
                    putJsonObject("properties") {
                        tags?.forEach { (key, value) -> put(key, value) }
                    }
                    putJsonObject("geometry") {
                        put("type", "Polygon")
                        put(
                            "coordinates",
                            buildJsonArray {
                                add(
                                    buildJsonArray {
                                        ring.forEach { (lonValue, latValue) ->
                                            add(
                                                buildJsonArray {
                                                    add(JsonPrimitive(lonValue))
                                                    add(JsonPrimitive(latValue))
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }
                }
        }
        if (features.isEmpty()) return null
        return buildJsonObject {
            put("type", "FeatureCollection")
            put(
                "features",
                buildJsonArray { features.forEach { add(it) } },
            )
        }.toString()
    }

    /** Percent-encoding for form bodies (UTF-8), space as +. */
    private fun formEncode(text: String): String =
        buildString {
            text.toByteArray(Charsets.UTF_8).forEach { b ->
                val v = b.toInt() and 0xFF
                when {
                    v in '0'.code..'9'.code ||
                        v in 'A'.code..'Z'.code ||
                        v in 'a'.code..'z'.code ||
                        v == '-'.code ||
                        v == '_'.code ||
                        v == '.'.code ||
                        v == '~'.code -> append(v.toChar())
                    v == ' '.code -> append('+')
                    else -> {
                        append('%')
                        append(v.toString(16).uppercase().padStart(2, '0'))
                    }
                }
            }
        }
}
