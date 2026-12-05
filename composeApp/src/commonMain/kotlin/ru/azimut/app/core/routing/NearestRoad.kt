package ru.azimut.app.core.routing

import ru.azimut.app.core.platform.PlatformHttp
import ru.azimut.app.core.model.GeoPoint

/**
 * "Get me out of here": finds the nearest road in OSM around a point.
 *
 * Uses the same Overpass mirrors as the POI/zone layers (JSON output, `out geom`). Offline this
 * simply reports failure — the caller then offers the base/rally/last-track-point targets.
 */
object NearestRoad {
    private val ENDPOINTS =
        listOf(
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://overpass.openstreetmap.ru/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.osm.jp/api/interpreter",
        )

    enum class Outcome { OK, NOT_FOUND, NO_NET }

    data class Result(
        val outcome: Outcome,
        val point: GeoPoint? = null,
        val name: String = "",
        val distanceMeters: Double = 0.0,
    )

    suspend fun find(
        lat: Double,
        lon: Double,
        radiusMeters: Int = 2_000,
    ): Result {
        val query =
            """
            [out:json][timeout:20];
            way(around:$radiusMeters,$lat,$lon)["highway"~"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|track|service|path)$"];
            out tags geom 12;
            """.trimIndent()
        var sawNetwork = false
        for (endpoint in ENDPOINTS) {
            val response =
                runCatching {
                    PlatformHttp.request(
                        "POST",
                        endpoint,
                        mapOf(
                            "User-Agent" to USER_AGENT,
                            "Content-Type" to "application/x-www-form-urlencoded",
                        ),
                        body = ("data=" + formEncode(query)).encodeToByteArray(),
                    )
                }.getOrNull() ?: continue
            sawNetwork = true
            val text = response.body.decodeToString()
            if (!text.contains("\"elements\"")) continue
            val point = parseNearest(text, lat, lon) ?: continue
            val name = point.first
            val target = point.second
            return Result(
                outcome = Outcome.OK,
                point = target,
                name = name,
                distanceMeters =
                    ru.azimut.app.core.model
                        .distanceMeters(GeoPoint(lat, lon), target),
            )
        }
        return Result(if (sawNetwork) Outcome.NOT_FOUND else Outcome.NO_NET)
    }

    /** Name and the closest vertex of the closest way. */
    private fun parseNearest(
        body: String,
        lat: Double,
        lon: Double,
    ): Pair<String, GeoPoint>? {
        val from = GeoPoint(lat, lon)
        var best: GeoPoint? = null
        var bestName = ""
        var bestDistance = Double.MAX_VALUE
        val ways = body.split("\"type\":\"way\"")
        for (chunk in ways.drop(1)) {
            val name =
                Regex("\"name\"\\s*:\\s*\"([^\"]*)\"")
                    .find(chunk)
                    ?.groupValues
                    ?.get(1)
                    .orEmpty()
            for (m in Regex("\"lat\"\\s*:\\s*(-?[0-9.]+)\\s*,\\s*\"lon\"\\s*:\\s*(-?[0-9.]+)").findAll(chunk)) {
                val p = GeoPoint(m.groupValues[1].toDoubleOrNull() ?: continue, m.groupValues[2].toDoubleOrNull() ?: continue)
                val d =
                    ru.azimut.app.core.model
                        .distanceMeters(from, p)
                if (d < bestDistance) {
                    bestDistance = d
                    best = p
                    bestName = name
                }
            }
        }
        val target = best ?: return null
        return bestName to target
    }

    private fun formEncode(text: String): String =
        buildString {
            for (ch in text) {
                when {
                    ch.isLetterOrDigit() || ch in "-_.~" -> append(ch)
                    ch == ' ' -> append('+')
                    else -> {
                        for (b in ch.toString().encodeToByteArray()) {
                            append('%').append(HEX[(b.toInt() shr 4) and 0xF]).append(HEX[b.toInt() and 0xF])
                        }
                    }
                }
            }
        }

    private const val HEX = "0123456789ABCDEF"
    private const val USER_AGENT = "Azimut/0.9.3 (personal offline navigation app; alexsandr23.83@mail.ru)"
}
