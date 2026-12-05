package ru.azimut.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.dem.SlopeShade
import ru.azimut.app.core.platform.PlatformFiles
import java.nio.file.Files

/** The slope overlay must classify steepness in the same buckets the legend shows. */
class SlopeShadeTest {
    @Test
    fun `gentle ground is transparent`() {
        assertEquals(0, SlopeShade.colorFor(0.0))
        assertEquals(0, SlopeShade.colorFor(4.9))
    }

    @Test
    fun `buckets follow the legend`() {
        val colors = SlopeShade.CLASSES.map { it.color }
        // A class includes its own upper bound, so exactly 5° is already painted.
        assertEquals(colors[1], SlopeShade.colorFor(5.0))
        assertEquals(colors[1], SlopeShade.colorFor(10.0))
        assertEquals(colors[2], SlopeShade.colorFor(15.0))
        assertEquals(colors[3], SlopeShade.colorFor(22.0))
        assertEquals(colors[4], SlopeShade.colorFor(60.0))
    }

    @Test
    fun `legend is ordered and opaque enough to see`() {
        val degrees = SlopeShade.CLASSES.map { it.maxDegrees }
        assertTrue("bounds grow", degrees.zipWithNext().all { (a, b) -> a < b })
        assertTrue("colours have alpha", SlopeShade.CLASSES.drop(1).all { (it.color ushr 24) > 0x40 })
    }

    /**
     * A synthetic tile whose height grows 20 m per 1201-cell column (≈92.8 m per cell) has a
     * ~12° slope: every interior pixel must get the 10–15° colour.
     */
    @Test
    fun `render paints slopes by bucket`() {
        val oldHome = System.getProperty("user.home")
        val temp = Files.createTempDirectory("azimuth-slope").toFile()
        System.setProperty("user.home", temp.absolutePath)
        try {
            PlatformFiles.ensureDirs()
            val size = 1201
            val bytes = ByteArray(size * size * 2)
            var i = 0
            for (row in 0 until size) {
                for (col in 0 until size) {
                    val value = 100 + col * 20
                    bytes[i] = ((value shr 8) and 0xFF).toByte()
                    bytes[i + 1] = (value and 0xFF).toByte()
                    i += 2
                }
            }
            PlatformFiles.writeBytes("dem/N47E041.hgt", bytes)
            val tile = SlopeShade.render(DemStore(), "N47E041")
            assertTrue("tile renders", tile != null)
            val pixels = tile!!.pixels
            val center = pixels[(tile.height / 2) * tile.width + tile.width / 2]
            assertEquals(
                "12° falls into the 10–15° bucket",
                SlopeShade.colorFor(12.0),
                center,
            )
            assertTrue("some pixels are painted", pixels.any { (it ushr 24) > 0 })
        } finally {
            System.setProperty("user.home", oldHome)
            temp.deleteRecursively()
        }
    }
}
