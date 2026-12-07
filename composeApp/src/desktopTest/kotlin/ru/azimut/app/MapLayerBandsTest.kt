package ru.azimut.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Guards the POI/peak zoom bands in the Android style: clusters/clipped layers must not drift
 * silently when someone edits min/max zooms by hand.
 */
class MapLayerBandsTest {
    private val source: String by lazy {
        File("src/androidMain/kotlin/ru/azimut/app/ui/map/PlatformMap.android.kt").readText()
    }

    @Test
    fun pointsAndPeaksKeepAgreedZoomBands() {
        // Low-zoom icons: 8..12; full icons from 12; names from 13; peaks from 11.4.
        assertTrue(source.contains("minZoom = 8f"), "point icons start at z8")
        assertTrue(source.contains("maxZoom = 12f"), "compact icons end at z12")
        assertTrue(source.contains("minZoom = 12f"), "full icons start at z12")
        assertTrue(source.contains("Expression.stop(13f, 10f)"), "names fade in at z13")
        assertTrue(source.contains("minZoom = 11.4f"), "peaks start at z11.4")
    }
}
