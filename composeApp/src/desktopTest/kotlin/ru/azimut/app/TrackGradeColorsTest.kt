package ru.azimut.app

import org.junit.Assume.assumeTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.gpx.Gpx
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.ui.screens.computeGrades
import java.io.File

/**
 * Real-data check for the grade colouring pipeline: a recorded track plus the imported DEM must
 * produce per-segment grades, and those grades must land in the palette buckets. Skipped when the
 * developer data folder is absent (CI).
 */
class TrackGradeColorsTest {
    private val tracksDir =
        File(System.getProperty("user.home"), "Documents/Azimut/NavData/tracks")

    @Test
    fun `real track with DEM produces grade buckets`() {
        assumeTrue("no developer NavData", tracksDir.isDirectory)
        val trackFile =
            tracksDir
                .listFiles { f -> f.name.endsWith(".gpx") && f.length() > 50_000 }
                ?.maxByOrNull { it.length() }
        assumeTrue("no substantial track", trackFile != null)

        val track = Gpx.parseTracks(trackFile!!.readText()).maxByOrNull { it.points.size }
        assumeTrue("track too short", track != null && track.points.size > 100)

        val dem = DemStore()
        val first = track!!.points.first()
        assumeTrue(
            "DEM does not cover ${trackFile.name}",
            dem.hasTileFor(first.lat, first.lon),
        )

        val grades = computeGrades(track.points, dem)
        assertNotNull("grades must be computed for a DEM-covered track", grades)
        assertTrue("one grade per segment", grades!!.size == track.points.size - 1)
        val valid = grades.count { it >= 0f }
        assertTrue("a quarter of the segments sampled ($valid/${grades.size})", valid > grades.size / 4)
        assertTrue("some climb or descent exists", grades.any { it >= 3f })
        // Palette boundaries from MapWidgets.GRADE_COLORS: the demo area has real climbs.
        assertTrue("steep segments exist", grades.any { it >= 15f })
    }

    @Test
    fun `manual track inside DEM tile is covered`() {
        val dem = DemStore()
        assumeTrue("no DEM tiles at all", dem.hasTileFor(44.65, 38.61))
        val line =
            listOf(
                GeoPoint(44.6489, 38.6118),
                GeoPoint(44.6520, 38.6150),
                GeoPoint(44.6560, 38.6180),
            ).map { TrackPoint(it.lat, it.lon, altitude = 300.0, timeMillis = 0L) }
        assertTrue("grades for a short DEM-covered line", computeGrades(line, dem) != null)
    }
}
