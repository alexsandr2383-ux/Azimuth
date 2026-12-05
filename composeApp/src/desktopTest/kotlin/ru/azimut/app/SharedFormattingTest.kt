package ru.azimut.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.text.UiLanguage
import ru.azimut.app.ui.map.poiLabelText

/**
 * First Android-side unit test: proves the `androidUnitTest` source set runs on the JVM, so
 * code shared with the desktop tests keeps one home. Keep it free of Android framework calls.
 */
class SharedFormattingTest {
    @Test
    fun `distance uses the ui language units`() {
        try {
            UiLanguage.code = "ru"
            assertEquals("250 м", formatDistance(250.0))
            assertEquals("1.2 км", formatDistance(1234.0))
            UiLanguage.code = "en"
            assertEquals("250 m", formatDistance(250.0))
            assertEquals("1.2 km", formatDistance(1234.0))
        } finally {
            UiLanguage.code = "ru"
        }
    }

    @Test
    fun `raw osm tags are not used as map labels`() {
        assertNull(poiLabelText("natural=spring"))
        assertNull(poiLabelText("amenity:drinking_water"))
        assertNull(poiLabelText("node/123"))
        assertEquals("Ильич", poiLabelText("  Ильич  "))
    }
}
