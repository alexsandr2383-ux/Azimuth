package ru.azimut.app

import ru.azimut.app.core.import.OsmandExport
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * OsmAnd keeps points and tracks in its private database; its `.osf` export is a zip
 * with GPX files inside. This is the only supported way to move them to Azimuth.
 */
class OsmandExportTest {
    private fun osf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private val favorites =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <gpx version="1.1" creator="OsmAnd" xmlns="http://www.topografix.com/GPX/1/1">
          <wpt lat="44.5" lon="38.5"><name>Кормушка</name><desc>Моя точка</desc></wpt>
          <wpt lat="44.6" lon="38.6"><name>Дом в лесу</name></wpt>
        </gpx>
        """.trimIndent()

    private val track =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <gpx version="1.1" creator="OsmAnd" xmlns="http://www.topografix.com/GPX/1/1">
          <trk><name>Трек из OsmAnd</name><trkseg>
            <trkpt lat="44.5" lon="38.5"><time>2026-12-01T10:00:00Z</time></trkpt>
            <trkpt lat="44.51" lon="38.51"><time>2026-12-01T10:05:00Z</time></trkpt>
          </trkseg></trk>
        </gpx>
        """.trimIndent()

    @Test
    fun importsFavoritesAndTracksFromArchive() {
        val parsed =
            OsmandExport.parse(
                osf(
                    "favorites/favorites.gpx" to favorites,
                    "tracks/2026-12-01.gpx" to track,
                ),
                "enduro",
            )
        assertEquals(2, parsed.waypoints.size)
        assertEquals("Кормушка", parsed.waypoints[0].name)
        assertEquals(1, parsed.tracks.size)
        assertEquals(2, parsed.tracks[0].points.size)
    }

    @Test
    fun ignoresNonGpxEntriesAndBrokenFiles() {
        val parsed =
            OsmandExport.parse(
                osf(
                    "settings.xml" to "<settings/>",
                    "favorites/favorites.gpx" to "<gpx><wpt lat=\"1\" lon=\"2\"><name>A</name></wpt></gpx>",
                    "tracks/broken.gpx" to "<gpx><trk><trkseg>",
                ),
                "enduro",
            )
        assertEquals(1, parsed.waypoints.size)
        assertTrue(parsed.tracks.isEmpty() || parsed.tracks.all { it.points.isNotEmpty() })
    }

    @Test
    fun emptyArchiveGivesNothing() {
        val parsed = OsmandExport.parse(osf("settings.xml" to "<x/>"), "enduro")
        assertTrue(parsed.waypoints.isEmpty() && parsed.tracks.isEmpty())
    }

    @Test
    fun nestedFoldersAreBothRead() {
        // A real .osf nests the tracks by year: tracks/2026/x.gpx, and favorites one level down.
        val parsed =
            OsmandExport.parse(
                osf(
                    "tracks/2026/x.gpx" to track,
                    "favorites/favorites.gpx" to favorites,
                ),
                "enduro",
            )
        assertEquals(1, parsed.tracks.size)
        assertEquals("Трек из OsmAnd", parsed.tracks[0].name)
        assertEquals(2, parsed.tracks[0].points.size)
        assertEquals(2, parsed.waypoints.size)
    }

    @Test
    fun corruptZipGivesEmptyWithoutThrowing() {
        val parsed = OsmandExport.parse("not a zip at all".toByteArray(Charsets.UTF_8), "enduro")
        assertTrue(parsed.waypoints.isEmpty() && parsed.tracks.isEmpty())
    }

    @Test
    fun zipWithoutGpxEntriesGivesEmpty() {
        // Valid zip, but no GPX inside: zero entries (the settings-only archive is covered above).
        val parsed = OsmandExport.parse(osf(), "enduro")
        assertTrue(parsed.waypoints.isEmpty() && parsed.tracks.isEmpty())
    }
}
