package ru.azimut.app

import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.dem.TrackElevation
import ru.azimut.app.core.model.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The card's «Набор / Сброс» and the elevation chart must survive single GPS altitude
 * spikes: a -84 m reading inside a 300 m profile used to add ~400 m both ways.
 */
class ElevationSpikeTest {
    /** No DEM tile here, so the recorded GPS altitude is used as the fallback source. */
    private object NoDem : DemStore() {
        override fun heightAt(
            lat: Double,
            lon: Double,
        ): Double? = null
    }

    private fun track(altitudes: List<Double?>): List<TrackPoint> =
        altitudes.mapIndexed { i, altitude ->
            TrackPoint(lat = 55.0 + i * 0.0002, lon = 37.0, altitude = altitude)
        }

    /** Evenly spaced heights from [from] to [to]; a smooth, noise-free series. */
    private fun ramp(
        from: Double,
        to: Double,
        points: Int,
    ): MutableList<Double> = MutableList(points) { from + (to - from) * it / (points - 1) }

    @Test
    fun singleSpikeIsNotSummedAsGainAndLoss() {
        val altitudes = ramp(300.0, 315.0, 300)
        altitudes[150] = -84.0
        val profile = TrackElevation.analyze(track(altitudes), NoDem)

        assertTrue(profile.hasData)
        // A 15 m climb: realistic gain, no absurd loss; the old code produced ~400 m of each.
        assertTrue(profile.ascendMeters in 1.0..100.0, "ascend=${profile.ascendMeters}")
        assertTrue(profile.descendMeters in 0.0..100.0, "descend=${profile.descendMeters}")
        // The chart series must not carry the -84 m dip either.
        assertTrue((profile.minMeters ?: 0.0) >= 250.0, "min=${profile.minMeters}")
    }

    @Test
    fun smoothClimbGivesGainOnly() {
        val profile = TrackElevation.analyze(track(ramp(100.0, 200.0, 101)), NoDem)

        assertTrue(profile.hasData)
        assertEquals(100.0, profile.ascendMeters, 5.0)
        assertEquals(0.0, profile.descendMeters, 5.0)
    }

    @Test
    fun trackWithoutHeightsGivesZero() {
        val profile = TrackElevation.analyze(track(List(50) { null }), NoDem)

        assertFalse(profile.hasData)
        assertEquals(0.0, profile.ascendMeters, 0.0)
        assertEquals(0.0, profile.descendMeters, 0.0)
    }

    @Test
    fun twoAdjacentSpikesDoNotBreakTheResult() {
        val altitudes = ramp(300.0, 320.0, 300)
        altitudes[100] = -84.0
        altitudes[101] = -80.0
        val profile = TrackElevation.analyze(track(altitudes), NoDem)

        assertTrue(profile.hasData)
        // Both spikes sit inside one 5-point window, so they are dropped as a pair.
        assertEquals(20.0, profile.ascendMeters, 5.0)
        assertEquals(0.0, profile.descendMeters, 5.0)
        assertTrue((profile.minMeters ?: 0.0) >= 250.0, "min=${profile.minMeters}")
    }
}
