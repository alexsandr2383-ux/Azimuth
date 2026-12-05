package ru.azimut.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.platform.SafScanPolicy
import ru.azimut.app.core.platform.contentUriFileName

/**
 * Rules of the SAF folder scan: the walk itself needs a real provider, but the decisions
 * (descend / skip / import) and the name fallback are pure and used to fail silently.
 */
class SafScanPolicyTest {
    private val exts = setOf("gpx", "kml", "mbtiles")

    @Test
    fun `extensions are matched case-insensitively without the dot`() {
        assertTrue(SafScanPolicy.isImportable("TRACK.GPX", exts))
        assertTrue(SafScanPolicy.isImportable("map.MbTiles", exts))
        assertFalse(SafScanPolicy.isImportable("notes.txt", exts))
        assertFalse(SafScanPolicy.isImportable("gpx", exts))
        assertEquals("gpx", SafScanPolicy.extensionOf("a.b.GPX"))
    }

    @Test
    fun `app-private folders are never walked into`() {
        listOf("Android", "data", "obb").forEach { name ->
            assertFalse("$name must be skipped", SafScanPolicy.shouldDescend(name, depth = 0, collected = 0))
        }
        assertTrue(SafScanPolicy.shouldDescend("Download", depth = 0, collected = 0))
    }

    @Test
    fun `walk stops at the depth and file limits`() {
        assertTrue(SafScanPolicy.shouldDescend("gpx", SafScanPolicy.MAX_DEPTH - 1, 0))
        assertFalse(SafScanPolicy.shouldDescend("gpx", SafScanPolicy.MAX_DEPTH, 0))
        assertTrue(SafScanPolicy.shouldDescend("gpx", 0, SafScanPolicy.MAX_FILES - 1))
        assertFalse(SafScanPolicy.shouldDescend("gpx", 0, SafScanPolicy.MAX_FILES))
    }

    @Test
    fun `content uri fallback decodes the document id`() {
        assertEquals(
            "track.gpx",
            contentUriFileName("content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload%2Fgpx%2Ftrack.gpx"),
        )
        assertEquals(
            "файл трека.gpx",
            contentUriFileName("content://p/tree/x/document/x%2F%D1%84%D0%B0%D0%B9%D0%BB%20%D1%82%D1%80%D0%B5%D0%BA%D0%B0.gpx"),
        )
        assertEquals("plain.gpx", contentUriFileName("content://p/document/plain.gpx"))
    }
}
