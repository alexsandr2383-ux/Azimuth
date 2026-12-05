package ru.azimut.app.core.model

/**
 * Removes altitude spikes from a recorded track.
 *
 * A baro/GPS altitude never jumps by tens of metres between two consecutive points: such a
 * spike is a lost fix or a bad barometric sample. Left alone it wrecks the elevation chart,
 * the gain/loss totals and the grade colouring, so the value is replaced by the last good
 * one (and, for isolated spikes, by the median of its neighbours).
 */
object AltitudeFilter {
    /** Vertical jump allowed between neighbouring points regardless of the time gap. */
    const val MAX_STEP_METERS = 25.0

    /** Faster vertical rate than this is not plausible for a bike or a car. */
    const val MAX_RATE_MPS = 8.0

    /** Even over a long time gap this much vertical change between fixes is nonsense. */
    const val MAX_GAP_STEP_METERS = 100.0

    /** Replaces an isolated spike whose neighbours agree with each other. */
    private const val MEDIAN_SPIKE_METERS = 30.0

    /** Clamps one incoming point against the previous one; used live while recording. */
    fun sanitize(
        point: TrackPoint,
        previous: TrackPoint?,
    ): TrackPoint {
        val altitude = point.altitude ?: return point
        val previousAltitude = previous?.altitude ?: return point
        val dt = if (point.timeMillis > previous.timeMillis) (point.timeMillis - previous.timeMillis) / 1000.0 else 0.0
        val allowed = minOf(maxOf(MAX_STEP_METERS, MAX_RATE_MPS * dt), MAX_GAP_STEP_METERS)
        return if (kotlin.math.abs(altitude - previousAltitude) > allowed) {
            point.copy(altitude = previousAltitude)
        } else {
            point
        }
    }

    /** Returns the points with the altitude spikes removed; other fields are kept as is. */
    fun clean(points: List<TrackPoint>): List<TrackPoint> {
        if (points.size < 2) return points
        val pass1 = clampRate(points)
        return medianPass(pass1)
    }

    /** Holds the previous altitude when the jump exceeds what the elapsed time allows. */
    private fun clampRate(points: List<TrackPoint>): List<TrackPoint> {
        val out = ArrayList<TrackPoint>(points.size)
        var lastAltitude: Double? = null
        var lastTime = 0L
        for (point in points) {
            val altitude = point.altitude
            if (altitude == null || altitude.isNaN()) {
                out += point
                continue
            }
            val previous = lastAltitude
            if (previous != null) {
                val dt = if (point.timeMillis > lastTime) (point.timeMillis - lastTime) / 1000.0 else 0.0
                val allowed = minOf(maxOf(MAX_STEP_METERS, MAX_RATE_MPS * dt), MAX_GAP_STEP_METERS)
                if (kotlin.math.abs(altitude - previous) > allowed) {
                    out += point.copy(altitude = previous)
                    continue
                }
            }
            out += point
            lastAltitude = point.altitude
            lastTime = point.timeMillis
        }
        return out
    }

    /** Replaces a single out-of-place value sitting between two consistent neighbours. */
    private fun medianPass(points: List<TrackPoint>): List<TrackPoint> {
        val out = ArrayList<TrackPoint>(points.size)
        for (i in points.indices) {
            val current = points[i]
            val h = current.altitude
            val before = points.getOrNull(i - 1)?.altitude
            val after = points.getOrNull(i + 1)?.altitude
            if (h == null || before == null || after == null) {
                out += current
                continue
            }
            val median = median3(before, h, after)
            val neighboursAgree = kotlin.math.abs(before - after) < MEDIAN_SPIKE_METERS
            val spike = kotlin.math.abs(h - median) > MEDIAN_SPIKE_METERS
            out += if (neighboursAgree && spike) current.copy(altitude = median) else current
        }
        return out
    }

    private fun median3(
        a: Double,
        b: Double,
        c: Double,
    ): Double =
        when {
            a > b && a > c -> maxOf(b, c)
            b > a && b > c -> maxOf(a, c)
            else -> maxOf(a, b)
        }
}
