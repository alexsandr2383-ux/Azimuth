package ru.azimut.app

import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.KIND_ROUTE
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.ui.screens.planDefaultName
import ru.azimut.app.ui.screens.planTrackOf
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlanNamingTest {
    private val result =
        RouteResult(
            distanceMeters = 4_200,
            points = listOf(GeoPoint(44.0, 38.0), GeoPoint(44.01, 38.0)),
        )

    @Test
    fun defaultNameUsesPrefixAndClock() {
        assertEquals("Маршрут 13.11 01:20", planDefaultName("Маршрут", 1_000L) { "13.11 01:20" })
    }

    @Test
    fun blankNameBecomesDateAndLength() {
        // 2025-11-13 10:00 UTC
        val now = 1_763_028_000_000L
        val track = planTrackOf(result, "", "enduro", "Маршрут", now, TimeZone.UTC)
        assertEquals(KIND_ROUTE, track.kind)
        assertTrue(track.name.startsWith("Маршрут 13.11 · "), "got ${track.name}")
        assertTrue(track.name.endsWith("км"), "got ${track.name}")
        assertEquals("enduro", track.profile)
    }

    @Test
    fun customNameIsKept() {
        val track = planTrackOf(result, "К водопаду", "mtb", "Маршрут", 0L, TimeZone.UTC)
        assertEquals("К водопаду", track.name)
        assertEquals("mtb", track.profile)
    }
}
