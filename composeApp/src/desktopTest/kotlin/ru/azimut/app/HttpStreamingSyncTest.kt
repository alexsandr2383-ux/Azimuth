package ru.azimut.app

import com.sun.net.httpserver.HttpServer
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.sync.LanHttpStorage
import ru.azimut.app.core.sync.WebDavStorage
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WebDAV/LAN clients must move a 40 MB body through streams, not through ByteArray. */
class HttpStreamingSyncTest {
    private val size = 40 * 1024 * 1024
    private var server: HttpServer? = null
    private val uploaded = AtomicLong()
    private var oldHome: String? = null
    private var home: File? = null

    @BeforeTest
    fun setUp() {
        oldHome = System.getProperty("user.home")
        home =
            java.nio.file.Files
                .createTempDirectory("azimuth-http-stream")
                .toFile()
        System.setProperty("user.home", home!!.absolutePath)
        PlatformFiles.ensureDirs()
        server =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/dav/") { exchange ->
                    when (exchange.requestMethod) {
                        "GET" -> {
                            exchange.sendResponseHeaders(200, size.toLong())
                            exchange.responseBody.use { out ->
                                val chunk = ByteArray(1024 * 1024)
                                var left = size
                                while (left > 0) {
                                    val n = minOf(left, chunk.size)
                                    out.write(chunk, 0, n)
                                    left -= n
                                }
                            }
                        }
                        "PUT" -> {
                            var total = 0L
                            exchange.requestBody.use { input ->
                                val chunk = ByteArray(1024 * 1024)
                                while (true) {
                                    val n = input.read(chunk)
                                    if (n < 0) break
                                    total += n
                                }
                            }
                            uploaded.set(total)
                            exchange.sendResponseHeaders(201, -1)
                            exchange.close()
                        }
                        else -> {
                            exchange.sendResponseHeaders(405, -1)
                            exchange.close()
                        }
                    }
                }
                start()
            }
    }

    @AfterTest
    fun tearDown() {
        server?.stop(0)
        System.setProperty("user.home", oldHome)
        home?.deleteRecursively()
    }

    private fun base(): String = "http://127.0.0.1:${server!!.address.port}"

    @Test
    fun webDavStreamsBothWays() {
        val dav = WebDavStorage(base() + "/dav", "", "")
        val down = PlatformFiles.newTempPath("dav-down")
        runBlocking { assertTrue(dav.downloadTo("big.bin", down)) }
        assertEquals(size.toLong(), File(down).length())

        val up = PlatformFiles.newTempPath("dav-up")
        File(up).outputStream().use { out ->
            val chunk = ByteArray(1024 * 1024)
            repeat(size / chunk.size) { out.write(chunk) }
        }
        runBlocking { assertTrue(dav.uploadFrom("big.bin", up)) }
        assertEquals(size.toLong(), uploaded.get())
    }

    @Test
    fun lanStreamsBothWays() {
        val lan = LanHttpStorage(base() + "/dav", "token")
        val down = PlatformFiles.newTempPath("lan-down")
        runBlocking { assertTrue(lan.downloadTo("big.bin", down)) }
        assertEquals(size.toLong(), File(down).length())

        val up = PlatformFiles.newTempPath("lan-up")
        File(up).outputStream().use { out ->
            val chunk = ByteArray(1024 * 1024)
            repeat(size / chunk.size) { out.write(chunk) }
        }
        runBlocking { assertTrue(lan.uploadFrom("big.bin", up)) }
        assertEquals(size.toLong(), uploaded.get())
    }
}
