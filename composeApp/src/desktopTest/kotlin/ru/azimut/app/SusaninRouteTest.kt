package ru.azimut.app

import kotlinx.coroutines.runBlocking
import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.KIND_ROUTE
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.core.routing.RouteError
import ru.azimut.app.core.routing.SusaninRoute
import ru.azimut.app.core.routing.toPlannedTrack
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Explorer («Сусанин») corridor: it must come out as a route, not as a background track. */
class SusaninRouteTest {
    /** DEM stub: no files are touched, heights come from the lambda. */
    private class FakeDem(
        private val height: (Double, Double) -> Double?,
    ) : DemStore("dem-test") {
        override fun heightAt(
            lat: Double,
            lon: Double,
        ): Double? = height(lat, lon)
    }

    private val from = GeoPoint(44.0, 38.0)
    private val to = GeoPoint(44.01, 38.0)

    @Test
    fun flatCorridorBecomesAnExperimentalRoute() {
        val result =
            runBlocking {
                SusaninRoute.build(from, to, FakeDem { _, _ -> 100.0 })
            }
        assertEquals(SusaninRoute.Obstacle.NONE, result.obstacle)
        val route = assertNotNull(result.route)
        assertTrue(route.ok, "corridor must be a usable route")
        assertEquals(RouteError.NONE, route.error)
        assertTrue(route.experimental, "corridor must be marked experimental")
        assertTrue(route.points.size >= 44, "corridor is sampled every 25 m, got ${route.points.size}")
        assertTrue(route.distanceMeters in 1_100..1_130, "1 degree step is ~1112 m, got ${route.distanceMeters}")
        assertEquals(0, route.ascendMeters)
        assertEquals(0, route.maxGradePercent)
        assertTrue(route.timeSeconds > 0, "corridor needs a time estimate")
        assertTrue(route.points.all { it.altitude != null }, "DEM heights must travel with the points")
        // The planned track keeps the «Сусанин» mark so the journal can show it.
        val plan = route.toPlannedTrack("plan-1", "Прямой", "enduro", 1_000L)
        assertEquals(KIND_ROUTE, plan.kind)
        assertTrue(plan.susanin)
        assertFalse(plan.points.any { it.trail })
    }

    @Test
    fun steepCorridorIsRefused() {
        // 0.01 degrees north is ~1112 m; 400 m of rise is ~36 %, above the 30 % limit.
        val result =
            runBlocking {
                SusaninRoute.build(from, to, FakeDem { lat, _ -> (lat - 44.0) * 40_000.0 })
            }
        assertEquals(SusaninRoute.Obstacle.STEEPER, result.obstacle)
        assertNull(result.route)
        assertTrue(result.maxGradePercent > SusaninRoute.MAX_GRADE_PERCENT)
    }

    @Test
    fun corridorWithoutDemIsNotOffered() {
        val result =
            runBlocking {
                SusaninRoute.build(from, to, FakeDem { _, _ -> null })
            }
        assertEquals(SusaninRoute.Obstacle.NO_DEM, result.obstacle)
        assertNull(result.route)
    }

    @Test
    fun veryShortHopIsNotACorridor() {
        val result =
            runBlocking {
                SusaninRoute.build(GeoPoint(44.0, 38.0), GeoPoint(44.0001, 38.0), FakeDem { _, _ -> 100.0 })
            }
        assertNull(result.route)
        assertTrue(abs(result.lengthMeters) < 25.0)
    }

    @Test
    fun normalRouteIsNotMarkedExperimental() {
        val plain = RouteResult(points = listOf(from, to))
        assertFalse(plain.experimental)
        assertFalse(plain.toPlannedTrack("plan-2", "Дорога", "enduro", 1_000L).susanin)
    }
}
