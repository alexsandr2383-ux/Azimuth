package ru.azimut.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.sync.LocalFolderStorage
import ru.azimut.app.core.sync.SyncEngine
import java.io.File

/**
 * Sync against a real folder on disk (the USB/local-folder mode): upload, then a one-sided remote
 * edit comes back, then a delete on the remote side must not delete the local file.
 */
class LocalFolderSyncTest {
    @Test
    fun `folder sync uploads and pulls one-sided edits`() =
        withTempHome { temp ->
            PlatformFiles.ensureDirs()
            val remoteDir = File(temp, "remote").apply { mkdirs() }
            val storage = LocalFolderStorage(remoteDir.absolutePath)

            PlatformFiles.writeText("points.json", """[{"id":"a"}]""")
            PlatformFiles.writeText("tracks/index.json", "[]")
            val first = runBlocking { SyncEngine.run(storage) }
            assertTrue("first run must not fail: $first", first is SyncEngine.Result.Done)
            assertEquals("""[{"id":"a"}]""", File(remoteDir, "points.json").readText())

            // Remote-only edit with a newer mtime must be pulled into the local root.
            val remotePoints = File(remoteDir, "points.json")
            remotePoints.writeText("""[{"id":"b"}]""")
            remotePoints.setLastModified(System.currentTimeMillis() + 5_000)
            val second = runBlocking { SyncEngine.run(storage) }
            assertTrue("second run must not fail: $second", second is SyncEngine.Result.Done)
            assertEquals("""[{"id":"b"}]""", PlatformFiles.readText("points.json"))

            // Deleting remotely must not delete the local copy (sync never removes data).
            assertTrue(remotePoints.delete())
            runBlocking { SyncEngine.run(storage) }
            assertEquals("local file must survive remote deletion", """[{"id":"b"}]""", PlatformFiles.readText("points.json"))
            assertTrue("file is re-uploaded", File(remoteDir, "points.json").isFile)
        }

    @Test
    fun `folder sync writes conflict copies when both sides changed`() =
        withTempHome { temp ->
            PlatformFiles.ensureDirs()
            val remoteDir = File(temp, "remote").apply { mkdirs() }
            val storage = LocalFolderStorage(remoteDir.absolutePath)

            PlatformFiles.writeText("points.json", "local-v1")
            runBlocking { SyncEngine.run(storage) }

            PlatformFiles.writeText("points.json", "local-v2")
            File(remoteDir, "points.json").writeText("remote-v2")
            // Same second: the engine treats a near tie with different content as a conflict.
            val stamp = File(remoteDir, "points.json").lastModified()
            File(PlatformFiles.navDataRoot(), "points.json").setLastModified(stamp)

            val result = runBlocking { SyncEngine.run(storage) }
            assertTrue("run must not fail: $result", result is SyncEngine.Result.Done)
            val conflicts = (result as SyncEngine.Result.Done).conflictCopies
            assertTrue("a conflict copy must be kept", conflicts >= 1)

            val copies = (File(PlatformFiles.navDataRoot()).listFiles() ?: emptyArray()) + (remoteDir.listFiles() ?: emptyArray())
            val conflictCopies = copies.filter { it.name.startsWith("conflict-") }
            assertTrue("conflict copy file exists: ${copies.map { it.name }}", conflictCopies.isNotEmpty())
        }
}
