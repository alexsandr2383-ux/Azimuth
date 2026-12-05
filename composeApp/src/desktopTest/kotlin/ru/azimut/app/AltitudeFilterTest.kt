package ru.azimut.app

import ru.azimut.app.core.model.AltitudeFilter
import ru.azimut.app.core.model.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AltitudeFilterTest {
    private fun points(vararg alt: Double?): List<TrackPoint> =
        alt.mapIndexed { i, h ->
            TrackPoint(44.0, 38.0, altitude = h, timeMillis = i * 1_000L)
        }

    @Test
    fun `isolated spike is replaced by its neighbours`() {
        val cleaned = AltitudeFilter.clean(points(100.0, 101.0, 902.0, 102.0, 103.0))
        assertTrue(cleaned.none { (it.altitude ?: 0.0) > 200.0 }, "spike must be gone: ${cleaned.map { it.altitude }}")
    }

    @Test
    fun `instant jump is clamped even without neighbours`() {
        val cleaned = AltitudeFilter.clean(points(100.0, 480.0))
        assertEquals(100.0, cleaned.last().altitude)
    }

    @Test
    fun `real climb survives`() {
        val climb = (0..20).map { i -> 100.0 + i * 2.0 }
        val cleaned = AltitudeFilter.clean(points(*climb.toTypedArray()))
        assertEquals(climb, cleaned.map { it.altitude })
    }

    @Test
    fun `missing altitudes stay missing`() {
        val cleaned = AltitudeFilter.clean(points(100.0, null, 120.0))
        assertEquals(listOf(100.0, null, 120.0), cleaned.map { it.altitude })
    }

    @Test
    fun `live sanitize clamps a glitch`() {
        val previous = TrackPoint(44.0, 38.0, altitude = 300.0, timeMillis = 1_000)
        val glitch = TrackPoint(44.0, 38.0, altitude = 900.0, timeMillis = 2_000)
        assertEquals(300.0, AltitudeFilter.sanitize(glitch, previous).altitude)
    }
}
