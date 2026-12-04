package ru.azimut.app.core.import

import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.sync.LocalFolderStorage

/**
 * Batch import for the desktop tools: walks a folder (a plain path on Windows, a SAF
 * tree on Android), parses every supported file with the same parsers the single-file
 * import uses, and reports what failed instead of stopping at the first error.
 */
data class BatchOutcome(
    val tracks: List<Track>,
    val waypoints: List<Waypoint>,
    val totalFiles: Int,
    val importedFiles: Int,
    val failed: List<String>,
)

object BatchImport {
    suspend fun fromFolder(
        location: String,
        profile: String,
        extensions: Set<String> = ImportExts.TRACK,
        maxFiles: Int = 2000,
        onProgress: (done: Int, total: Int, name: String) -> Unit = { _, _, _ -> },
    ): BatchOutcome {
        val storage = LocalFolderStorage(location)
        val files =
            storage
                .listAll()
                .map { it.path }
                .filter { path -> extensions.any { ext -> path.lowercase().endsWith(".$ext") } }
                .sorted()
                .take(maxFiles)
        val tracks = mutableListOf<Track>()
        val waypoints = mutableListOf<Waypoint>()
        val failed = mutableListOf<String>()
        var imported = 0
        files.forEachIndexed { index, path ->
            onProgress(index, files.size, path.substringAfterLast('/'))
            val bytes = storage.read(path)
            val parsed = if (bytes == null) null else parseOne(path, bytes, profile)
            if (parsed == null) {
                failed += path
            } else {
                tracks += parsed.first
                waypoints += parsed.second
                imported += 1
            }
        }
        onProgress(files.size, files.size, "")
        return BatchOutcome(tracks, waypoints, files.size, imported, failed)
    }

    /**
     * Parses one file; null means "cannot import". Waypoints get the file name as their
     * source so the desktop keeps the same "import set" idea as the phone.
     */
    fun parseOne(
        fileName: String,
        bytes: ByteArray,
        profile: String,
    ): Pair<List<Track>, List<Waypoint>>? {
        val name = fileName.substringAfterLast('/')
        val lower = name.lowercase()
        return runCatching {
            when {
                lower.endsWith(".osf") -> {
                    val parsed = OsmandExport.parse(bytes, profile)
                    if (parsed.tracks.isEmpty() && parsed.waypoints.isEmpty()) return null
                    parsed.tracks to parsed.waypoints.map { it.withSource(name) }
                }
                lower.endsWith(".wpt") -> {
                    val points = WptReader.parse(bytes, name)
                    if (points.isEmpty()) return null
                    emptyList<Track>() to points.map { it.withSource(name) }
                }
                lower.endsWith(".kmz") -> {
                    val kml = ZipKml.extract(bytes) ?: return null
                    val parsed = TrackImport.parse(name.substringBeforeLast('.') + ".kml", kml, profile)
                    if (parsed.outcome.failed || parsed.outcome.empty) return null
                    parsed.tracks to parsed.waypoints.map { it.withSource(name) }
                }
                else -> {
                    val text = bytes.toString(Charsets.UTF_8)
                    val parsed = TrackImport.parse(name, text, profile)
                    if (parsed.outcome.failed || parsed.outcome.empty) return null
                    parsed.tracks to parsed.waypoints.map { it.withSource(name) }
                }
            }
        }.getOrNull()
    }

    private fun Waypoint.withSource(source: String): Waypoint = if (this.source.isBlank()) copy(source = source) else this
}
