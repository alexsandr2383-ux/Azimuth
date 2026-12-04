package ru.azimut.app

import ru.azimut.app.ui.screens.trackFileName
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * «Все треки в папку…» builds one GPX per journal entry: Windows forbids
 * \ / : * ? " < > | in names, and two tracks may be called the same.
 */
class ToolsScreenTest {

    @Test
    fun trackFileNameSanitizesWindowsForbiddenCharacters() {
        assertEquals("a_b_c.gpx", trackFileName("a/b:c"))
        assertEquals("q_w.gpx", trackFileName("q?w"))
        assertEquals("x_y_z.gpx", trackFileName("x|y*z"))
        assertEquals("route.gpx", trackFileName("   "))
    }

    @Test
    fun repeatedTrackNamesGetNumericSuffixes() {
        assertEquals("ride.gpx", trackFileName("ride", 1))
        assertEquals("ride-2.gpx", trackFileName("ride", 2))
        assertEquals("ride-3.gpx", trackFileName("ride", 3))
    }
}
