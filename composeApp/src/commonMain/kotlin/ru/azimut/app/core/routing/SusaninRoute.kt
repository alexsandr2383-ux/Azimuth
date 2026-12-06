package ru.azimut.app.core.routing

import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.model.distanceMeters
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Clock

/**
 * Explorer («Сусанин») fallback: a straight experimental corridor when BRouter refuses to find a
 * road at all.
 *
 * BRouter can only route along OSM ways, so a missing link (two roads that almost touch) means "no
 * route". This builds the direct line instead, but only after checking the DEM: if the corridor
 * climbs or drops steeper than [MAX_GRADE_PERCENT], the shortcut is treated as impassable and is
 * not offered.
 */
object SusaninRoute {
    const val MAX_GRADE_PERCENT = 30.0
    private const val STEP_METERS = 25.0
    private const val MAX_STEPS = 2_000

    enum class Obstacle { NONE, STEEPER, NO_DEM }

    data class Result(
        val track: Track?,
        val obstacle: Obstacle,
        val maxGradePercent: Double,
        val lengthMeters: Double,
    )

    suspend fun build(
        from: GeoPoint,
        to: GeoPoint,
        dem: DemStore,
        name: String = "Экспериментальный маршрут",
    ): Result {
        val total = distanceMeters(from, to)
        if (total < STEP_METERS) return Result(null, Obstacle.NONE, 0.0, total)
        val steps = (total / STEP_METERS).toInt().coerceIn(1, MAX_STEPS)
        val points = ArrayList<GeoPoint>(steps + 1)
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            points += interpolate(from, to, t)
        }
        val heights = points.map { dem.heightAt(it.lat, it.lon) }
        if (heights.count { it == null } > heights.size / 2) {
            return Result(null, Obstacle.NO_DEM, 0.0, total)
        }
        var worst = 0.0
        var length = 0.0
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val d = distanceMeters(a, b)
            length += d
            val ha = heights[i - 1] ?: continue
            val hb = heights[i] ?: continue
            if (d < 1.0) continue
            val grade = kotlin.math.abs(hb - ha) / d * 100.0
            if (grade > worst) worst = grade
        }
        if (worst > MAX_GRADE_PERCENT) {
            return Result(null, Obstacle.STEEPER, worst, length)
        }
        val now = Clock.System.now().toEpochMilliseconds()
        val track =
            Track(
                id = "susanin-$now",
                name = name,
                profile = "enduro",
                startedAt = now,
                points =
                    points.mapIndexed { index, point ->
                        TrackPoint(
                            lat = point.lat,
                            lon = point.lon,
                            altitude = heights[index],
                            timeMillis = now + index * 1_000L,
                            susanin = true,
                        )
                    },
                distanceMeters = length,
                susanin = true,
                kind = ru.azimut.app.core.model.KIND_ROUTE,
            )
        return Result(track, Obstacle.NONE, worst, length)
    }

    /** Great-circle interpolation (spherical linear interpolation on the unit sphere). */
    private fun interpolate(
        from: GeoPoint,
        to: GeoPoint,
        t: Double,
    ): GeoPoint {
        val lat1 = Math.toRadians(from.lat)
        val lon1 = Math.toRadians(from.lon)
        val lat2 = Math.toRadians(to.lat)
        val lon2 = Math.toRadians(to.lon)
        val d =
            2 *
                kotlin.math.asin(
                    sqrt(
                        sin((lat2 - lat1) / 2).let { it * it } +
                            cos(lat1) * cos(lat2) * sin((lon2 - lon1) / 2).let { it * it },
                    ),
                )
        if (d < 1e-9 || d > Math.PI - 1e-9) return to
        val a = sin((1 - t) * d) / sin(d)
        val b = sin(t * d) / sin(d)
        val x = a * cos(lat1) * cos(lon1) + b * cos(lat2) * cos(lon2)
        val y = a * cos(lat1) * sin(lon1) + b * cos(lat2) * sin(lon2)
        val z = a * sin(lat1) + b * sin(lat2)
        val lat = atan2(z, sqrt(x * x + y * y))
        val lon = atan2(y, x)
        return GeoPoint(Math.toDegrees(lat), Math.toDegrees(lon))
    }
}
