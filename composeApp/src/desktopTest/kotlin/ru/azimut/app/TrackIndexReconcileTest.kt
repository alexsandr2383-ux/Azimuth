package ru.azimut.app

import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.storage.TrackStore

/**
 * The journal is driven by `tracks/index.json`; a GPX that never made it there stayed invisible
 * forever (five such tracks were found on the desktop). The background rebuild must heal that.
 */
class TrackIndexReconcileTest {
    private fun track(id: String): Track =
        Track(
            id = id,
            name = "Test $id",
            points = List(10) { TrackPoint(44.65 + it * 0.001, 38.61, altitude = 300.0, timeMillis = 1_000_000L + it * 1000L) },
            profile = "enduro",
            startedAt = 1_000_000L,
            distanceMeters = 1000.0,
            kind = "track",
        )

    @Test
    fun `rebuildIfStale re-adds a gpx the index lost`() {
        withTempHome {
            val store = TrackStore()
            store.save(track("kept-1"))
            store.save(track("hidden-1"))

            // Imitate a crash between the GPX write and the index write.
            val partial = store.list().filterNot { it.id == "hidden-1" }
            PlatformFiles.writeText("tracks/index.json", Json.encodeToString(partial))
            assertFalse("index must not list it", store.list().any { it.id == "hidden-1" })

            val healed = store.rebuildIfStale()

            assertTrue("rebuild returns the merged index", healed?.any { it.id == "hidden-1" } == true)
            assertTrue("index healed on disk", store.list().any { it.id == "hidden-1" })
            assertTrue("other tracks survive", store.list().any { it.id == "kept-1" })
        }
    }

    @Test
    fun `rebuildIfStale does nothing when the index matches the files`() {
        withTempHome {
            val store = TrackStore()
            store.save(track("only-1"))

            assertNull("nothing to heal", store.rebuildIfStale())
        }
    }
}
