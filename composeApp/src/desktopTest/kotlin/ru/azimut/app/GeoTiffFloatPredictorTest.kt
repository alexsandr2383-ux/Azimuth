package ru.azimut.app

import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import ru.azimut.app.core.dem.GeoTiffReader

/**
 * Copernicus GLO-30 ships as float32 tiles with TIFF predictor 3 (byte planes, most
 * significant first, each plane horizontally differenced). Decoding it as interleaved
 * samples made every tile unreadable, so the 30 m DEM "did not load" at all.
 */
class GeoTiffFloatPredictorTest {
    private data class T(
        val tag: Int,
        val type: Int,
        val count: Int,
        val value: Int,
    )

    /** Little-endian float32 GeoTIFF, one strip, predictor 3, heights in metres. */
    private fun floatTiff(samples: Array<FloatArray>): ByteArray {
        val width = samples[0].size
        val height = samples.size
        val tags =
            mutableListOf(
                T(256, 3, 1, width),
                T(257, 3, 1, height),
                T(258, 3, 1, 32),
                T(259, 3, 1, 1),
                T(273, 4, 1, 0),
                T(277, 3, 1, 1),
                T(278, 3, 1, height),
                T(279, 4, 1, width * height * 4),
                T(317, 3, 1, 3),
                T(339, 3, 1, 3),
                T(33550, 12, 3, 0),
                T(33922, 12, 6, 0),
            )
        val ifdStart = 8
        val extStart = ifdStart + 2 + tags.size * 12 + 4
        val pixelScaleOffset = extStart
        val tiepointOffset = pixelScaleOffset + 3 * 8
        val stripOffset = tiepointOffset + 6 * 8

        val out = ByteArrayOutputStream()

        fun putShort(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        fun putInt(v: Int) {
            putShort(v and 0xFFFF)
            putShort((v shr 16) and 0xFFFF)
        }

        fun putDouble(v: Double) {
            val bits = java.lang.Double.doubleToLongBits(v)
            for (s in 0..7) out.write(((bits shr (8 * s)) and 0xFF).toInt())
        }

        out.write(byteArrayOf(0x49, 0x49, 42, 0, 8, 0, 0, 0))
        putShort(tags.size)
        for (t in tags) {
            putShort(t.tag)
            putShort(t.type)
            putInt(t.count)
            when (t.tag) {
                33550 -> putInt(pixelScaleOffset)
                33922 -> putInt(tiepointOffset)
                273 -> putInt(stripOffset)
                else -> putInt(t.value)
            }
        }
        putInt(0)
        putDouble(1.0 / 3600.0)
        putDouble(1.0 / 3600.0)
        putDouble(0.0)
        putDouble(0.0)
        putDouble(0.0)
        putDouble(0.0)
        putDouble(39.0)
        putDouble(45.0)
        putDouble(0.0)

        // Encode predictor 3: byte planes (MSB first), then differencing inside each plane.
        for (row in samples) {
            val planes = Array(4) { ByteArray(width) }
            for (x in 0 until width) {
                val bits = java.lang.Float.floatToIntBits(row[x])
                for (p in 0 until 4) {
                    planes[p][x] = ((bits shr (8 * (3 - p))) and 0xFF).toByte()
                }
            }
            for (p in 0 until 4) {
                var prev = 0
                for (x in 0 until width) {
                    val v = planes[p][x].toInt() and 0xFF
                    planes[p][x] = ((v - prev) and 0xFF).toByte()
                    prev = v
                }
                out.write(planes[p], 0, width)
            }
        }
        return out.toByteArray()
    }

    @Test
    fun floatPredictorRestoresHeights() {
        val samples =
            arrayOf(
                floatArrayOf(120.0f, 350.0f, 0.0f, -12.0f),
                floatArrayOf(2400.0f, 2401.0f, 890.0f, 1.0f),
            )
        val tile = GeoTiffReader.parse(floatTiff(samples))
        assertNotNull(tile)
        assertEquals(45.0, tile.latTop, 1e-9)
        assertEquals(39.0, tile.lonLeft, 1e-9)
        for (y in samples.indices) {
            for (x in samples[y].indices) {
                assertEquals(samples[y][x].toDouble(), tile.raw(y, x), 1e-6, "cell $y/$x")
            }
        }
    }
}
