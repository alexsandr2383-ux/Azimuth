package ru.azimut.app.core.geocode

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import ru.azimut.app.core.platform.PlatformHttp
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.distanceMeters

/** A place found by an online geocoder. */
data class PlaceHit(
    val name: String,
    val details: String,
    val lat: Double,
    val lon: Double,
)

/** Why an online search produced no results; empty results alone cannot tell. */
enum class GeocodeFailure {
    NO_NETWORK,
    SERVER,
    EMPTY,
}

data class GeocodeResult(
    val hits: List<PlaceHit>,
    val failure: GeocodeFailure?,
)

/**
 * Online place search through Nominatim (OpenStreetMap). Both platforms had only
 * coordinate input and saved-point filtering, so a village or a ridge had to be found
 * on another device first. The service asks for a real User-Agent and low request rates —
 * the UI debounces typing and cancels the previous request.
 */
object Geocoder {
    private const val ENDPOINT = "https://nominatim.openstreetmap.org/search"
    private const val USER_AGENT = "Azimuth/0.5.7 (offline navigation; alexsandr23.83@mail.ru)"

    suspend fun search(
        query: String,
        lang: String = "ru",
        limit: Int = 8,
        nearLat: Double? = null,
        nearLon: Double? = null,
    ): List<PlaceHit> = searchDetailed(query, lang, limit, nearLat, nearLon).hits

    /** Same as [search], but keeps the reason when nothing comes back. */
    suspend fun searchDetailed(
        query: String,
        lang: String = "ru",
        limit: Int = 8,
        nearLat: Double? = null,
        nearLon: Double? = null,
    ): GeocodeResult {
        val q = query.trim()
        if (q.length < 3) return GeocodeResult(emptyList(), GeocodeFailure.EMPTY)
        val url = buildUrl(q, lang, limit, nearLat, nearLon)
        val resp =
            PlatformHttp.request("GET", url, mapOf("User-Agent" to USER_AGENT))
                ?: return GeocodeResult(emptyList(), GeocodeFailure.NO_NETWORK)
        if (resp.status !in 200..299) return GeocodeResult(emptyList(), GeocodeFailure.SERVER)
        val parsed =
            runCatching { parse(resp.body.toString(Charsets.UTF_8)) }
                .getOrNull()
                ?: return GeocodeResult(emptyList(), GeocodeFailure.SERVER)
        if (parsed.isEmpty()) return GeocodeResult(emptyList(), GeocodeFailure.EMPTY)
        // Bias is not a hard filter (bounded=1 would drop good matches), so also sort by distance.
        val hits =
            if (nearLat != null && nearLon != null) {
                val near = GeoPoint(nearLat, nearLon)
                parsed.sortedBy { distanceMeters(GeoPoint(it.lat, it.lon), near) }
            } else {
                parsed
            }
        return GeocodeResult(hits, null)
    }

    /** Nominatim search URL with properly encoded query, language preference and viewport bias. */
    fun buildUrl(
        query: String,
        lang: String,
        limit: Int,
        nearLat: Double? = null,
        nearLon: Double? = null,
    ): String {
        val encoded = encode(query)
        val viewbox =
            if (nearLat != null && nearLon != null) {
                val span = 0.5
                val lonMin = (nearLon - span).coerceIn(-179.9, 179.9)
                val latMin = (nearLat - span).coerceIn(-89.9, 89.9)
                val lonMax = (nearLon + span).coerceIn(-179.9, 179.9)
                val latMax = (nearLat + span).coerceIn(-89.9, 89.9)
                "&viewbox=$lonMin,$latMin,$lonMax,$latMax"
            } else {
                ""
            }
        return "$ENDPOINT?format=jsonv2&addressdetails=0&limit=${limit.coerceIn(1, 20)}" +
            "&accept-language=${encode(lang)}&q=$encoded$viewbox"
    }

    /** Parses the `jsonv2` array; unknown or broken entries are skipped. */
    fun parse(body: String): List<PlaceHit> {
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonArray ?: return emptyList()
        return root.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val lat = obj.double("lat") ?: return@mapNotNull null
            val lon = obj.double("lon") ?: return@mapNotNull null
            val display = obj.str("display_name") ?: obj.str("name") ?: return@mapNotNull null
            val name = obj.str("name")?.takeIf { it.isNotBlank() } ?: display.substringBefore(',')
            val details =
                display
                    .removePrefix("$name,")
                    .trim()
                    .trimStart(',')
                    .trim()
            PlaceHit(name = name, details = details, lat = lat, lon = lon)
        }
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.double(key: String): Double? = (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()

    /** Percent-encoding for query parameters (UTF-8, space as %20). */
    private fun encode(value: String): String =
        buildString {
            value.encodeToByteArray().forEach { byte ->
                val c = byte.toInt() and 0xFF
                when {
                    c == 0x20 -> append("%20")
                    c in 0x30..0x39 ||
                        c in 0x41..0x5A ||
                        c in 0x61..0x7A ||
                        c == '-'.code ||
                        c == '_'.code ||
                        c == '.'.code ||
                        c == '~'.code -> append(c.toChar())
                    else -> append('%').append(HEX[c shr 4]).append(HEX[c and 0x0F])
                }
            }
        }

    private val HEX = "0123456789ABCDEF".toCharArray()
}
