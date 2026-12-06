package ru.azimut.app

import kotlinx.coroutines.runBlocking
import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.KIND_ROUTE
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.routing.RouteError
import ru.azimut.app.core.routing.RouteResult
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

    private fun corridor(
        stops: List<GeoPoint>,
        dem: DemStore,
    ): SusaninRoute.Result = runBlocking { SusaninRoute.build(stops, dem) }

    @Test
    fun flatCorridorBecomesAnExperimentalRoute() {
        val result = corridor(listOf(from, to), FakeDem { _, _ -> 100.0 })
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
    fun corridorGoesThroughEveryViaPoint() {
        // A detour far to the east: the corridor must be longer than the straight line and visit it.
        val via = GeoPoint(44.005, 38.02)
        val result = corridor(listOf(from, via, to), FakeDem { _, _ -> 100.0 })
        val route = assertNotNull(result.route)
        val straight = distanceMeters(from, to)
        assertTrue(route.distanceMeters > straight * 1.5, "detour must be longer than the direct line")
        // Some sampled point must sit close to the via: it was really visited.
        val nearest = route.points.minOf { distanceMeters(it, via) }
        assertTrue(nearest < 50.0, "corridor misses the via point by ${nearest.toInt()} m")
        // The shared boundary point of the two legs is not duplicated.
        assertTrue(route.points.size >= 90, "two legs must both be sampled, got ${route.points.size}")
    }

    @Test
    fun steepCorridorIsRefused() {
        // 0.01 degrees north is ~1112 m; 400 m of rise is ~36 %, above the 30 % limit.
        val result = corridor(listOf(from, to), FakeDem { lat, _ -> (lat - 44.0) * 40_000.0 })
        assertEquals(SusaninRoute.Obstacle.STEEPER, result.obstacle)
        assertNull(result.route)
        assertTrue(result.maxGradePercent > SusaninRoute.MAX_GRADE_PERCENT)
    }

    @Test
    fun steepLegAnywhereRefusesTheWholeCorridor() {
        // Flat first leg, a wall on the second one.
        val via = GeoPoint(44.005, 38.0)
        val result =
            corridor(listOf(from, via, to), FakeDem { lat, _ -> if (lat < 44.0049) 100.0 else 400.0 })
        assertEquals(SusaninRoute.Obstacle.STEEPER, result.obstacle)
        assertNull(result.route)
    }

    @Test
    fun corridorWithoutDemIsNotOffered() {
        val result = corridor(listOf(from, to), FakeDem { _, _ -> null })
        assertEquals(SusaninRoute.Obstacle.NO_DEM, result.obstacle)
        assertNull(result.route)
    }

    @Test
    fun veryShortHopIsNotACorridor() {
        val result = corridor(listOf(GeoPoint(44.0, 38.0), GeoPoint(44.0001, 38.0)), FakeDem { _, _ -> 100.0 })
        assertNull(result.route)
        assertEquals(SusaninRoute.Obstacle.TOO_SHORT, result.obstacle)
        assertTrue(abs(result.lengthMeters) < 25.0)
    }

    @Test
    fun shortLegBetweenLongOnesIsJustAConnection() {
        // Via 5 m from the start: it must not void the whole corridor.
        val near = GeoPoint(44.0, 38.00005)
        val result = corridor(listOf(from, near, to), FakeDem { _, _ -> 100.0 })
        val route = assertNotNull(result.route)
        assertTrue(route.points.any { distanceMeters(it, near) < 25.0 })
    }

    @Test
    fun normalRouteIsNotMarkedExperimental() {
        val plain = RouteResult(points = listOf(from, to))
        assertFalse(plain.experimental)
        assertFalse(plain.toPlannedTrack("plan-2", "Дорога", "enduro", 1_000L).susanin)
    }
}
