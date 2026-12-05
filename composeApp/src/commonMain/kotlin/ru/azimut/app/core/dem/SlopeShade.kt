package ru.azimut.app.core.dem

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt

/** One steepness class of the slope overlay, with the colour it is painted with. */
data class SlopeClass(
    /** Upper bound in degrees; the class covers (previous bound, this bound]. */
    val maxDegrees: Double,
    val color: Int,
    val labelRu: String,
    val labelEn: String,
)

/**
 * Slope-angle overlay: paints terrain by how steep it is, the way Guru Maps' "Уклоны" layer
 * does. Pure common code on top of [DemStore]; platforms wrap the pixels into a bitmap.
 */
object SlopeShade {
    private const val GRID = 384

    // Transparent below 5° keeps gentle ground readable; the ramp warns about real climbs.
    val CLASSES: List<SlopeClass> =
        listOf(
            SlopeClass(5.0, 0x00000000, "до 5°", "under 5°"),
            SlopeClass(10.0, 0x6E7CB342.toInt(), "5–10°", "5–10°"),
            SlopeClass(15.0, 0x78FDD835.toInt(), "10–15°", "10–15°"),
            SlopeClass(22.0, 0x82FB8C00.toInt(), "15–22°", "15–22°"),
            SlopeClass(90.0, 0x8CE53935.toInt(), "круче 22°", "steeper than 22°"),
        )

    fun colorFor(slopeDegrees: Double): Int {
        // The first class is "gentle ground" and stays transparent; its upper bound belongs to
        // the next class, so 5.0° is already painted.
        if (slopeDegrees < CLASSES.first().maxDegrees) return CLASSES.first().color
        for (item in CLASSES.drop(1)) {
            if (slopeDegrees <= item.maxDegrees) return item.color
        }
        return CLASSES.last().color
    }

    private val cache = LinkedHashMap<String, HillshadeTile>()

    fun clearCache() = cache.clear()

    /** Slope tile for the 1° cell around [lat]/[lon]; null when the DEM has no data there. */
    fun tileFor(
        dem: DemStore,
        lat: Double,
        lon: Double,
    ): HillshadeTile? {
        val name = DemIndex.tileOf(lat, lon)
        cache[name]?.let { return it }
        val rendered = render(dem, name) ?: return null
        cache[name] = rendered
        while (cache.size > 6) {
            cache.remove(cache.keys.first())
        }
        return rendered
    }

    fun render(
        dem: DemStore,
        tileName: String,
    ): HillshadeTile? {
        val bounds = DemIndex.tileBounds(tileName) ?: return null
        val latTop = bounds.first.toDouble() + 1.0
        val lonLeft = bounds.second.toDouble()
        val step = 1.0 / GRID
        val heights = arrayOfNulls<DoubleArray>(GRID)
        var any = false
        for (r in 0 until GRID) {
            val row = DoubleArray(GRID)
            val lat = latTop - r * step
            for (c in 0 until GRID) {
                val h = dem.heightAt(lat, lonLeft + c * step)
                if (h != null) any = true
                row[c] = h ?: Double.NaN
            }
            heights[r] = row
        }
        if (!any) return null

        val centerLat = latTop - 0.5
        val metersPerDegLat = 111_320.0
        val cellMeters = step * metersPerDegLat
        val pixels = IntArray(GRID * GRID)
        for (r in 0 until GRID) {
            val row = heights[r]!!
            val north = heights[(r - 1).coerceAtLeast(0)]!!
            val south = heights[(r + 1).coerceAtMost(GRID - 1)]!!
            for (c in 0 until GRID) {
                val h = row[c]
                if (h.isNaN()) {
                    pixels[r * GRID + c] = 0
                    continue
                }
                val west = row[(c - 1).coerceAtLeast(0)]
                val east = row[(c + 1).coerceAtMost(GRID - 1)]
                val dzDx =
                    ((if (east.isNaN()) h else east) - (if (west.isNaN()) h else west)) /
                        (2.0 * cellMeters)
                val hN = if (north[c].isNaN()) h else north[c]
                val hS = if (south[c].isNaN()) h else south[c]
                val dzDy = (hN - hS) / (2.0 * cellMeters)
                val slopeDeg = atan2(sqrt(dzDx * dzDx + dzDy * dzDy), 1.0) * 180.0 / PI
                pixels[r * GRID + c] = colorFor(slopeDeg)
            }
        }
        return HillshadeTile(
            name = tileName,
            latTop = latTop,
            lonLeft = lonLeft,
            latBottom = latTop - 1.0,
            lonRight = lonLeft + 1.0,
            width = GRID,
            height = GRID,
            pixels = pixels,
        )
    }
}
