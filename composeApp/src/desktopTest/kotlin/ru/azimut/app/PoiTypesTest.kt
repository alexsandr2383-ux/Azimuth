package ru.azimut.app

import ru.azimut.app.core.model.PoiTypes
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Category heuristic for imported GPX points: geocache symbols, competition checkpoints
 * and the Ozi/OsmAnd-style names all have to land in their own POI type; only names
 * without a recognisable hint may fall through to "other".
 */
class PoiTypesTest {

    @Test
    fun geocacheSymbolAndTypeBecomeCache() {
        assertEquals(PoiTypes.CACHE, PoiTypes.fromGpx("Geocache", null, "TR204"))
        assertEquals(PoiTypes.CACHE, PoiTypes.fromGpx(null, "Geocache|Traditional Cache", "TR204"))
        // geocaching.su writes the word into the name/symbol as well.
        assertEquals(PoiTypes.CACHE, PoiTypes.fromGpx(null, null, "Geocache TR258"))
    }

    @Test
    fun checkpointAndCompetitionBecomeCompetition() {
        assertEquals(PoiTypes.COMPETITION, PoiTypes.fromGpx("Checkpoint", null, "КП-1"))
        assertEquals(PoiTypes.COMPETITION, PoiTypes.fromGpx(null, "competition", "Старт"))
        assertEquals(PoiTypes.COMPETITION, PoiTypes.fromGpx(null, null, "Соревнование: спецучасток"))
        assertEquals(PoiTypes.COMPETITION, PoiTypes.fromGpx("Flag", null, "КП 7"))
    }

    @Test
    fun waterPointsBecomeWater() {
        assertEquals(PoiTypes.WATER, PoiTypes.fromGpx("Drinking Water", null, "Питьевая вода"))
        assertEquals(PoiTypes.WATER, PoiTypes.fromGpx(null, null, "Родник Голубой"))
        assertEquals(PoiTypes.WATER, PoiTypes.fromGpx(null, null, "Колодец у дороги"))
    }

    @Test
    fun sightsBecomeSight() {
        assertEquals(PoiTypes.SIGHT, PoiTypes.fromGpx("Viewpoint", null, "Площадка"))
        assertEquals(PoiTypes.SIGHT, PoiTypes.fromGpx(null, null, "Смотровая площадка"))
        assertEquals(PoiTypes.SIGHT, PoiTypes.fromGpx(null, null, "Музей обороны"))
        assertEquals(PoiTypes.SIGHT, PoiTypes.fromGpx(null, null, "Пшадский водопад"))
    }

    @Test
    fun transportPointsBecomeTransport() {
        assertEquals(PoiTypes.TRANSPORT, PoiTypes.fromGpx("Parking", null, "Парковка"))
        assertEquals(PoiTypes.TRANSPORT, PoiTypes.fromGpx(null, null, "Автобусная остановка"))
        assertEquals(PoiTypes.TRANSPORT, PoiTypes.fromGpx(null, null, "Ж/д станция"))
    }

    @Test
    fun ownPointsBecomeOwn() {
        assertEquals(PoiTypes.OWN, PoiTypes.fromGpx(null, null, "Мои точки: база"))
        // Our own export writes the exact category in <type>; it wins over the heuristic.
        assertEquals(PoiTypes.OWN, PoiTypes.fromGpx(null, "own", "Любое имя"))
        assertEquals(PoiTypes.OWN, PoiTypes.fromGpx(null, null, "my point"))
    }

    @Test
    fun namesWithoutHintsFallBackToOther() {
        assertEquals(PoiTypes.OTHER, PoiTypes.fromGpx(null, null, "Точка 1"))
        assertEquals(PoiTypes.OTHER, PoiTypes.fromGpx("Flag, Blue", "waypoint", "Объект A"))
        assertEquals(PoiTypes.OTHER, PoiTypes.fromGpx(null, null, "XYZ"))
    }
}
