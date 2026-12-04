package ru.azimut.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.storage.PointsBackup

class PointsBackupTest {
    @Test
    fun `rotation keeps exactly three newest snapshots`() {
        val names =
            listOf(
                "points-1700000000001.json",
                "points-1700000000002.json",
                "points-1700000000003.json",
                "points-1700000000004.json",
            )
        val victims = PointsBackup.prune(names)
        assertEquals(listOf(names.first()), victims)
        assertTrue("three must survive", names.size - victims.size == PointsBackup.KEEP)
    }

    @Test
    fun `rotation never touches unrelated backup files`() {
        val unrelated = listOf("azimuth-2026-01-01.zip", "settings-1.json")
        assertTrue(PointsBackup.prune(unrelated).isEmpty())
    }

    @Test
    fun `fewer snapshots than the limit are all kept`() {
        val names = listOf("points-1.json", "points-2.json")
        assertTrue(PointsBackup.prune(names).isEmpty())
        assertTrue(PointsBackup.prune(emptyList()).isEmpty())
    }
}
