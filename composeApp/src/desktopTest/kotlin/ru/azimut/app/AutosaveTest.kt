package ru.azimut.app

import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.storage.TrackStore
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Autosave used to rewrite the whole GPX on every flush (O(N^2) bytes for a long ride).
 * It now appends chunk files; these tests pin the round trip and the chunk rollover.
 */
class AutosaveTest {
    private var oldHome: String? = null
    private var temp: java.io.File? = null

    @BeforeTest
    fun setUp() {
        oldHome = System.getProperty("user.home")
        temp = Files.createTempDirectory("azimuth-autosave").toFile()
        System.setProperty("user.home", temp!!.absolutePath)
    }

    @AfterTest
    fun tearDown() {
        System.setProperty("user.home", oldHome)
        temp?.deleteRecursively()
    }

    private fun track(
        points: Int,
        id: String = "t-1",
    ): Track =
        Track(
            id = id,
            name = "Тест",
            profile = "enduro",
            startedAt = 1_700_000_000_000L,
            points =
                (0 until points).map {
                    TrackPoint(
                        lat = 55.0 + it * 1e-5,
                        lon = 37.0 + it * 1e-5,
                        altitude = 100.0 + it,
                        timeMillis = 1_700_000_000_000L + it * 1_000L,
                    )
                },
            susanin = true,
        )

    @Test
    fun roundTripsAcrossChunkBoundary() {
        val store = TrackStore()
        val original = track(450)
        store.autosave(original)

        val restored = assertNotNull(store.loadAutosave())
        assertEquals(450, restored.points.size)
        assertEquals("t-1", restored.id)
        assertEquals("Тест", restored.name)
        assertEquals("enduro", restored.profile)
        assertTrue(restored.susanin)
        assertEquals(original.points.last().lat, restored.points.last().lat, 1e-12)
        assertEquals(original.points.last().altitude!!, restored.points.last().altitude!!, 1e-9)
    }

    @Test
    fun growingTrackKeepsOnlyLatestState() {
        val store = TrackStore()
        store.autosave(track(10))
        store.autosave(track(210))
        store.autosave(track(415))

        val restored = assertNotNull(store.loadAutosave())
        assertEquals(415, restored.points.size)
    }

    @Test
    fun newTrackReplacesPreviousAutosave() {
        val store = TrackStore()
        store.autosave(track(300, id = "t-1"))
        store.autosave(track(5, id = "t-2"))

        val restored = assertNotNull(store.loadAutosave())
        assertEquals("t-2", restored.id)
        assertEquals(5, restored.points.size)
    }

    @Test
    fun clearRemovesChunks() {
        val store = TrackStore()
        store.autosave(track(250))
        store.clearAutosave()
        assertNull(store.loadAutosave())
        assertTrue(PlatformFiles.listFiles("tracks").none { it.startsWith("autosave-") })
    }
}
