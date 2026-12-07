package ru.azimut.app

import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.sync.LocalFolderStorage
import ru.azimut.app.core.sync.SyncEngine
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A map bigger than the old 32 MB cap must sync through temp files, not RAM. */
class LargeSyncTest {
    private var oldHome: String? = null
    private var home: File? = null
    private var remoteDir: File? = null

    @BeforeTest
    fun setUp() {
        oldHome = System.getProperty("user.home")
        home = Files.createTempDirectory("azimuth-large-sync").toFile()
        remoteDir = Files.createTempDirectory("azimuth-large-remote").toFile()
        System.setProperty("user.home", home!!.absolutePath)
        PlatformFiles.ensureDirs()
    }

    @AfterTest
    fun tearDown() {
        System.setProperty("user.home", oldHome)
        home?.deleteRecursively()
        remoteDir?.deleteRecursively()
    }

    private fun writeBig(
        file: File,
        bytes: Int,
    ) {
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { out ->
            val chunk = ByteArray(1024 * 1024)
            var left = bytes
            while (left > 0) {
                val n = minOf(left, chunk.size)
                out.write(chunk, 0, n)
                left -= n
            }
        }
    }

    @Test
    fun fortyMegabyteMapUploadsAndDownloads() {
        val size = 40 * 1024 * 1024
        val local = File(PlatformFiles.navDataRoot(), "maps/big.mbtiles")
        writeBig(local, size)
        val storage = LocalFolderStorage(remoteDir!!.absolutePath)

        val up = runBlocking { SyncEngine.run(storage) }
        assertTrue(up is SyncEngine.Result.Done, "upload result: $up")
        assertEquals(1, (up as SyncEngine.Result.Done).uploaded)
        assertEquals(size.toLong(), File(remoteDir, "maps/big.mbtiles").length())

        assertTrue(local.delete())
        val down = runBlocking { SyncEngine.run(storage) }
        assertTrue(down is SyncEngine.Result.Done, "download result: $down")
        assertEquals(1, (down as SyncEngine.Result.Done).downloaded)
        assertEquals(size.toLong(), local.length())
    }
}
