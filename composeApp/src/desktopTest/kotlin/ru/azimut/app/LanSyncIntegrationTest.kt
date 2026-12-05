package ru.azimut.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.sync.LanHttpStorage
import ru.azimut.app.core.sync.LanSyncService

/**
 * End-to-end check of the LAN sync wire protocol: the real desktop server (JDK HttpServer) and the
 * real client (LanHttpStorage) against a temporary NavData root. Token and path guards are part of
 * the contract, so they are asserted too.
 */
class LanSyncIntegrationTest {
    @Test
    fun `server and client exchange files and reject bad requests`() =
        withTempHome {
            PlatformFiles.ensureDirs()
            PlatformFiles.writeText("settings.json", """{"language":"ru"}""")

            val info = LanSyncService.start()
            assertTrue("server must start", info != null)
            val port = info!!.port
            val token = info.token
            try {
                val client = LanHttpStorage("http://127.0.0.1:$port", token)

                val listed = runBlocking { client.listAll() }
                assertTrue("manifest lists settings.json", listed.any { it.path == "settings.json" })
                assertEquals(
                    """{"language":"ru"}""",
                    runBlocking { client.read("settings.json") }?.decodeToString(),
                )

                assertTrue(
                    "write reaches the server root",
                    runBlocking { client.write("tracks/index.json", "[]".toByteArray()) },
                )
                assertEquals("[]", PlatformFiles.readText("tracks/index.json"))

                assertTrue(
                    "path traversal must be rejected",
                    !runBlocking { client.write("../escape.txt", "x".toByteArray()) },
                )

                val wrongToken = LanHttpStorage("http://127.0.0.1:$port", "WRONGTOKEN12")
                assertNull("wrong token must not read", runBlocking { wrongToken.read("settings.json") })
            } finally {
                LanSyncService.stop()
            }
        }

    @Test
    fun `stop releases the server`() {
        val info = LanSyncService.start()
        assertTrue(info != null)
        assertTrue(LanSyncService.running)
        LanSyncService.stop()
        assertTrue("server must be stopped", !LanSyncService.running)
    }
}
