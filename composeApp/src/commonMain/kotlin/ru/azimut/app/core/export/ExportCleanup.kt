package ru.azimut.app.core.export

import ru.azimut.app.core.platform.PlatformFiles

/** An `.mbtiles` left in export/ whose identical twin already sits in maps/. */
data class ExportDuplicate(
    val name: String,
    val bytes: Long,
)

data class ExportScan(
    val duplicates: List<ExportDuplicate>,
) {
    val totalBytes: Long get() = duplicates.sumOf { it.bytes }

    val isEmpty: Boolean get() = duplicates.isEmpty()
}

data class ExportDeleteResult(
    val deleted: Int,
    val bytes: Long,
    val failed: Int,
)

/**
 * Finds map files that were copied from `export/` into `maps/` but left in export.
 *
 * Only exact content matches are reported: same file name, same size and equal SHA-256.
 * GPX exports and files that differ from maps are never touched.
 */
object ExportCleanup {
    private const val EXPORT_DIR = "export"
    private const val MAPS_DIR = "maps"
    private const val MAP_EXTENSION = ".mbtiles"

    fun scan(): ExportScan {
        val exports =
            PlatformFiles
                .listFiles(EXPORT_DIR)
                .filter { it.endsWith(MAP_EXTENSION, ignoreCase = true) }
                .map { "$EXPORT_DIR/$it" }
        if (exports.isEmpty()) return ExportScan(emptyList())
        val maps =
            PlatformFiles
                .listFiles(MAPS_DIR)
                .filter { it.endsWith(MAP_EXTENSION, ignoreCase = true) }
                .map { "$MAPS_DIR/$it" }
        if (maps.isEmpty()) return ExportScan(emptyList())
        return ExportScan(
            duplicatesByName(
                exports = exports,
                maps = maps,
                sizeOf = PlatformFiles::size,
                hashOf = PlatformFiles::sha256,
            ),
        )
    }

    /** Deletes only the duplicates found by [scan]; returns how many files and bytes went away. */
    fun delete(scan: ExportScan): ExportDeleteResult {
        var deleted = 0
        var bytes = 0L
        var failed = 0
        for (duplicate in scan.duplicates) {
            if (PlatformFiles.delete("$EXPORT_DIR/${duplicate.name}")) {
                deleted++
                bytes += duplicate.bytes
            } else {
                failed++
            }
        }
        return ExportDeleteResult(deleted, bytes, failed)
    }

    /**
     * Pure part, testable without device storage: matches by base name, size and hash.
     * Paths are relative to NavData (`export/x.mbtiles`, `maps/x.mbtiles`).
     */
    internal fun duplicatesByName(
        exports: List<String>,
        maps: List<String>,
        sizeOf: (String) -> Long,
        hashOf: (String) -> String?,
    ): List<ExportDuplicate> {
        val mapsByName = maps.associateBy { it.substringAfterLast('/') }
        val result = mutableListOf<ExportDuplicate>()
        for (exportPath in exports) {
            val name = exportPath.substringAfterLast('/')
            val mapPath = mapsByName[name] ?: continue
            val exportSize = sizeOf(exportPath)
            if (exportSize <= 0 || exportSize != sizeOf(mapPath)) continue
            val exportHash = hashOf(exportPath) ?: continue
            val mapHash = hashOf(mapPath) ?: continue
            if (exportHash == mapHash) result += ExportDuplicate(name, exportSize)
        }
        return result
    }
}
