package ru.azimut.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import ru.azimut.app.core.gpx.Gpx

class GpxXmlParserTest {
    @Test
    fun cdataAndEntitiesAreDecoded() {
        val xml =
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1">
              <trk>
                <name><![CDATA[Colonel's & Route]]></name>
                <trkseg><trkpt lat="1.0" lon="2.0"><ele>10</ele></trkpt></trkseg>
              </trk>
            </gpx>
            """.trimIndent()
        val parsed = Gpx.parseImport(xml)
        assertEquals("Colonel's & Route", parsed.tracks.single().name)
        assertEquals(
            10.0,
            parsed.tracks
                .single()
                .points
                .single()
                .altitude,
        )
    }

    @Test
    fun namespacePrefixesAreAccepted() {
        val xml =
            """
            <gpx:gpx xmlns:gpx="http://www.topografix.com/GPX/1/1">
              <gpx:trk><gpx:name>Prefixed</gpx:name>
                <gpx:trkseg><gpx:trkpt lat="1" lon="2"/></gpx:trkseg>
              </gpx:trk>
            </gpx:gpx>
            """.trimIndent()
        assertEquals(
            "Prefixed",
            Gpx
                .parseImport(xml)
                .tracks
                .single()
                .name,
        )
    }

    @Test
    fun routesImportAsTracks() {
        val xml =
            """
            <gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1">
              <rte><name>Plan</name><rtept lat="1" lon="2"/><rtept lat="1.01" lon="2.01"/></rte>
            </gpx>
            """.trimIndent()
        val track = Gpx.parseImport(xml).tracks.single()
        assertEquals("Plan", track.name)
        assertEquals(2, track.points.size)
        assertTrue(track.distanceMeters > 0)
    }

    @Test
    fun selfClosingPointsAndWaypointsAreImported() {
        val xml =
            """
            <gpx xmlns="http://www.topografix.com/GPX/1/1">
              <wpt lat="3" lon="4"><name>Camp</name></wpt>
              <wpt lat="5" lon="6"/>
              <trk><name>Self closing</name><trkseg><trkpt lat="1" lon="2"/><trkpt lat="1.01" lon="2.01"/></trkseg></trk>
            </gpx>
            """.trimIndent()
        val parsed = Gpx.parseImport(xml)
        assertEquals(2, Gpx.parsePoints(xml).size)
        assertEquals(2, parsed.waypoints.size)
        assertEquals("Camp", parsed.waypoints.first().name)
    }

    @Test
    fun numericEntitiesAboveBmpAreDecoded() {
        val xml =
            """
            <gpx><wpt lat="1" lon="2"><name>&#x1F600;</name></wpt></gpx>
            """.trimIndent()
        assertEquals(
            "\uD83D\uDE00",
            Gpx
                .parseImport(xml)
                .waypoints
                .single()
                .name,
        )
    }

    @Test
    fun doctypeIsIgnoredAndMalformedTrackDoesNotThrow() {
        val xml =
            """
            <?xml version="1.0"?>
            <!DOCTYPE gpx [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <gpx><trk><name>Broken<trkseg><trkpt lat="1" lon="2"/></trkseg></trk></gpx>
            """.trimIndent()
        val parsed = runCatching { Gpx.parseImport(xml) }.getOrThrow()
        assertTrue(parsed.tracks.size <= 1)
    }
}
