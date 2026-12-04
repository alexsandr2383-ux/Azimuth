package ru.azimut.app

import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.points.PointMerge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Mass imports (POI areas, folders, .obf maps) used to append the same place again on
 * every run: the desktop database once grew to 1.2 million records for this reason.
 */
class PointMergeTest {
    private fun point(
        id: String,
        name: String,
        lat: Double,
        lon: Double,
        category: String = "water",
    ) = Waypoint(id = id, name = name, description = "", lat = lat, lon = lon, category = category)

    @Test
    fun sameContentWithDifferentIdsIsMerged() {
        val existing = listOf(point("a-1", "Родник", 44.1, 39.2))
        val incoming = listOf(point("b-1", "Родник", 44.1, 39.2))
        val merged = PointMerge.merge(existing, incoming)
        assertEquals(1, merged.size)
        assertEquals("b-1", merged.single().id, "the fresh record should be kept")
    }

    @Test
    fun coordinatesAreComparedWithAboutOneMetrePrecision() {
        val existing = listOf(point("a-1", "Родник", 44.100000, 39.200000))
        val incoming = listOf(point("b-1", "Родник", 44.100004, 39.200003))
        assertEquals(1, PointMerge.merge(existing, incoming).size)
        val faraway = listOf(point("c-1", "Родник", 44.101000, 39.200000))
        assertEquals(2, PointMerge.merge(existing, faraway).size)
    }

    @Test
    fun differentNameOrCategoryStaysSeparate() {
        val existing = listOf(point("a-1", "Родник", 44.1, 39.2))
        val other =
            listOf(
                point("b-1", "Родник 2", 44.1, 39.2),
                point("c-1", "Родник", 44.1, 39.2, category = "sight"),
            )
        assertEquals(3, PointMerge.merge(existing, other).size)
    }

    @Test
    fun repeatedImportIsIdempotent() {
        val base = List(50) { point("a-$it", "Точка $it", 44.0 + it * 0.001, 39.0) }
        val once = PointMerge.merge(base, base)
        val twice = PointMerge.merge(once, base)
        assertEquals(50, once.size)
        assertEquals(50, twice.size)
        assertTrue(twice.map { it.id }.toSet().size == 50)
    }

    @Test
    fun emptyInputsAreSafe() {
        assertEquals(0, PointMerge.merge(emptyList(), emptyList()).size)
        val one = listOf(point("a-1", "Точка", 44.0, 39.0))
        assertEquals(1, PointMerge.merge(one, emptyList()).size)
        assertEquals(1, PointMerge.merge(emptyList(), one).size)
    }
}
