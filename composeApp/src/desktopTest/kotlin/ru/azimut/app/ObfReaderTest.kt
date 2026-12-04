package ru.azimut.app

import ru.azimut.app.core.import.Bbox
import ru.azimut.app.core.import.ObfReader
import ru.azimut.app.core.model.PoiTypes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Synthetic `.obf` maps built byte by byte with the same framing as the reference parser
 * `tools/obf2gpx.py`: a protobuf header, then parts as `[key][4-byte BE length][payload]`.
 * Blocks and atoms use the fixed 4-byte length (wire type 6) of the OsmAnd framing.
 *
 * All coordinates below are precomputed from the OBF tile formula for zoom 24; the test
 * only checks the decoder against those literals, not against its own arithmetic.
 */
class ObfReaderTest {
    @Test
    fun parsesNamesCoordinatesAndCategory() {
        val result = ObfReader.readPois(campMap())

        assertEquals(2, result.total)
        assertEquals(listOf("Camp A", "Camp B"), result.waypoints.map { it.name })

        val first = result.waypoints[0]
        assertEquals(44.600001698, first.lat, 1e-4)
        assertEquals(38.499999046, first.lon, 1e-4)
        assertEquals("tourism/camp_site", first.description)
        assertEquals(PoiTypes.CAMP, first.category)
        assertTrue(first.isPoi)
        assertEquals("imported", first.kind)

        // The second atom sits in a neighbouring tile and points back with dx = dy = -1.
        val second = result.waypoints[1]
        assertEquals(43.500005328, second.lat, 1e-4)
        assertEquals(39.999997616, second.lon, 1e-4)

        assertEquals(
            2,
            result.waypoints
                .map { it.id }
                .distinct()
                .size,
        )
        assertTrue(result.waypoints.all { it.id.startsWith("obf-") })
        assertEquals(mapOf(PoiTypes.CAMP to 2), result.categories)
    }

    @Test
    fun bboxKeepsOnlyPointsInside() {
        // Camp A is at 44.6 / 38.5, Camp B at 43.5 / 40.0.
        val result = ObfReader.readPois(campMap(), Bbox(44.0, 38.0, 45.0, 39.0))

        assertEquals(1, result.waypoints.size)
        assertEquals("Camp A", result.waypoints.single().name)
        assertEquals(1, result.total)
        assertEquals(mapOf(PoiTypes.CAMP to 1), result.categories)
    }

    @Test
    fun topPerCategoryPicksMostProminentByElo() {
        val map =
            poisOf(
                atom(0, 0, name = "Camp 10", elo = 10),
                atom(0, 0, name = "Camp 30", elo = 30),
                atom(0, 0, name = "Camp 20", elo = 20),
            )

        val result = ObfReader.readPois(map, topPerCategory = 2)

        assertEquals(listOf("Camp 30", "Camp 20"), result.waypoints.map { it.name })
        // total counts unique points before the top-N cut.
        assertEquals(3, result.total)
        assertEquals(2, result.categories[PoiTypes.CAMP])
    }

    @Test
    fun duplicateNameAndCoordinatesCollapse() {
        val map =
            poisOf(
                atom(0, 0, name = "Дубликат"),
                atom(0, 0, name = "Дубликат"),
                atom(0, 0, name = "Другое"),
            )

        val result = ObfReader.readPois(map)

        assertEquals(2, result.total)
        assertEquals(listOf("Дубликат", "Другое"), result.waypoints.map { it.name })
    }

    @Test
    fun firstTextValueIsFallbackWhenNameTagIdDoesNotMatch() {
        // Text category id 999 is not a subtype index (the reference bug fallback).
        val result = ObfReader.readPois(poisOf(atom(0, 0, name = "Запасное имя", textCategoryId = 999)))

        assertEquals("Запасное имя", result.waypoints.single().name)
    }

    @Test
    fun mapsOsmCategoriesToPoiTypesUsingCategoryBits() {
        val map =
            poisOf(
                atom(0, 0, name = "Camp", categoryId = 0),
                // cat = cid & 0x7F, sub = cid >> 7: 128 is tourism/viewpoint.
                atom(0, 0, name = "Viewpoint", categoryId = 128),
                atom(0, 0, name = "Waterfall", categoryId = 1),
                atom(0, 0, name = "Spring", categoryId = 129),
                atom(0, 0, name = "Fuel", categoryId = 2),
                categories =
                    listOf(
                        "tourism" to listOf("camp_site", "viewpoint"),
                        "natural" to listOf("waterfall", "spring"),
                        "amenity" to listOf("fuel"),
                    ),
            )

        val result = ObfReader.readPois(map)

        assertEquals(
            listOf("tourism/camp_site", "tourism/viewpoint", "natural/waterfall", "natural/spring", "amenity/fuel"),
            result.waypoints.map { it.description },
        )
        assertEquals(
            listOf(PoiTypes.CAMP, PoiTypes.SIGHT, PoiTypes.SIGHT, PoiTypes.WATER, PoiTypes.FUEL),
            result.waypoints.map { it.category },
        )
        assertEquals(
            mapOf(PoiTypes.CAMP to 1, PoiTypes.SIGHT to 2, PoiTypes.WATER to 1, PoiTypes.FUEL to 1),
            result.categories,
        )
    }

    @Test
    fun lengthDelimitedAtomsAreAcceptedLikeRealMaps() {
        // Real OsmAnd data stores atoms as protobuf wire type 2, not the fixed framing.
        val result =
            ObfReader.readPois(
                poisOf(atom(0, 0, name = "Wire 2"), atomWire = 2),
            )

        assertEquals("Wire 2", result.waypoints.single().name)
    }

    @Test
    fun garbageAndTruncatedInputGiveEmptyResult() {
        assertTrue(ObfReader.readPois(ByteArray(0)).waypoints.isEmpty())
        assertTrue(ObfReader.readPois(byteArrayOf(0xFF.toByte(), 0x00, 0x12, 0x34)).waypoints.isEmpty())
        assertTrue(ObfReader.readPois(header()).waypoints.isEmpty())
        assertEquals(0, ObfReader.readPois("not an obf map at all".encodeToByteArray()).total)

        val map = campMap()
        val truncated = map.copyOf(map.size - 5)
        val result = ObfReader.readPois(truncated)
        assertTrue(result.waypoints.isEmpty())
        assertEquals(0, result.total)
    }

    // ---- synthetic .obf builder ---------------------------------------------

    /** Two camp sites: one exact tile point, one in a neighbouring tile with dx/dy = -1. */
    private fun campMap(): ByteArray =
        bytes(
            header(),
            poiPart(
                listOf(
                    block(PX_A, PY_A, listOf(atom(0, 0, name = "Camp A"))),
                    block(PX_OFFSET, PY_OFFSET, listOf(atom(-1, -1, name = "Camp B"))),
                ),
            ),
        )

    private fun poisOf(
        vararg atoms: ByteArray,
        categories: List<Pair<String, List<String>>> = listOf("tourism" to listOf("camp_site")),
        atomWire: Int = 6,
    ): ByteArray =
        bytes(
            header(),
            poiPart(listOf(block(PX_A, PY_A, atoms.toList(), atomWire)), categories),
        )

    private fun header(): ByteArray =
        bytes(
            varintField(1, 1),
            varintField(18, 1_700_000_000),
            varintField(32, 1),
            bytesField(33, "obf-reader-test".encodeToByteArray()),
        )

    private fun poiPart(
        blocks: List<ByteArray>,
        categories: List<Pair<String, List<String>>> = listOf("tourism" to listOf("camp_site")),
    ): ByteArray =
        part(
            8,
            bytes(
                categoryFields(categories),
                subtypeField("name"),
                *blocks.toTypedArray(),
            ),
        )

    private fun categoryFields(categories: List<Pair<String, List<String>>>): ByteArray =
        bytes(
            *categories
                .map { (name, subs) ->
                    bytesField(
                        3,
                        bytes(
                            bytesField(1, name.encodeToByteArray()),
                            *subs.map { bytesField(3, it.encodeToByteArray()) }.toTypedArray(),
                        ),
                    )
                }.toTypedArray(),
        )

    private fun subtypeField(name: String): ByteArray =
        bytesField(
            5,
            bytesField(4, bytesField(1, name.encodeToByteArray())),
        )

    private fun block(
        px: Int,
        py: Int,
        atoms: List<ByteArray>,
        atomWire: Int = 6,
    ): ByteArray {
        val atomFields =
            atoms.map { payload ->
                if (atomWire == 6) fixedField(5, payload) else bytesField(5, payload)
            }
        return fixedField(
            9,
            bytes(
                varintField(1, ZOOM),
                varintField(2, px),
                varintField(3, py),
                *atomFields.toTypedArray(),
            ),
        )
    }

    private fun atom(
        dx: Int,
        dy: Int,
        name: String,
        categoryId: Int = 0,
        textCategoryId: Int = 0,
        elo: Int = 0,
    ): ByteArray =
        bytes(
            varintField(2, zigzag(dx)),
            varintField(3, zigzag(dy)),
            varintField(4, categoryId),
            varintField(14, textCategoryId),
            bytesField(15, name.encodeToByteArray()),
            varintField(12, elo),
        )

    private fun part(
        number: Int,
        payload: ByteArray,
    ): ByteArray = bytes(varint(number shl 3 or 6), be32(payload.size), payload)

    private fun varintField(
        number: Int,
        value: Int,
    ): ByteArray = bytes(varint(number shl 3), varint(value))

    private fun bytesField(
        number: Int,
        payload: ByteArray,
    ): ByteArray = bytes(varint(number shl 3 or 2), varint(payload.size), payload)

    private fun fixedField(
        number: Int,
        payload: ByteArray,
    ): ByteArray = bytes(varint(number shl 3 or 6), be32(payload.size), payload)

    private fun varint(value: Int): ByteArray {
        var rest = value
        val out = ArrayList<Byte>(5)
        while (true) {
            val low = rest and 0x7F
            rest = rest ushr 7
            if (rest == 0) {
                out.add(low.toByte())
                return out.toByteArray()
            }
            out.add((low or 0x80).toByte())
        }
    }

    private fun be32(value: Int): ByteArray =
        byteArrayOf(
            (value ushr 24).toByte(),
            (value ushr 16).toByte(),
            (value ushr 8).toByte(),
            value.toByte(),
        )

    private fun bytes(vararg parts: ByteArray): ByteArray {
        val out = ByteArray(parts.sumOf { it.size })
        var position = 0
        for (part in parts) {
            part.copyInto(out, position)
            position += part.size
        }
        return out
    }

    private fun zigzag(value: Int): Int = if (value >= 0) value shl 1 else ((-value) shl 1) - 1

    private companion object {
        const val ZOOM = 24

        // zoom 24 tile of (44.600001698, 38.499999046).
        const val PX_A = 10182838
        const val PY_A = 6061456

        // One tile east/south, compensated by dx = dy = -1:
        // the atom lands at (43.500005328, 39.999997616).
        const val PX_OFFSET = 10252744
        const val PY_OFFSET = 6132785
    }
}
