package ru.azimut.app

import ru.azimut.app.core.ai.NamedPlace
import ru.azimut.app.core.ai.TrackNamer
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.text.UiLanguage
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackNamerTest {
    private fun track(
        firstLat: Double = 44.6000,
        firstLon: Double = 38.1000,
        lastLat: Double = 44.6100,
        lastLon: Double = 38.1100,
        distanceMeters: Double = 12_300.0,
        startedAt: Long = 0,
    ): Track =
        Track(
            id = "t1",
            name = "Трек 06.12 21:30",
            profile = "enduro",
            startedAt = startedAt,
            points =
                listOf(
                    TrackPoint(firstLat, firstLon),
                    TrackPoint(lastLat, lastLon),
                ),
            distanceMeters = distanceMeters,
        )

    @AfterTest
    fun resetLanguage() {
        UiLanguage.code = "ru"
    }

    @Test
    fun namesRideBetweenTwoKnownPlaces() {
        UiLanguage.code = "ru"
        val places =
            listOf(
                NamedPlace("Адербиевка", 44.6000, 38.1000),
                NamedPlace("Грозовые Ворота", 44.6100, 38.1100),
                NamedPlace("База", 44.9000, 38.9000),
            )
        val name = TrackNamer.suggest(track(), places)
        assertEquals("Адербиевка → Грозовые Ворота · 12.3 км", name)
    }

    @Test
    fun namesOnlyTheFinishWhenStartIsWild() {
        UiLanguage.code = "ru"
        val places = listOf(NamedPlace("База", 44.9000, 38.9000))
        val name =
            TrackNamer.suggest(
                track(firstLat = 44.6000, firstLon = 38.1000, lastLat = 44.9001, lastLon = 38.9001),
                places,
            )
        assertEquals("База · 12.3 км", name)
    }

    @Test
    fun givesUpWithoutNearbyPlaces() {
        UiLanguage.code = "ru"
        val places = listOf(NamedPlace("Далеко", 55.0, 37.0))
        assertNull(TrackNamer.suggest(track(), places))
    }

    @Test
    fun englishWordingIsUsedForEnglishUi() {
        UiLanguage.code = "en"
        val places =
            listOf(
                NamedPlace("Base", 44.6000, 38.1000),
                NamedPlace("Falls", 44.6100, 38.1100),
            )
        val name = TrackNamer.suggest(track(), places)
        assertEquals("Base to Falls · 12.3 km", name)
    }

    @Test
    fun samePlaceOnBothEndsIsNotDuplicated() {
        UiLanguage.code = "ru"
        val places = listOf(NamedPlace("База", 44.6000, 38.1000))
        val name = TrackNamer.suggest(track(), places)
        assertEquals("База · 12.3 км", name)
    }

    @Test
    fun ridesFromOneBaseGetDistinctNames() {
        UiLanguage.code = "ru"
        val places = listOf(NamedPlace("База", 44.6000, 38.1000))
        val morning = TrackNamer.suggest(track(startedAt = 1_700_000_000_000), places)
        val evening = TrackNamer.suggest(track(startedAt = 1_700_043_200_000), places)
        assertTrue(morning!!.matches(Regex("""База · 12\.3 км · \d\d\.\d\d \d\d:\d\d""")))
        assertTrue(evening!!.matches(Regex("""База · 12\.3 км · \d\d\.\d\d \d\d:\d\d""")))
        assertNotEquals(morning, evening)
    }
}
