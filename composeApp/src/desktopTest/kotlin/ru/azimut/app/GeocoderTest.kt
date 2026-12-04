package ru.azimut.app

import ru.azimut.app.core.geocode.Geocoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Online place search: both platforms only had coordinates and saved points, so looking
 * up a village or a ridge needed another device.
 */
class GeocoderTest {
    private val nominatimJson =
        """
        [
          {
            "place_id": 123,
            "lat": "44.6097222",
            "lon": "40.1005556",
            "display_name": "Каменномостский, Майкопский район, Адыгея, Россия",
            "name": "Каменномостский"
          },
          {
            "place_id": 124,
            "lat": "44.0",
            "lon": "39.0",
            "display_name": "Плато Лаго-Наки, Адыгея, Россия"
          },
          {
            "place_id": 125,
            "lon": "39.5",
            "display_name": "Без координат"
          }
        ]
        """.trimIndent()

    @Test
    fun parsesPlacesAndSkipsBrokenEntries() {
        val hits = Geocoder.parse(nominatimJson)
        assertEquals(2, hits.size)
        val first = hits.first()
        assertEquals("Каменномостский", first.name)
        assertEquals("Майкопский район, Адыгея, Россия", first.details)
        assertEquals(44.6097222, first.lat, 1e-6)
        assertEquals(40.1005556, first.lon, 1e-6)
        // No "name" field: the first display-name part is used.
        assertEquals("Плато Лаго-Наки", hits[1].name)
    }

    @Test
    fun brokenBodyGivesEmptyList() {
        assertTrue(Geocoder.parse("").isEmpty())
        assertTrue(Geocoder.parse("not json").isEmpty())
        assertTrue(Geocoder.parse("{}").isEmpty())
        assertTrue(Geocoder.parse("[1, 2, 3]").isEmpty())
    }

    @Test
    fun urlEncodesCyrillicAndKeepsRequiredParameters() {
        val url = Geocoder.buildUrl("Плато Лаго-Наки", "ru", 5)
        assertTrue(url.startsWith("https://nominatim.openstreetmap.org/search?"))
        assertTrue(url.contains("format=jsonv2"), url)
        assertTrue(url.contains("limit=5"), url)
        assertTrue(url.contains("accept-language=ru"), url)
        // Cyrillic is percent-encoded, spaces are %20, and there are no raw spaces.
        assertTrue(url.contains("q=%D0%9F%D0%BB%D0%B0%D1%82%D0%BE%20"), url)
        assertTrue(!url.contains(" "), url)
        assertTrue(Geocoder.buildUrl("a", "ru", 100).contains("limit=20"))
    }
}
