package ru.azimut.app

import ru.azimut.app.ui.screens.formatControlOffset
import ru.azimut.app.ui.screens.mergeControlOffset
import ru.azimut.app.ui.screens.parseControlOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ControlOffsetsTest {
    @Test
    fun earlierMovesSurviveLaterOnes() {
        var offsets = emptyMap<String, String>()
        offsets = mergeControlOffset(offsets, "rec", -120f, 40f)
        offsets = mergeControlOffset(offsets, "route", 30f, -60f)
        offsets = mergeControlOffset(offsets, "menu", -10f, -220f)
        assertEquals(setOf("rec", "route", "menu"), offsets.keys)
        assertEquals(-120f to 40f, parseControlOffset(offsets["rec"]))
        assertEquals(30f to -60f, parseControlOffset(offsets["route"]))
        assertEquals(-10f to -220f, parseControlOffset(offsets["menu"]))
    }

    @Test
    fun movingTheSameControlAgainReplacesOnlyIt() {
        var offsets = mergeControlOffset(emptyMap(), "rec", 10f, 10f)
        offsets = mergeControlOffset(offsets, "route", 20f, 20f)
        offsets = mergeControlOffset(offsets, "rec", 99f, 88f)
        assertEquals(2, offsets.size)
        assertEquals(99f to 88f, parseControlOffset(offsets["rec"]))
        assertEquals(20f to 20f, parseControlOffset(offsets["route"]))
    }

    @Test
    fun formattingAndParsingRoundTrip() {
        assertEquals("5,-7", formatControlOffset(5.2f, -6.8f))
        assertEquals(0f to 0f, parseControlOffset(null))
        assertEquals(0f to 0f, parseControlOffset("broken"))
        assertTrue(parseControlOffset("12,-34").first == 12f)
    }
}
