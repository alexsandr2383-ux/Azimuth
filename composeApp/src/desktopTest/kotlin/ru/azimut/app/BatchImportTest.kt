package ru.azimut.app

import kotlinx.coroutines.runBlocking
import ru.azimut.app.core.import.BatchImport
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The desktop "Инструменты" screen imports a whole folder of mixed files; a broken file
 * must not stop the batch, and every imported waypoint must keep the file it came from.
 */
class BatchImportTest {
    private val gpx =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
          <wpt lat="44.100000" lon="39.100000"><name>Точка из GPX</name></wpt>
          <trk><name>Трек из GPX</name><trkseg>
            <trkpt lat="44.100000" lon="39.100000"><ele>300</ele></trkpt>
            <trkpt lat="44.101000" lon="39.101000"><ele>310</ele></trkpt>
          </trkseg></trk>
        </gpx>
        """.trimIndent()

    private val kml =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <kml xmlns="http://www.opengis.net/kml/2.2"><Document>
          <Placemark><name>Трек из KML</name>
            <LineString><coordinates>39.2,44.2,0 39.201,44.201,0</coordinates></LineString>
          </Placemark>
        </Document></kml>
        """.trimIndent()

    private val wpt =
        """
        OziExplorer Waypoint File Version 1.1
        WGS 84
        Reserved 2
        Reserved 3
        1,Точка WPT,44.300000,39.300000,0,0,0,0,0,0,0,0,0,0,0,0,0,0
        """.trimIndent()

    private fun tempDir(): File = Files.createTempDirectory("azimut-batch").toFile()

    @Test
    fun importsEverySupportedFileAndReportsTheBrokenOne() =
        runBlocking {
            val dir = tempDir()
            try {
                File(dir, "a.gpx").writeText(gpx, Charsets.UTF_8)
                File(dir, "b.kml").writeText(kml, Charsets.UTF_8)
                // OziExplorer files are windows-1251, not UTF-8.
                File(dir, "c.wpt").writeBytes(
                    wpt.toByteArray(
                        java.nio.charset.Charset
                            .forName("windows-1251"),
                    ),
                )
                File(dir, "broken.gpx").writeText("<gpx><trk><trkseg>", Charsets.UTF_8)
                File(dir, "notes.txt").writeText("not an import", Charsets.UTF_8)

                val listing =
                    ru.azimut.app.core.sync
                        .LocalFolderStorage(dir.absolutePath)
                        .listAll()
                        .map { it.path }
                val outcome = BatchImport.fromFolder(dir.absolutePath, "enduro")

                assertEquals(4, outcome.totalFiles, "listing=$listing failed=${outcome.failed}")
                assertEquals(3, outcome.importedFiles, "outcome=$outcome")
                assertEquals(listOf("broken.gpx"), outcome.failed.map { it.substringAfterLast('/') })
                assertEquals(2, outcome.tracks.size)
                assertEquals(2, outcome.waypoints.size, "outcome=$outcome")
                assertTrue(outcome.waypoints.any { it.name == "Точка из GPX" && it.source == "a.gpx" })
                assertTrue(outcome.waypoints.any { it.name == "Точка WPT" && it.source == "c.wpt" })
                assertTrue(outcome.tracks.all { it.points.size >= 2 })
            } finally {
                dir.deleteRecursively()
            }
        }

    @Test
    fun emptyFolderGivesEmptyOutcome() =
        runBlocking {
            val dir = tempDir()
            try {
                val listing =
                    ru.azimut.app.core.sync
                        .LocalFolderStorage(dir.absolutePath)
                        .listAll()
                        .map { it.path }
                val outcome = BatchImport.fromFolder(dir.absolutePath, "enduro")
                assertEquals(0, outcome.totalFiles)
                assertEquals(0, outcome.importedFiles)
                assertTrue(outcome.failed.isEmpty())
                assertTrue(outcome.tracks.isEmpty() && outcome.waypoints.isEmpty())
            } finally {
                dir.deleteRecursively()
            }
        }

    @Test
    fun singleFileParsingRejectsUnknownContent() {
        assertNotNull(BatchImport.parseOne("x.gpx", gpx.toByteArray(), "enduro"))
        assertNull(BatchImport.parseOne("x.gpx", "<gpx><trk>".toByteArray(), "enduro"))
        assertNull(BatchImport.parseOne("x.docx", byteArrayOf(1, 2, 3), "enduro"))
    }
}
