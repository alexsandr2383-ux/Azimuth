package ru.azimut.app.core.protected

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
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
import ru.azimut.app.core.log.AppLog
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
            // The French instance answered in ~1 s when the rest were at capacity (2026-12).
            "https://overpass.openstreetmap.fr/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
            "https://overpass.openstreetmap.ru/api/interpreter",
            "https://overpass.osm.jp/api/interpreter",
            // overpass.osm.ch dropped: it is a Switzerland-only extract and answers "empty"
            // for any other country, which used to look like "no zones here".
        )

    enum class Outcome { OK, EMPTY, NO_NET, SERVER_BUSY, FAILED }

    /**
     * Overpass bbox string `south,west,north,east`, clamped to valid coordinates.
     * The old code clamped the north/east corners with `coerceIn(89.0 - 1e-9, 89.0)`, which
     * forced every query to cover the whole hemisphere — servers answered with an 11 MB dump
     * and the phone ran out of memory.
     */
    internal fun bboxFor(
        lat: Double,
        lon: Double,
        spanDeg: Double,
    ): String {
        val latMin = (lat - spanDeg).coerceIn(-89.0, 89.0)
        val latMax = (lat + spanDeg).coerceIn(-89.0, 89.0)
        val lonMin = (lon - spanDeg).coerceIn(-179.0, 179.0)
        val lonMax = (lon + spanDeg).coerceIn(-179.0, 179.0)
        return "$latMin,$lonMin,$latMax,$lonMax"
    }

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
        val bbox = bboxFor(lat, lon, spanDeg)
        val query =
            "[out:json][timeout:25][maxsize:4194304];" +
                "(" +
                "way[\"boundary\"=\"protected_area\"]($bbox);" +
                "way[\"boundary\"=\"national_park\"]($bbox);" +
                "way[\"leisure\"=\"nature_reserve\"]($bbox);" +
                ");out geom;"
        AppLog.debug("ZONES", "request bbox=$bbox query=${query.length} chars")
        val headers =
            mapOf(
                "Content-Type" to "application/x-www-form-urlencoded",
                "Accept" to "application/json",
                "User-Agent" to "Azimuth/0.9.3 (alexsandr23.83@mail.ru)",
            )
        val body = "data=${formEncode(query)}".toByteArray(Charsets.UTF_8)
        var sawNetwork = false
        var sawEmpty = false
        var sawBroken = false
        var busy = false
        // Mirrors are raced in parallel: the phone's network can stall one host for the whole
        // read timeout, and sequential retries used to keep the dialog busy for minutes.
        // Short per-request timeouts keep a stall cheap; three rounds ride out transient 5xx.
        for (round in 0 until 3) {
            if (round > 0) delay(2_000L * round)
            // A filtered network can stall even the request body write (no write timeout in
            // HttpURLConnection), so the whole round has a hard cap as well.
            // At most three mirrors at once: eight parallel 6 MB bodies was itself an OOM risk.
            val batch = ENDPOINTS.drop(round * 3).take(3).ifEmpty { ENDPOINTS.take(3) }
            val winner =
                withTimeoutOrNull(60_000) {
                    coroutineScope {
                        val jobs =
                            batch.map { endpoint ->
                                async { attempt(endpoint, headers, body) }
                            }
                        val pending = jobs.toMutableList()
                        var success: String? = null
                        while (pending.isNotEmpty() && success == null) {
                            val (result, job) = select { pending.forEach { d -> d.onAwait { it to d } } }
                            pending.remove(job)
                            if (result.geoJson != null) {
                                success = result.geoJson
                            } else {
                                if (result.network) sawNetwork = true
                                if (result.empty) sawEmpty = true
                                if (result.broken) sawBroken = true
                                if (result.busy) busy = true
                            }
                        }
                        pending.forEach { it.cancel() }
                        success
                    }
                }
            if (winner != null) {
                val fileName = "osm-zones-" + System.currentTimeMillis() + ".json"
                val stored =
                    ProtectedAreas.import(fileName, winner, "Overpass / OpenStreetMap © OpenStreetMap contributors")
                return when (stored) {
                    ProtectedImportResult.OK -> {
                        val count =
                            runCatching { ProtectedAreas.parseGeoJson(winner, "Overpass").size }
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

    /** One mirror attempt: raw GeoJSON on success, otherwise what went wrong. */
    private data class Attempt(
        val geoJson: String? = null,
        val empty: Boolean = false,
        val busy: Boolean = false,
        val broken: Boolean = false,
        val network: Boolean = false,
    )

    private suspend fun attempt(
        endpoint: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): Attempt {
        val resp =
            PlatformHttp.request(
                "POST",
                endpoint,
                headers,
                body,
                connectTimeoutMs = 10_000,
                readTimeoutMs = 40_000,
                // The body is capped while reading, before an 11 MB answer can be parsed.
                maxBytes = 6_000_000,
            ) ?: return Attempt(network = true).also { AppLog.debug("ZONES", "$endpoint no connection") }
        if (resp.truncated) {
            AppLog.debug("ZONES", "$endpoint too big (truncated at ${resp.body.size} bytes)")
            return Attempt(busy = true)
        }
        if (resp.status == 429 || resp.status == 502 || resp.status == 503 || resp.status == 504) {
            AppLog.debug("ZONES", "$endpoint busy ${resp.status}")
            return Attempt(busy = true)
        }
        if (resp.status !in 200..299) {
            AppLog.debug("ZONES", "$endpoint http ${resp.status}")
            return Attempt(broken = true)
        }
        AppLog.debug("ZONES", "$endpoint http ${resp.status} bytes=${resp.body.size}")
        val text = resp.body.toString(Charsets.UTF_8)
        // A defensive second check: maxBytes already stops the stream, but mirrors may lie
        // about chunked lengths and still deliver a body just under the cap.
        if (resp.body.size > 6_000_000) {
            AppLog.debug("ZONES", "$endpoint too big: " + text.take(160).replace('\n', ' '))
            return Attempt(busy = true)
        }
        // Some mirrors answer 200 with an HTML error page ("runtime error", "at capacity").
        if (!text.trimStart().startsWith("{")) {
            AppLog.debug("ZONES", "$endpoint not json")
            return Attempt(busy = true)
        }
        val elements =
            runCatching {
                Json.parseToJsonElement(text).jsonObject["elements"]?.jsonArray
            }.getOrNull() ?: return Attempt(broken = true)
        if (elements.isEmpty()) return Attempt(empty = true)
        val geoJson = runCatching { waysToGeoJson(text) }.getOrNull() ?: return Attempt(broken = true)
        AppLog.debug("ZONES", "$endpoint ok")
        return Attempt(geoJson = geoJson)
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
