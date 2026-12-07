package ru.azimut.app.core.poi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.platform.PlatformHttp

/**
 * Named OSM peaks (`natural=peak`) with their elevation, fetched per region from Overpass and
 * cached on disk. Shown from z11.4 so the height is readable next to the triangle.
 */
object Peaks {
    private const val DIR = "peaks"
    private const val MAX_REGIONS = 12
    private const val COOLDOWN_MS = 25_000L

    private val endpoints =
        listOf(
            "https://overpass.openstreetmap.fr/api/interpreter",
            "https://overpass.osm.ch/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
            "https://overpass.openstreetmap.ru/api/interpreter",
        )

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class Peak(
        val id: String,
        val name: String,
        val lat: Double,
        val lon: Double,
        val ele: Int? = null,
    )

    @Serializable
    data class Region(
        val latMin: Double,
        val lonMin: Double,
        val latMax: Double,
        val lonMax: Double,
        val createdAt: Long,
        val points: List<Peak>,
        val source: String = "© OpenStreetMap contributors (Overpass), ODbL",
    )

    private var regions: List<Region>? = null
    private var lastAttemptAt = 0L

    fun all(): List<Peak> = loadedRegions().flatMap { it.points }.distinctBy { it.id }

    fun invalidate() {
        regions = null
    }

    /** Drops every cached peak region; the next ensureAround() fetches the current one again. */
    fun clearCache() {
        PlatformFiles
            .listFiles(DIR)
            .filter { it.endsWith(".json") }
            .forEach { PlatformFiles.delete("$DIR/$it") }
        regions = null
        lastAttemptAt = 0L
    }

    /** Explicit user refresh: wipe all regions and fetch around the current map centre. */
    suspend fun refreshAround(
        lat: Double,
        lon: Double,
    ): Int {
        clearCache()
        ensureAround(lat, lon)
        return all().size
    }

    private fun loadedRegions(): List<Region> {
        regions?.let { return it }
        if (PlatformFiles.listFiles(DIR).isEmpty()) {
            regions = emptyList()
            return emptyList()
        }
        val parsed =
            PlatformFiles
                .listFiles(DIR)
                .filter { it.endsWith(".json") }
                .mapNotNull { file ->
                    runCatching {
                        json.decodeFromString(Region.serializer(), PlatformFiles.readText("$DIR/$file") ?: "")
                    }.getOrNull()
                }
        regions = parsed
        return parsed
    }

    private fun covered(
        lat: Double,
        lon: Double,
    ): Boolean =
        loadedRegions().any {
            lat in it.latMin..it.latMax && lon in it.lonMin..it.lonMax
        }

    /**
     * Makes sure peaks around the map centre are cached. Returns true when new peaks were stored,
     * so the caller can refresh the map source.
     */
    suspend fun ensureAround(
        lat: Double,
        lon: Double,
    ): Boolean {
        if (covered(lat, lon)) return false
        if (System.currentTimeMillis() - lastAttemptAt < COOLDOWN_MS) return false
        lastAttemptAt = System.currentTimeMillis()
        val dLat = 0.35
        val dLon = 0.45
        val latMin = (lat - dLat).coerceIn(-89.0, 89.0)
        val latMax = (lat + dLat).coerceIn(-89.0, 89.0)
        val lonMin = (lon - dLon).coerceIn(-179.0, 179.0)
        val lonMax = (lon + dLon).coerceIn(-179.0, 179.0)
        val query =
            "[out:json][timeout:60];" +
                "node[\"natural\"=\"peak\"]($latMin,$lonMin,$latMax,$lonMax);out body;"
        val body = "data=${encode(query)}".toByteArray(Charsets.UTF_8)
        for (endpoint in endpoints) {
            val resp =
                PlatformHttp.request(
                    "POST",
                    endpoint,
                    mapOf("Content-Type" to "application/x-www-form-urlencoded"),
                    body,
                    maxBytes = 3_000_000,
                ) ?: continue
            if (resp.truncated || resp.status !in 200..299) continue
            val text = resp.body.toString(Charsets.UTF_8)
            if (!text.trimStart().startsWith("{")) continue
            val points = runCatching { parse(text) }.getOrDefault(emptyList())
            if (points.isEmpty()) continue
            val region =
                Region(
                    latMin = latMin,
                    lonMin = lonMin,
                    latMax = latMax,
                    lonMax = lonMax,
                    createdAt = System.currentTimeMillis(),
                    points = points,
                )
            return withContext(Dispatchers.IO) {
                runCatching {
                    PlatformFiles.ensureDirs()
                    PlatformFiles.writeText("$DIR/peaks-${region.createdAt}.json", json.encodeToString(Region.serializer(), region))
                    prune()
                    invalidate()
                    true
                }.getOrDefault(false)
            }
        }
        return false
    }

    private fun prune() {
        PlatformFiles
            .listFiles(DIR)
            .filter { it.endsWith(".json") }
            .sortedDescending()
            .drop(MAX_REGIONS)
            .forEach { PlatformFiles.delete("$DIR/$it") }
    }

    internal fun parse(text: String): List<Peak> {
        val root = json.parseToJsonElement(text).jsonObject
        val elements = root["elements"]?.jsonArray ?: return emptyList()
        val result = mutableListOf<Peak>()
        for (element in elements) {
            val o = element.jsonObject
            val tags = o["tags"]?.jsonObject ?: continue
            if (tags["natural"]?.jsonPrimitive?.contentOrNull != "peak") continue
            val lat = o["lat"]?.jsonPrimitive?.doubleOrNull ?: continue
            val lon = o["lon"]?.jsonPrimitive?.doubleOrNull ?: continue
            val id = o["id"]?.jsonPrimitive?.longOrNull ?: continue
            val name = tags["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: ""
            val rawEle = tags["ele"]?.jsonPrimitive?.contentOrNull
            val ele = rawEle?.let(::parseEle)
            result.add(Peak("peak-$id", name, lat, lon, ele))
            if (result.size >= 3000) break
        }
        return result.distinctBy { it.id }
    }

    private fun parseEle(text: String): Int? {
        val number =
            text
                .trim()
                .replace(',', '.')
                .takeWhile { it.isDigit() || it == '.' || it == '-' }
        return number.toDoubleOrNull()?.let { kotlin.math.round(it).toInt() }
    }

    private fun encode(text: String): String =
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
                        v == '*'.code ->
                        append(v.toChar())
                    v == ' '.code -> append('+')
                    else -> append("%%%02X".format(v))
                }
            }
        }
}
