package ru.azimut.app.core.routing

import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.distanceMeters
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Explorer («Сусанин») fallback: a straight experimental corridor when BRouter refuses to find a
 * road at all.
 *
 * BRouter can only route along OSM ways, so a missing link (two roads that almost touch) means "no
 * route". This builds the direct line instead, but only after checking the DEM: if the corridor
 * climbs or drops steeper than [MAX_GRADE_PERCENT], the shortcut is treated as impassable and is
 * not offered.
 *
 * The result is a [RouteResult] with [RouteResult.experimental] set, not a track: it is drawn with
 * the route line, gets the usual route card («Очистить», «Сохранить / GPX», «Вести по маршруту»)
 * and is never added to the shown background tracks.
 */
object SusaninRoute {
    const val MAX_GRADE_PERCENT = 30.0
    private const val STEP_METERS = 25.0
    private const val MAX_STEPS = 2_000

    /** Time estimate for a straight off-road line: slower than any road on purpose. */
    private const val CORRIDOR_SPEED_MPS = 4.0

    enum class Obstacle { NONE, STEEPER, NO_DEM, TOO_SHORT }

    data class Result(
        val route: RouteResult?,
        val obstacle: Obstacle,
        val maxGradePercent: Double,
        val lengthMeters: Double,
    )

    private class Leg(
        val points: List<GeoPoint>,
        val heights: List<Double?>,
        val length: Double,
        val worst: Double,
        val ascend: Double,
        val descent: Double,
        val obstacle: Obstacle,
    )

    /**
     * Straight corridor through [stops]: the start, every via point in order and the finish.
     * Each leg is sampled and checked separately, so a via point is really visited.
     */
    suspend fun build(
        stops: List<GeoPoint>,
        dem: DemStore,
    ): Result {
        if (stops.size < 2) return Result(null, Obstacle.TOO_SHORT, 0.0, 0.0)
        val points = ArrayList<GeoPoint>()
        val heights = ArrayList<Double?>()
        var length = 0.0
        var ascend = 0.0
        var descent = 0.0
        var worst = 0.0
        for (i in 1 until stops.size) {
            val leg = leg(stops[i - 1], stops[i], dem)
            when (leg.obstacle) {
                Obstacle.NO_DEM -> return Result(null, Obstacle.NO_DEM, worst, length)
                Obstacle.STEEPER -> return Result(null, Obstacle.STEEPER, leg.worst, length + leg.length)
                else -> Unit
            }
            // Neighbouring legs share their boundary point: do not draw it twice.
            val from = if (points.isEmpty()) 0 else 1
            for (k in from until leg.points.size) {
                points += leg.points[k]
                heights += leg.heights[k]
            }
            length += leg.length
            ascend += leg.ascend
            descent += leg.descent
            if (leg.worst > worst) worst = leg.worst
        }
        if (length < STEP_METERS) return Result(null, Obstacle.TOO_SHORT, worst, length)
        val route =
            RouteResult(
                distanceMeters = length.roundToInt(),
                ascendMeters = ascend.roundToInt(),
                descentMeters = descent.roundToInt(),
                timeSeconds = (length / CORRIDOR_SPEED_MPS).roundToInt(),
                points = points.mapIndexed { index, point -> GeoPoint(point.lat, point.lon, heights[index]) },
                maxGradePercent = worst.roundToInt(),
                experimental = true,
            )
        return Result(route, Obstacle.NONE, worst, length)
    }

    /** One straight leg: sampled every [STEP_METERS], DEM-checked. */
    private fun leg(
        from: GeoPoint,
        to: GeoPoint,
        dem: DemStore,
    ): Leg {
        val total = distanceMeters(from, to)
        val steps = if (total < STEP_METERS) 1 else (total / STEP_METERS).toInt().coerceIn(1, MAX_STEPS)
        val legPoints = ArrayList<GeoPoint>(steps + 1)
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            legPoints += interpolate(from, to, t)
        }
        val heights = legPoints.map { dem.heightAt(it.lat, it.lon) }
        if (heights.count { it == null } > heights.size / 2) {
            return Leg(legPoints, heights, total, 0.0, 0.0, 0.0, Obstacle.NO_DEM)
        }
        var worst = 0.0
        var length = 0.0
        var ascend = 0.0
        var descent = 0.0
        for (i in 1 until legPoints.size) {
            val a = legPoints[i - 1]
            val b = legPoints[i]
            val d = distanceMeters(a, b)
            length += d
            val ha = heights[i - 1] ?: continue
            val hb = heights[i] ?: continue
            if (hb > ha) ascend += hb - ha else descent += ha - hb
            if (d < 1.0) continue
            val grade = kotlin.math.abs(hb - ha) / d * 100.0
            if (grade > worst) worst = grade
        }
        val obstacle = if (worst > MAX_GRADE_PERCENT) Obstacle.STEEPER else Obstacle.NONE
        return Leg(legPoints, heights, length, worst, ascend, descent, obstacle)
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
