package ru.azimut.app.core.import

/** Reads a .kml out of a .kmz archive (doc.kml preferred, else the first .kml). */
expect object ZipKml {
    fun extract(bytes: ByteArray): String?

    /**
     * Every file entry of an archive (name → bytes), capped in total size so a zip bomb
     * cannot exhaust memory. Used for OsmAnd `.osf` profile exports, which are zips with
     * `favorites.gpx`, track files and settings inside.
     */
    fun entries(
        bytes: ByteArray,
        maxTotalBytes: Long,
        onlyExtensions: Set<String> = emptySet(),
    ): Map<String, ByteArray>
}
