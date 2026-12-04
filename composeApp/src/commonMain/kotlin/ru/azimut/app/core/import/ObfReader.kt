package ru.azimut.app.core.import

import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.model.Waypoint
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.roundToLong
import kotlin.math.sinh

/** Axis-aligned geographic box in degrees; [ObfReader.readPois] keeps only points inside it. */
data class Bbox(
    val latMin: Double,
    val lonMin: Double,
    val latMax: Double,
    val lonMax: Double,
) {
    fun contains(
        lat: Double,
        lon: Double,
    ): Boolean = lat >= latMin && lat <= latMax && lon >= lonMin && lon <= lonMax
}

/**
 * Reads points of interest from an OsmAnd offline map (`.obf`).
 *
 * Ported 1:1 from the reference implementation `tools/obf2gpx.py`, which is checked
 * against real OsmAnd 4.x maps. Layout:
 *  * header — plain protobuf fields version(1), dateCreated(18), versionConfirm(32),
 *    owner(33, length-delimited);
 *  * parts — `[1 byte key = field << 3 | 6][4 bytes big-endian length][protobuf payload]`;
 *    the POI part is field 8;
 *  * POI part — category tables(3), subtype table(5), data blocks(9, wire 6);
 *  * a data block — zoom(1), x(2), y(3), atoms(5); a length-delimited atom holds
 *    dx(2, zigzag), dy(3, zigzag), category ids(4), text category ids(14),
 *    text values(15) and the OBF prominence rating elo(12).
 *
 * Atoms are decoded in place: only offsets into the caller's [ByteArray] are used, so a
 * 300 MB map does not get copied per point. Malformed input yields an empty result, not
 * an exception.
 */
object ObfReader {
    /**
     * @property waypoints points after the bbox filter, deduplication and [topPerCategory];
     * @property categories number of returned points for each [PoiTypes] category;
     * @property total unique points after the bbox filter, before [topPerCategory] is applied.
     */
    data class PoiResult(
        val waypoints: List<Waypoint>,
        val categories: Map<String, Int>,
        val total: Int,
    )

    private const val POI_PART = 8
    private const val SCALE = 2147483648.0 // 2^31, the OBF tile coordinate scale.
    private const val DEDUP_SCALE = 100000.0 // 5 decimal digits, as in the Python reference.
    private val HEADER_FIELDS = setOf(1, 18, 32, 33)

    fun readPois(
        bytes: ByteArray,
        bbox: Bbox? = null,
        topPerCategory: Int = 0,
    ): PoiResult {
        if (bytes.isEmpty()) return EMPTY
        val hash = bytes.contentHashCode().toUInt().toString(16)
        return try {
            parse(bytes, bbox, topPerCategory, hash)
        } catch (_: Exception) {
            EMPTY
        }
    }

    private fun parse(
        bytes: ByteArray,
        bbox: Bbox?,
        topPerCategory: Int,
        hash: String,
    ): PoiResult {
        val poi = findPoiPart(bytes) ?: return EMPTY
        val categories = ArrayList<Category>()
        val subtypes = ArrayList<Subtype>()
        readTables(bytes, poi, categories, subtypes)

        // Subtype index of the OSM tag "name"; text category ids of newer files may point
        // at other subtypes, so the first text value is the fallback (see obf2gpx.py).
        val nameTag = BooleanArray(subtypes.size)
        subtypes.forEachIndexed { index, subtype ->
            val tag = subtype.tag
            val key = if (tag.isNullOrEmpty()) subtype.name else tag
            nameTag[index] = key == "name"
        }

        val parsed = ArrayList<Parsed>()
        readBlocks(bytes, poi, categories, nameTag, parsed, bbox)

        val seen = HashSet<DedupKey>()
        val unique = ArrayList<Parsed>(parsed.size)
        for (point in parsed) {
            val key =
                DedupKey(
                    name = point.name,
                    lat = (point.lat * DEDUP_SCALE).roundToLong(),
                    lon = (point.lon * DEDUP_SCALE).roundToLong(),
                )
            if (seen.add(key)) unique.add(point)
        }

        val total = unique.size
        val selected = if (topPerCategory > 0) topPerCategory(unique, topPerCategory) else unique
        return buildResult(selected, total, hash)
    }

    // ---- container -----------------------------------------------------------

    private fun findPoiPart(bytes: ByteArray): ByteRange? {
        val cursor = ProtoFields(bytes, 0, bytes.size)
        // Header: protobuf fields of the map header; length-delimited owner is skipped.
        // The loop must stop before the payload of the first part is consumed.
        while (cursor.pos < bytes.size) {
            val fieldStart = cursor.pos
            if (!cursor.next()) break
            val header = cursor.wire == 2 || (cursor.wire == 0 && cursor.num in HEADER_FIELDS)
            if (header) continue
            cursor.seek(fieldStart)
            break
        }
        var poi: ByteRange? = null
        var pos = cursor.pos
        while (pos + 5 <= bytes.size) {
            val key = bytes[pos].toInt() and 0xFF
            val field = key ushr 3
            val declared = readBigEndian32(bytes, pos + 1)
            pos += 5
            val available = bytes.size - pos
            val length = if (declared <= available) declared.toInt() else available
            if (field == POI_PART) poi = ByteRange(pos, pos + length)
            pos += length
            if (declared > available) break
        }
        return poi
    }

    // ---- POI part tables -----------------------------------------------------

    private fun readTables(
        bytes: ByteArray,
        poi: ByteRange,
        categories: MutableList<Category>,
        subtypes: MutableList<Subtype>,
    ) {
        val fields = ProtoFields(bytes, poi.start, poi.end)
        while (fields.next()) {
            if (fields.wire != 2) continue
            when (fields.num) {
                3 -> categories.add(readCategory(bytes, fields.offset, fields.offset + fields.length))
                5 -> readSubtypes(bytes, fields.offset, fields.offset + fields.length, subtypes)
            }
        }
    }

    private fun readCategory(
        bytes: ByteArray,
        start: Int,
        end: Int,
    ): Category {
        var name: String? = null
        val subs = ArrayList<String>()
        val fields = ProtoFields(bytes, start, end)
        while (fields.next()) {
            if (fields.wire != 2) continue
            when (fields.num) {
                1 -> name = bytes.decodeToString(fields.offset, fields.offset + fields.length)
                3 -> subs.add(bytes.decodeToString(fields.offset, fields.offset + fields.length))
            }
        }
        return Category(name, subs)
    }

    private fun readSubtypes(
        bytes: ByteArray,
        start: Int,
        end: Int,
        out: MutableList<Subtype>,
    ) {
        val table = ProtoFields(bytes, start, end)
        while (table.next()) {
            if (table.num != 4 || table.wire != 2) continue
            var name: String? = null
            var tag: String? = null
            val fields = ProtoFields(bytes, table.offset, table.offset + table.length)
            while (fields.next()) {
                if (fields.wire != 2) continue
                when (fields.num) {
                    1 -> name = bytes.decodeToString(fields.offset, fields.offset + fields.length)
                    2 -> tag = bytes.decodeToString(fields.offset, fields.offset + fields.length)
                }
            }
            out.add(Subtype(name, tag))
        }
    }

    // ---- data blocks and atoms -----------------------------------------------

    private fun readBlocks(
        bytes: ByteArray,
        poi: ByteRange,
        categories: List<Category>,
        nameTag: BooleanArray,
        out: MutableList<Parsed>,
        bbox: Bbox?,
    ) {
        val fields = ProtoFields(bytes, poi.start, poi.end)
        while (fields.next()) {
            if (fields.num != 9 || fields.wire != 6) continue
            val start = fields.offset
            val end = fields.offset + fields.length

            var zoom = 0
            var tileX = 0L
            var tileY = 0L
            val meta = ProtoFields(bytes, start, end)
            while (meta.next()) {
                if (meta.wire != 0) continue
                when (meta.num) {
                    1 -> zoom = meta.value.toInt()
                    2 -> tileX = meta.value
                    3 -> tileY = meta.value
                }
            }
            // zoom 0 is a marker of an empty block (the reference skips it). Shifts above
            // 31 would be invalid for the OBF tile grid, so such a block is ignored too.
            if (zoom <= 0 || zoom > 31) continue
            val shift = 31 - zoom
            val baseX = tileX shl shift
            val baseY = tileY shl shift

            val block = ProtoFields(bytes, start, end)
            while (block.next()) {
                // Real OsmAnd files store atoms as wire type 2; the synthetic test uses
                // the fixed 4-byte length (wire type 6) because that is how blocks are framed.
                if (block.num != 5 || (block.wire != 2 && block.wire != 6)) continue
                readAtom(bytes, block.offset, block.offset + block.length)?.let { atom ->
                    val x31 = baseX + (atom.dx shl 7)
                    val y31 = baseY + (atom.dy shl 7)
                    val lon = x31.toDouble() / SCALE * 360.0 - 180.0
                    val lat = atan(sinh(PI - 2.0 * PI * y31.toDouble() / SCALE)) * 180.0 / PI
                    if (bbox != null && !bbox.contains(lat, lon)) return@let

                    var name: String? = null
                    for (position in atom.textCategories.indices) {
                        val cid = atom.textCategories[position]
                        if (cid >= 0 &&
                            cid < nameTag.size &&
                            nameTag[cid.toInt()] &&
                            position < atom.textValues.size
                        ) {
                            name = atom.textValues[position]
                            break
                        }
                    }
                    if (name.isNullOrEmpty()) name = atom.textValues.firstOrNull()
                    if (name.isNullOrEmpty()) return@let

                    val full =
                        if (atom.categoryIds.isEmpty()) {
                            PoiTypes.OTHER
                        } else {
                            categoryName(categories, atom.categoryIds[0])
                        }
                    out.add(Parsed(name, lat, lon, full, toAzimut(full), atom.elo))
                }
            }
        }
    }

    private fun readAtom(
        bytes: ByteArray,
        start: Int,
        end: Int,
    ): Atom? {
        var dx: Long? = null
        var dy = 0L
        var elo = 0L
        val categoryIds = ArrayList<Long>(2)
        val textCategories = ArrayList<Long>(2)
        val textValues = ArrayList<String>(2)
        val fields = ProtoFields(bytes, start, end)
        while (fields.next()) {
            when (fields.num) {
                2 -> if (fields.wire == 0) dx = zigzag(fields.value)
                3 -> if (fields.wire == 0) dy = zigzag(fields.value)
                4 -> if (fields.wire == 0) categoryIds.add(fields.value)
                12 -> if (fields.wire == 0) elo = fields.value
                14 -> if (fields.wire == 0) textCategories.add(fields.value)
                15 ->
                    if (fields.wire == 2) {
                        textValues.add(bytes.decodeToString(fields.offset, fields.offset + fields.length))
                    }
            }
        }
        val dxValue = dx ?: return null
        return Atom(dxValue, dy, categoryIds, textCategories, textValues, elo)
    }

    // ---- mapping and output --------------------------------------------------

    private fun categoryName(
        categories: List<Category>,
        cid: Long,
    ): String {
        val catOrder = (cid and 0x7F).toInt()
        val subOrder = (cid ushr 7).toInt()
        if (catOrder >= categories.size) return cid.toString()
        val category = categories[catOrder]
        if (subOrder < category.subs.size) {
            return "${category.name ?: cid}/${category.subs[subOrder]}"
        }
        return category.name?.takeIf { it.isNotEmpty() } ?: cid.toString()
    }

    /** OSM category (`tourism/camp_site`) → an Azimut POI type; mirrors `to_azimut` in Python. */
    private fun toAzimut(full: String): String {
        val slash = full.indexOf('/')
        val category = if (slash >= 0) full.substring(0, slash) else full
        val sub = if (slash >= 0) full.substring(slash + 1) else ""
        return when (category) {
            "natural", "waterway" -> if (sub == "waterfall") PoiTypes.SIGHT else PoiTypes.WATER
            "tourism" ->
                when (sub) {
                    "alpine_hut", "wilderness_hut", "shelter", "guest_house", "hostel", "hotel" ->
                        PoiTypes.SHELTER
                    "camp_site", "caravan_site", "picnic_site" -> PoiTypes.CAMP
                    else -> PoiTypes.SIGHT
                }
            "amenity" ->
                when (sub) {
                    "fuel", "charging_station" -> PoiTypes.FUEL
                    "pharmacy", "hospital", "clinic", "doctors", "dentist" -> PoiTypes.MEDICAL
                    "cafe", "restaurant", "fast_food", "food_court", "pub", "bar", "biergarten" ->
                        PoiTypes.FOOD
                    "parking", "bus_station", "taxi", "ferry_terminal" -> PoiTypes.TRANSPORT
                    "drinking_water", "water_point", "fountain" -> PoiTypes.WATER
                    "shelter" -> PoiTypes.SHELTER
                    else -> PoiTypes.OTHER
                }
            "shop" -> PoiTypes.SHOP
            "historic", "man_made" -> PoiTypes.SIGHT
            "highway" ->
                if (sub == "bus_stop" || sub == "rest_area" || sub == "services") {
                    PoiTypes.TRANSPORT
                } else {
                    PoiTypes.OTHER
                }
            "landuse", "leisure" -> PoiTypes.SIGHT
            "emergency" -> PoiTypes.MEDICAL
            else -> PoiTypes.OTHER
        }
    }

    private fun topPerCategory(
        points: List<Parsed>,
        limit: Int,
    ): List<Parsed> {
        // The reference groups by category and keeps the N most prominent (elo) points;
        // the output order therefore also becomes category-grouped.
        val byCategory = LinkedHashMap<String, MutableList<Parsed>>()
        for (point in points) {
            byCategory.getOrPut(point.azimut) { ArrayList() }.add(point)
        }
        val picked = ArrayList<Parsed>(points.size)
        for (categoryPoints in byCategory.values) {
            categoryPoints.sortWith(compareByDescending { it.elo })
            for (index in 0 until minOf(limit, categoryPoints.size)) picked.add(categoryPoints[index])
        }
        return picked
    }

    private fun buildResult(
        points: List<Parsed>,
        total: Int,
        hash: String,
    ): PoiResult {
        val now = System.currentTimeMillis()
        val waypoints = ArrayList<Waypoint>(points.size)
        val counts = LinkedHashMap<String, Int>()
        points.forEachIndexed { index, point ->
            waypoints.add(
                Waypoint(
                    // Stable id: re-importing the same map does not duplicate points.
                    id = "obf-$hash-$index",
                    name = point.name,
                    description = point.fullCategory,
                    lat = point.lat,
                    lon = point.lon,
                    createdAt = now,
                    kind = "imported",
                    category = point.azimut,
                    isPoi = true,
                ),
            )
            counts[point.azimut] = (counts[point.azimut] ?: 0) + 1
        }
        return PoiResult(waypoints, counts, total)
    }

    private fun zigzag(value: Long): Long = (value ushr 1) xor -(value and 1L)

    private fun readBigEndian32(
        bytes: ByteArray,
        pos: Int,
    ): Long =
        ((bytes[pos].toLong() and 0xFF) shl 24) or
            ((bytes[pos + 1].toLong() and 0xFF) shl 16) or
            ((bytes[pos + 2].toLong() and 0xFF) shl 8) or
            (bytes[pos + 3].toLong() and 0xFF)

    private val EMPTY = PoiResult(emptyList(), emptyMap(), 0)

    private class ByteRange(
        val start: Int,
        val end: Int,
    )

    private class Category(
        val name: String?,
        val subs: List<String>,
    )

    private class Subtype(
        val name: String?,
        val tag: String?,
    )

    private class Atom(
        val dx: Long,
        val dy: Long,
        val categoryIds: List<Long>,
        val textCategories: List<Long>,
        val textValues: List<String>,
        val elo: Long,
    )

    private class Parsed(
        val name: String,
        val lat: Double,
        val lon: Double,
        val fullCategory: String,
        val azimut: String,
        val elo: Long,
    )

    private data class DedupKey(
        val name: String,
        val lat: Long,
        val lon: Long,
    )

    private class MalformedObf : Exception()

    /**
     * In-place protobuf field reader over `data[start, end)`. Wire type 6 is OsmAnd's own
     * framing: a fixed 32-bit big-endian payload length (the same as `obf2gpx.py`).
     */
    private class ProtoFields(
        private val data: ByteArray,
        start: Int,
        private val end: Int,
    ) {
        var pos = start
            private set
        var num = 0
            private set
        var wire = 0
            private set
        var value = 0L
            private set
        var offset = 0
            private set
        var length = 0
            private set

        fun seek(position: Int) {
            pos = position
        }

        fun next(): Boolean {
            if (pos >= end) return false
            val key = readVarint()
            num = (key ushr 3).toInt()
            wire = (key and 7L).toInt()
            when (wire) {
                0 -> value = readVarint()
                1 -> value = readFixed64()
                2 -> payload(readVarint())
                5 -> value = readFixed32()
                6 -> payload(readFixed32())
                else -> throw MalformedObf()
            }
            return true
        }

        private fun payload(payloadLength: Long) {
            if (payloadLength < 0 || payloadLength > end - pos) throw MalformedObf()
            offset = pos
            length = payloadLength.toInt()
            pos += length
        }

        private fun readVarint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                if (pos >= end) throw MalformedObf()
                val byte = data[pos++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) return result
                shift += 7
                if (shift >= 64) throw MalformedObf()
            }
        }

        private fun readFixed32(): Long {
            if (pos + 4 > end) throw MalformedObf()
            val result =
                ((data[pos].toLong() and 0xFF) shl 24) or
                    ((data[pos + 1].toLong() and 0xFF) shl 16) or
                    ((data[pos + 2].toLong() and 0xFF) shl 8) or
                    (data[pos + 3].toLong() and 0xFF)
            pos += 4
            return result
        }

        private fun readFixed64(): Long {
            if (pos + 8 > end) throw MalformedObf()
            var result = 0L
            for (index in 0 until 8) {
                result = (result shl 8) or (data[pos + index].toLong() and 0xFF)
            }
            pos += 8
            return result
        }
    }
}
