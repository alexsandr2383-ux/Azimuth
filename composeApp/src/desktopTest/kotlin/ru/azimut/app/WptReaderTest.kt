package ru.azimut.app

import ru.azimut.app.core.import.WptReader
import java.nio.charset.Charset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * OziExplorer `.wpt` files are windows-1251 tables; the import must read Russian names
 * without mojibake and keep the same fields the GPX import provides.
 */
class WptReaderTest {
    private fun cp1251(text: String): ByteArray = text.toByteArray(Charset.forName("windows-1251"))

    private val header =
        """
        OziExplorer Waypoint File Version 1.1
        WGS 84
        Reserved 2
        geocaching.su
        """.trimIndent()

    @Test
    fun parsesNameCoordinatesAndDescription() {
        val file =
            header + "\n" +
                "1,TR204,44.24346666,38.99356664,37838.0000000,117,1,6,0,65535,Лысая Ольгинская от PNL,2,0,0,-777,6,0,17\n" +
                "2,TR258,44.60338332,38.47088334,37894.0000000,117,1,6,0,65535,Пшадский водопад,2,0,0,120,6,0,17\n"
        val points = WptReader.parse(cp1251(file))
        assertEquals(2, points.size)

        val first = points[0]
        assertEquals("TR204", first.name)
        assertEquals("Лысая Ольгинская от PNL", first.description)
        assertEquals(44.24346666, first.lat, 1e-9)
        assertEquals(38.99356664, first.lon, 1e-9)
        // -777 in the altitude field means "not set".
        assertEquals(null, first.altitude)
        assertEquals("imported", first.kind)
        assertTrue(first.isPoi)

        // Real altitude is kept.
        assertEquals(120.0, points[1].altitude!!, 1e-9)
    }

    @Test
    fun descriptionWithCommaKeepsItsTail() {
        val file =
            header + "\n" +
                "1,TR1,44.1,38.1,37838.0,117,1,6,0,65535,Роща, у реки,2,0,0,-777,6,0,17\n"
        val points = WptReader.parse(cp1251(file))
        assertEquals(1, points.size)
        assertEquals("Роща, у реки", points[0].description)
    }

    @Test
    fun stableIdsForRepeatImport() {
        val file = header + "\n1,TR1,44.1,38.1,37838.0,117,1,6,0,65535,Имя,2,0,0,-777,6,0,17\n"
        val first = WptReader.parse(cp1251(file)).single().id
        val second = WptReader.parse(cp1251(file)).single().id
        assertEquals(first, second)
    }

    @Test
    fun emptyFileAndHeaderOnlyGiveNothing() {
        assertTrue(WptReader.parse(cp1251("")).isEmpty())
        assertTrue(WptReader.parse(cp1251(header + "\n")).isEmpty())
    }

    @Test
    fun shortLineWithoutTailTakesDescriptionAtIndexTen() {
        // 17 fields: no 7-field Ozi tail, so the description is a single field at index 10.
        val file =
            header + "\n" +
                "1,TR1,44.1,38.1,37838.0,117,1,6,0,65535,Описание без хвоста,2,0,0,-777,6,0\n"
        val point = WptReader.parse(cp1251(file)).single()
        assertEquals("Описание без хвоста", point.description)
        assertEquals(null, point.altitude)
    }

    @Test
    fun zeroAltitudeIsKeptAsZero() {
        // "0" is a real sea-level altitude, not the -777 "none" marker.
        val file =
            header + "\n" +
                "1,TR1,44.1,38.1,37838.0,117,1,6,0,65535,Нулевая высота,2,0,0,0,6,0,17\n"
        val point = WptReader.parse(cp1251(file)).single()
        assertEquals(0.0, point.altitude!!, 1e-9)
    }

    @Test
    fun skipsBrokenLines() {
        val file =
            header + "\n" +
                "1,TR1,44.1,38.1,37838.0,117,1,6,0,65535,ok,2,0,0,-777,6,0,17\n" +
                "2,TR2,not-a-number,38.1\n" +
                "3,TR3,200.0,38.1\n"
        assertEquals(1, WptReader.parse(cp1251(file)).size)
    }
}
