package ru.azimut.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.gpx.GpxImporter

/**
 * Export tools (OsmAnd and friends) name tracks after the date in the device locale:
 * "Wed 10 Jun 2026". Such names must be replaced by a localized "Трек ДД.ММ ЧЧ:ММ",
 * while names chosen by the user are left untouched.
 */
class TrackNameLocalizationTest {
    private fun gpx(
        name: String?,
        firstTime: String = "2026-06-10T14:35:00Z",
    ): String =
        buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
            append("<gpx version=\"1.1\" creator=\"test\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk>")
            if (name != null) append("<name>").append(name).append("</name>")
            append("<trkseg>")
            append("<trkpt lat=\"44.7\" lon=\"38.7\"><time>").append(firstTime).append("</time></trkpt>")
            append("<trkpt lat=\"44.71\" lon=\"38.71\"><time>2026-06-10T14:45:00Z</time></trkpt>")
            append("</trkseg></trk></gpx>")
        }

    private fun expectedName(
        timeMillis: Long,
        prefix: String,
    ): String {
        val dt = Instant.fromEpochMilliseconds(timeMillis).toLocalDateTime(TimeZone.currentSystemDefault())

        fun two(value: Int) = value.toString().padStart(2, '0')
        return prefix + two(dt.dayOfMonth) + "." + two(dt.monthNumber) + " " + two(dt.hour) + ":" + two(dt.minute)
    }

    @Test
    fun englishDateNameBecomesRussianForRussianUi() {
        val track = GpxImporter.parse("track.gpx", gpx("Wed 10 Jun 2026"), "enduro").tracks.single()
        val firstPoint = Instant.parse("2026-06-10T14:35:00Z").toEpochMilliseconds()
        assertEquals(expectedName(firstPoint, "Трек "), track.name)
        assertFalse(track.name.contains("Wed"))
        assertFalse(track.name.contains("Jun"))
        assertTrue(track.name.matches(Regex("^Трек \\d{2}\\.\\d{2} \\d{2}:\\d{2}$")))
    }

    @Test
    fun englishDateNameBecomesEnglishForEnglishUi() {
        val track = GpxImporter.parse("track.gpx", gpx("Sun 1 Mar 2026"), "enduro", "en").tracks.single()
        val firstPoint = Instant.parse("2026-06-10T14:35:00Z").toEpochMilliseconds()
        assertEquals(expectedName(firstPoint, "Track "), track.name)
        assertTrue(track.name.matches(Regex("^Track \\d{2}\\.\\d{2} \\d{2}:\\d{2}$")))
    }

    @Test
    fun userChosenNamesAreKeptAsIs() {
        val names =
            listOf(
                "Водопад Руфабго",
                "Утренний выезд на хребет",
                "Wed 10 Jun 2026 — закат", // user added a suffix, so it is no longer the bare template
                "Sunset ride",
            )
        names.forEach { name ->
            val track = GpxImporter.parse("track.gpx", gpx(name), "enduro").tracks.single()
            assertEquals(name, track.name)
        }
    }

    @Test
    fun dateNamedFileWithoutTrackNameAlsoGetsLocalizedName() {
        val track = GpxImporter.parse("Wed 10 Jun 2026.gpx", gpx(null), "enduro").tracks.single()
        val firstPoint = Instant.parse("2026-06-10T14:35:00Z").toEpochMilliseconds()
        assertEquals(expectedName(firstPoint, "Трек "), track.name)
    }

    @Test
    fun generatedNameUsesFirstTimestampedPoint() {
        val xml = gpx("Thu 11 Jun 2026", firstTime = "2026-06-11T04:05:00Z")
        val track = GpxImporter.parse("track.gpx", xml, "enduro").tracks.single()
        val firstPoint = Instant.parse("2026-06-11T04:05:00Z").toEpochMilliseconds()
        assertEquals(expectedName(firstPoint, "Трек "), track.name)
    }
}
