package ru.azimut.app.core.ai

import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.text.UiLanguage
import kotlinx.datetime.toLocalDateTime
import kotlin.math.cos
import kotlin.math.PI

/** A saved point/POI the namer may reference by name. */
data class NamedPlace(
    val name: String,
    val lat: Double,
    val lon: Double,
)

/**
 * Deterministic "smart" name for a recorded track: uses the names of saved places near the start
 * and the finish. No network, no model — the point is a name that says where the ride went.
 *
 * Falls back to `null` when nothing meaningful is nearby; the recorder then keeps its own
 * «Трек dd.MM HH:mm · длина».
 */
object TrackNamer {
    /** A place this close to the endpoint is considered the start/finish of the ride. */
    const val NEAR_METERS = 400.0

    fun suggest(
        track: Track,
        places: List<NamedPlace>,
    ): String? {
        if (track.points.size < 2 || places.isEmpty()) return null
        val first = track.points.first()
        val last = track.points.last()
        val named = places.filter { it.name.isNotBlank() }
        if (named.isEmpty()) return null
        val from = nearest(named, first.lat, first.lon)
        val to = nearest(named, last.lat, last.lon)
        val length = formatDistance(track.distanceMeters)
        val en = UiLanguage.en
        val fromName = from?.takeIf { distance(it, first.lat, first.lon) <= NEAR_METERS }?.name
        val toName =
            to
                ?.takeIf { distance(it, last.lat, last.lon) <= NEAR_METERS }
                ?.name
                ?.takeIf { it != fromName }
        // Two rides from the same base on one day would otherwise get identical names;
        // the start time keeps them apart without losing the readable route description.
        val stamp = timeStamp(track.startedAt)
        val suffix = if (stamp != null) " · $stamp" else ""
        return when {
            fromName != null && toName != null ->
                "$fromName ${if (en) "to" else "→"} $toName · $length$suffix"
            // One known endpoint: the place name alone reads better than a preposition.
            toName != null -> "$toName · $length$suffix"
            fromName != null -> "$fromName · $length$suffix"
            else -> null
        }
    }

    /** `dd.MM HH:mm` in the device time zone; null when the track has no start time. */
    private fun timeStamp(startedAt: Long): String? {
        if (startedAt <= 0) return null
        return runCatching {
            val dt =
                kotlin.time.Instant
                    .fromEpochMilliseconds(startedAt)
                    .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
            val day = dt.day.toString().padStart(2, '0')
            val month = dt.monthNumber.toString().padStart(2, '0')
            val hour = dt.hour.toString().padStart(2, '0')
            val minute = dt.minute.toString().padStart(2, '0')
            "$day.$month $hour:$minute"
        }.getOrNull()
    }

    private fun nearest(
        places: List<NamedPlace>,
        lat: Double,
        lon: Double,
    ): NamedPlace? = places.minByOrNull { distance(it, lat, lon) }

    /** Fast local distance: fine over a few hundred metres (equirectangular approximation). */
    internal fun distance(
        place: NamedPlace,
        lat: Double,
        lon: Double,
    ): Double {
        val dLat = (place.lat - lat) * 111_320.0
        val dLon = (place.lon - lon) * 111_320.0 * cos(lat * PI / 180.0)
        return kotlin.math.sqrt(dLat * dLat + dLon * dLon)
    }
}
