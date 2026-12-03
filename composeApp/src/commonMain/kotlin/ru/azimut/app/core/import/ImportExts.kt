package ru.azimut.app.core.import

/**
 * Single source of truth for importable extensions. Previously three copies existed
 * (NavData/import scan, phone-wide scan, platform file walk) and they drifted: `.wpt`
 * was added to two of them and the phone scan silently ignored those files.
 */
object ImportExts {
    val TRACK = setOf("gpx", "kml", "kmz", "tcx", "geojson", "json", "wpt", "osf")
    val MAP = setOf("mbtiles", "sqlitedb", "gpkg")
    val DEM = setOf("hgt", "tif", "tiff")
    val ALL: Set<String> = TRACK + MAP + DEM
}
