package ru.azimut.app

import ru.azimut.app.core.poi.Peaks
import kotlin.test.Test
import kotlin.test.assertEquals

/** Overpass peaks: unnamed summits must keep their elevation but lose the "Вершина" filler. */
class PeaksTest {
    @Test
    fun unnamedPeakKeepsOnlyElevation() {
        val json =
            """
            {"elements":[
              {"type":"node","id":1,"lat":43.9,"lon":39.9,
               "tags":{"natural":"peak","ele":"2854"}},
              {"type":"node","id":2,"lat":43.8,"lon":39.8,
               "tags":{"natural":"peak","name":"Фишт","ele":"2854 m"}}
            ]}
            """.trimIndent()
        val peaks = Peaks.parse(json)
        assertEquals(2, peaks.size)
        assertEquals("", peaks[0].name)
        assertEquals(2854, peaks[0].ele)
        assertEquals("Фишт", peaks[1].name)
        assertEquals(2854, peaks[1].ele)
    }
}
