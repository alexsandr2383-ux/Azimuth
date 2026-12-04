package ru.azimut.app

import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.poi.PoiCache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * PoiCache parses Overpass JSON into categorised POI entries offline; the cache is
 * filled from a network response, so malformed or unnamed nodes must never leak in.
 */
class PoiCacheOverpassTest {
    @Test
    fun parsesNamedNodeWithAmenity() {
        val body =
            """
            {"elements":[
              {"type":"node","id":101,"lat":44.5,"lon":38.5,
               "tags":{"amenity":"cafe","name":"Кафе у дороги"}}
            ]}
            """.trimIndent()
        val entries = PoiCache.parseOverpass(body)
        assertEquals(1, entries.size)
        assertEquals("poi-osm-101", entries[0].id)
        assertEquals("Кафе у дороги", entries[0].name)
        assertEquals(44.5, entries[0].lat, 1e-9)
        assertEquals(38.5, entries[0].lon, 1e-9)
        assertEquals(PoiTypes.FOOD, entries[0].category)
    }

    @Test
    fun skipsNodeWithoutName() {
        val body =
            """
            {"elements":[
              {"type":"node","id":1,"lat":44.0,"lon":38.0,"tags":{"amenity":"cafe"}},
              {"type":"node","id":2,"lat":44.1,"lon":38.1,"tags":{"amenity":"cafe","name":"  "}},
              {"type":"way","id":3,"lat":44.2,"lon":38.2,"tags":{"amenity":"cafe","name":"Кафе"}},
              {"type":"node","id":4,"lat":44.3,"lon":38.3,"tags":{"amenity":"cafe","name":"Есть имя"}}
            ]}
            """.trimIndent()
        val entries = PoiCache.parseOverpass(body)
        assertEquals(1, entries.size)
        assertEquals("Есть имя", entries[0].name)
        assertEquals(PoiTypes.FOOD, entries[0].category)
    }

    @Test
    fun brokenJsonGivesEmptyList() {
        assertTrue(PoiCache.parseOverpass("{").isEmpty())
        assertTrue(PoiCache.parseOverpass("not json").isEmpty())
        assertTrue(PoiCache.parseOverpass("""{"version":0.6}""").isEmpty())
    }
}
