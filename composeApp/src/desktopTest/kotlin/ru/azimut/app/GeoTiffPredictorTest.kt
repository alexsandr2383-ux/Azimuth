package ru.azimut.app

import ru.azimut.app.core.dem.DemTile
import ru.azimut.app.core.dem.GeoTiffReader
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Regression tests for the two DEM import defects found by the 2026-12 audit:
 *  - GDAL writes GDAL_NODATA (42113) as ASCII, the reader only understood DOUBLE,
 *    so Copernicus void cells (-32767) came back as a real height of -32767 m;
 *  - TIFF predictor 2 was undone byte by byte, which breaks the carry inside a
 *    16-bit sample and adds a ~256 m step at every low-byte wrap.
 */
class GeoTiffPredictorTest {
    private data class T(
        val tag: Int,
        val type: Int,
        val count: Int,
        val value: Int,
    )

    /** 16-bit little-endian GeoTIFF, one strip, predictor 2, optional ASCII nodata. */
    private fun geoTiff(
        samples: Array<ShortArray>,
        nodata: String?,
    ): ByteArray {
        val width = samples[0].size
        val height = samples.size
        val nodataBytes = nodata?.toByteArray(Charsets.UTF_8)?.plus(0) ?: ByteArray(0)
        val tags =
            mutableListOf(
                T(256, 3, 1, width),
                T(257, 3, 1, height),
                T(258, 3, 1, 16),
                T(259, 3, 1, 1), // uncompressed
                T(273, 4, 1, 0), // StripOffsets, patched
                T(277, 3, 1, 1), // SamplesPerPixel
                T(278, 3, 1, height), // RowsPerStrip
                T(279, 4, 1, width * height * 2), // StripByteCounts
                T(317, 3, 1, 2), // Predictor = horizontal differencing
                T(339, 3, 1, 2), // SampleFormat = signed int
                T(33550, 12, 3, 0), // ModelPixelScale
                T(33922, 12, 6, 0), // ModelTiepoint
            )
        if (nodata != null) tags += T(42113, 2, nodata.length + 1, 0)

        val ifdStart = 8
        val extStart = ifdStart + 2 + tags.size * 12 + 4
        val pixelScaleOffset = extStart
        val tiepointOffset = pixelScaleOffset + 3 * 8
        val nodataOffset = tiepointOffset + 6 * 8
        val stripOffset = nodataOffset + nodataBytes.size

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

        // Header: "II", magic 42, first IFD at 8.
        out.write(byteArrayOf(0x49, 0x49, 42, 0, 8, 0, 0, 0))
        putShort(tags.size)
        for (t in tags) {
            putShort(t.tag)
            putShort(t.type)
            putInt(t.count)
            when (t.tag) {
                33550 -> putInt(pixelScaleOffset)
                33922 -> putInt(tiepointOffset)
                42113 -> putInt(nodataOffset)
                273 -> putInt(stripOffset)
                else -> putInt(t.value)
            }
        }
        putInt(0) // no next IFD

        // Pixel scale 1/1200 deg.
        putDouble(1.0 / 1200.0)
        putDouble(1.0 / 1200.0)
        putDouble(0.0)
        // Tiepoint: (0,0,0) -> lon 41, lat 47.
        putDouble(0.0)
        putDouble(0.0)
        putDouble(0.0)
        putDouble(41.0)
        putDouble(47.0)
        putDouble(0.0)
        for (b in nodataBytes) out.write(b.toInt())

        // Strip data, predictor 2: every sample is the difference to its left neighbour.
        for (row in samples) {
            var prev = 0
            for (value in row) {
                val v = value.toInt()
                val delta = (v - prev) and 0xFFFF
                out.write(delta and 0xFF)
                out.write((delta shr 8) and 0xFF)
                prev = v
            }
        }
        return out.toByteArray()
    }

    @Test
    fun predictor2RestoresSixteenBitSamples() {
        val samples =
            arrayOf(
                shortArrayOf(100, 300, 250, 1000),
                shortArrayOf(5, 1200, 8, 900),
            )
        val tile = GeoTiffReader.parse(geoTiff(samples, nodata = null))
        assertNotNull(tile)
        assertEquals(47.0, tile.latTop, 1e-9)
        assertEquals(41.0, tile.lonLeft, 1e-9)
        // Rising, falling and low-byte-wrap deltas must all land exactly.
        assertEquals(100.0, tile.raw(0, 0), 1e-6)
        assertEquals(300.0, tile.raw(0, 1), 1e-6)
        assertEquals(250.0, tile.raw(0, 2), 1e-6)
        assertEquals(1000.0, tile.raw(0, 3), 1e-6)
        assertEquals(8.0, tile.raw(1, 2), 1e-6)
        assertEquals(900.0, tile.raw(1, 3), 1e-6)
    }

    @Test
    fun asciiNodataTagVoidsCells() {
        val samples =
            arrayOf(
                shortArrayOf(100, 110, 120, 130),
                shortArrayOf(-32767, -32767, 200, 210),
            )
        val tile = GeoTiffReader.parse(geoTiff(samples, nodata = "-32767"))
        assertNotNull(tile)
        assertEquals(-32767.0, tile.nodata, 1e-9)
        assertFalse(tile.valid(1, 0))
        assertFalse(tile.valid(1, 1))
        assertTrue(tile.valid(1, 2))
        // A cell with a void corner is not reported as a height. The grid spans
        // rows-1 cells, so stay just north of the bottom edge to touch row 1.
        val lon = 41.0 + 0.0005
        val lat = 47.0 - 1.0 / 1200.0 + 0.0001
        assertNull(tile.sample(lat, lon))
    }

    @Test
    fun sentinelHeightsAreVoidEvenWhenTagSaysOtherwise() {
        // hgt-style -32768 inside a tile that declares -32767 must not become a height.
        val samples =
            arrayOf(
                shortArrayOf(50, 60, 70, 80),
                shortArrayOf(-32768, 65, 75, 85),
            )
        val tile = GeoTiffReader.parse(geoTiff(samples, nodata = "-32767"))
        assertNotNull(tile)
        assertFalse(tile.valid(1, 0))
        assertEquals(65.0, tile.raw(1, 1), 1e-6)
    }

    @Test
    fun impossibleHeightsAreVoid() {
        assertTrue(DemTile.isVoid(-32768.0))
        assertTrue(DemTile.isVoid(-32767.0))
        assertTrue(DemTile.isVoid(32767.0))
        assertTrue(DemTile.isVoid(Double.NaN))
        assertFalse(DemTile.isVoid(0.0))
        assertFalse(DemTile.isVoid(8849.0))
        assertFalse(DemTile.isVoid(-430.0)) // Dead Sea shore is a real height
    }
}
