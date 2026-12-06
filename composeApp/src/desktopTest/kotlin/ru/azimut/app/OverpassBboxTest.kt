package ru.azimut.app

import ru.azimut.app.core.protected.OverpassZones
import kotlin.test.Test
import kotlin.test.assertEquals

class OverpassBboxTest {
    @Test
    fun bboxCoversTheRequestedArea() {
        // Krasnodar, +-0.25 degrees.
        assertEquals(
            "44.41756209822631,37.99301360955698,44.91756209822631,38.49301360955698",
            OverpassZones.bboxFor(44.66756209822631, 38.24301360955698, 0.25),
        )
    }

    @Test
    fun bboxStaysInsideValidCoordinates() {
        val north = OverpassZones.bboxFor(89.9, 179.9, 1.0).split(",")
        assertEquals("88.9", north[0])
        assertEquals("89.0", north[2])
        assertEquals("178.9", north[1])
        assertEquals("179.0", north[3])
        val south = OverpassZones.bboxFor(-89.9, -179.9, 1.0).split(",")
        assertEquals("-89.0", south[0])
        assertEquals("-88.9", south[2])
        assertEquals("-179.0", south[1])
        assertEquals("-178.9", south[3])
    }

    @Test
    fun bboxIsSmallForAnOrdinaryPoint() {
        val parts = OverpassZones.bboxFor(45.0, 39.0, 0.25).split(",").map { it.toDouble() }
        assertEquals(0.5, parts[2] - parts[0], 1e-9)
        assertEquals(0.5, parts[3] - parts[1], 1e-9)
    }
}
