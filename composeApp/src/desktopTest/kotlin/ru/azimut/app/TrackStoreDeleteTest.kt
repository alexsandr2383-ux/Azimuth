package ru.azimut.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.storage.TrackStore

/**
 * Deleting a track must remove it from the journal list and keep a restorable copy in the trash.
 * The desktop report "stats disappear but the row stays" pointed at this path.
 */
class TrackStoreDeleteTest {
    private fun track(id: String): Track =
        Track(
            id = id,
            name = "Test $id",
            points = List(10) { TrackPoint(44.65 + it * 0.001, 38.61, altitude = 300.0, timeMillis = it * 1000L) },
            profile = "enduro",
            startedAt = 1_000_000L,
            distanceMeters = 1000.0,
            kind = "track",
        )

    @Test
    fun `delete removes the entry from the list and puts it in the trash`() {
        withTempHome {
            val store = TrackStore()
            store.save(track("del-1"))
            assertTrue("saved", store.list().any { it.id == "del-1" })

            assertTrue("delete returns true", store.delete("del-1"))

            assertEquals("journal list must not contain the deleted track", emptyList<String>(), store.list().map { it.id })
            assertTrue("trash keeps the track", store.listTrash().any { it.summary.id == "del-1" })
            assertFalse(
                "gpx removed",
                ru.azimut.app.core.platform.PlatformFiles
                    .exists("tracks/del-1.gpx"),
            )
        }
    }

    @Test
    fun `delete keeps the other tracks intact`() {
        withTempHome {
            val store = TrackStore()
            store.save(track("keep-1"))
            store.save(track("del-2"))

            store.delete("del-2")

            assertEquals(listOf("keep-1"), store.list().map { it.id })
            assertTrue(
                "other gpx still there",
                ru.azimut.app.core.platform.PlatformFiles
                    .exists("tracks/keep-1.gpx"),
            )
        }
    }
}
