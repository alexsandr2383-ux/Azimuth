package ru.azimut.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.log.AppLog
import ru.azimut.app.core.map.MapStyles
import ru.azimut.app.core.platform.PlatformFiles

class SatelliteAndLoggingTest {
    @Test
    fun `satellite sources resolve and keep the legacy ids working`() {
        assertEquals(3, MapStyles.satelliteStyles.size)
        assertNotNull(MapStyles.satelliteByLayer("satellite_hd"))
        assertEquals("satellite_s2", MapStyles.satelliteByLayer("satellite_s2")?.cacheLayer)
        // Ids saved by older builds must not silently fall back to the street map.
        assertEquals("satellite_hd", MapStyles.satelliteByLayer("satellite_esri")?.cacheLayer)
        assertEquals("satellite_hd", MapStyles.satelliteByLayer("satellite_google")?.cacheLayer)
        assertNull(MapStyles.satelliteByLayer("esri_street"))
        assertTrue(MapStyles.satelliteOptions.any { it.first == "satellite_s2" })
        // Sentinel-2 stops at its native resolution; Esri goes deeper.
        assertTrue((MapStyles.satelliteByLayer("satellite_s2")?.maxZoom ?: 0) < 19)
    }

    @Test
    fun `desktop log lines land in NavData logs`() {
        // The Gradle test task redirects logs to build/test-logs; this test checks the default.
        System.clearProperty("azimut.logDir")
        withTempHome {
            AppLog.warn("TEST", "plain warning")
            AppLog.error("TEST", "with throwable", IllegalStateException("boom"))
            val file = File(PlatformFiles.navDataRoot(), "logs/azimut.log")
            assertTrue("log file created", file.isFile)
            val text = file.readText()
            assertTrue("tag present", text.contains("TEST: plain warning"))
            assertTrue("level present", text.contains("W TEST"))
            assertTrue("stack trace present", text.contains("boom"))
        }
    }
}
