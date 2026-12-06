package ru.azimut.app.ui.screens

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.core.routing.toPlannedTrack
import kotlin.time.Instant

/** Default name for a route that has none: «Маршрут» plus a short date-time. */
internal fun planDefaultName(
    prefix: String,
    now: Long,
    time: (Long) -> String,
): String = prefix + " " + time(now)

/**
 * A built route as a journal plan. A default-looking name («Маршрут …») is replaced with
 * «Маршрут dd.MM · длина», because the raw timestamp tells nothing.
 */
internal fun planTrackOf(
    result: RouteResult,
    name: String,
    profileId: String,
    prefix: String,
    now: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Track {
    val track = result.toPlannedTrack("plan-$now", name.ifBlank { "plan-$now" }, profileId, now)
    val isDefault = name.isBlank() || name.startsWith(prefix)
    if (!isDefault) return track
    val dt = Instant.fromEpochMilliseconds(now).toLocalDateTime(timeZone)
    val two: (Int) -> String = { it.toString().padStart(2, '0') }
    return track.copy(
        name =
            "$prefix ${two(dt.day)}.${two(dt.monthNumber)} · " +
                "%.1f км".format(track.distanceMeters / 1000),
    )
}
