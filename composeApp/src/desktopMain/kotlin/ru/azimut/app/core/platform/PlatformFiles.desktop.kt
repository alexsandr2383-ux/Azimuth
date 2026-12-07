package ru.azimut.app.core.platform

import java.io.File
import java.security.MessageDigest
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

actual object PlatformFiles {
    private val root: File
        get() {
            val home = System.getProperty("user.home") ?: "."
            return File(home, "Documents/Azimut/NavData")
        }

    actual fun navDataRoot(): String = root.absolutePath

    actual fun ensureDirs() {
        listOf(
            "maps",
            "tracks",
            "dem",
            "photos",
            "voice",
            "backups",
            "import",
            "protected",
            "export",
            "routing/segments4",
            "routing/profiles2",
        ).forEach {
            File(root, it).mkdirs()
        }
    }

    actual fun readText(relativePath: String): String? =
        runCatching {
            val file = File(root, relativePath)
            if (file.exists()) file.readText() else null
        }.getOrNull()

    actual fun readBytes(relativePath: String): ByteArray? =
        runCatching {
            val file = File(root, relativePath)
            if (file.exists()) file.readBytes() else null
        }.getOrNull()

    actual fun sha256(relativePath: String): String? =
        runCatching {
            val file = File(root, relativePath)
            if (!file.isFile) return@runCatching null
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()

    actual fun writeText(
        relativePath: String,
        text: String,
    ) {
        writeAtomically(File(root, relativePath), text.toByteArray(Charsets.UTF_8))
    }

    actual fun writeBytes(
        relativePath: String,
        bytes: ByteArray,
    ) {
        writeAtomically(File(root, relativePath), bytes)
    }

    actual fun listFiles(relativeDir: String): List<String> = File(root, relativeDir).listFiles()?.filter { it.isFile }?.map { it.name } ?: emptyList()

    actual fun listAllFiles(relativeDir: String): List<String> {
        val base = File(root, relativeDir)
        if (!base.exists()) return emptyList()
        return base
            .walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toList()
    }

    actual fun freeSpaceBytes(): Long = runCatching { root.usableSpace }.getOrDefault(-1L)

    actual fun copy(
        fromRelativePath: String,
        toRelativePath: String,
    ): Boolean =
        runCatching {
            val source = File(root, fromRelativePath)
            val target = File(root, toRelativePath)
            target.parentFile?.mkdirs()
            source.copyTo(target, overwrite = true)
            true
        }.getOrDefault(false)

    actual fun size(relativePath: String): Long = runCatching { File(root, relativePath).length() }.getOrDefault(0L)

    actual fun delete(relativePath: String): Boolean = File(root, relativePath).delete()

    actual fun lastModified(relativePath: String): Long = runCatching { File(root, relativePath).lastModified() }.getOrDefault(0L)

    actual fun exists(relativePath: String): Boolean = File(root, relativePath).exists()

    actual fun newTempPath(prefix: String): String {
        val file = File(root, "$prefix-${java.util.UUID.randomUUID()}.tmp")
        file.parentFile?.mkdirs()
        return file.absolutePath
    }

    actual fun readAbsolute(absolutePath: String): ByteArray? = runCatching { File(absolutePath).readBytes() }.getOrNull()

    actual fun writeAbsolute(
        absolutePath: String,
        bytes: ByteArray,
    ): Boolean =
        runCatching {
            val file = File(absolutePath)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
            true
        }.getOrDefault(false)

    actual fun moveAbsoluteTo(
        absolutePath: String,
        relativePath: String,
    ): Boolean =
        runCatching {
            val target = File(root, relativePath)
            target.parentFile?.mkdirs()
            Files.move(
                File(absolutePath).toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
            true
        }.getOrElse {
            runCatching {
                File(absolutePath).copyTo(File(root, relativePath), overwrite = true)
                File(absolutePath).delete()
                true
            }.getOrDefault(false)
        }

    actual fun copyRelativeToAbsolute(
        relativePath: String,
        absolutePath: String,
    ): Boolean =
        runCatching {
            val target = File(absolutePath)
            target.parentFile?.mkdirs()
            File(root, relativePath).copyTo(target, overwrite = true)
            true
        }.getOrDefault(false)

    actual fun deleteAbsolute(absolutePath: String): Boolean = runCatching { File(absolutePath).delete() }.getOrDefault(false)

    // --- Desktop scan: Documents + Downloads under the user home (no extra permission needed). ---

    private val SCAN_EXTS = setOf("gpx", "kml", "kmz", "tcx", "geojson", "json", "mbtiles", "sqlitedb", "gpkg", "hgt", "tif", "tiff")

    // NavData holds the app's own points.json/settings.json/tracks: scanning it made the
    // auto-import report its own files as broken tracks on every launch.
    private val SKIP_DIRS =
        setOf(
            "Android",
            ".android",
            "node_modules",
            ".git",
            ".gradle",
            "build",
            "NavData",
        )
    private val SKIP_NAMES = setOf("points.json", "settings.json", "autoscan.json", "index.json", "manifest.json")

    actual fun scanExternalFiles(): List<String> {
        val home = File(System.getProperty("user.home") ?: return emptyList())
        val found = mutableListOf<String>()

        fun walk(
            dir: File,
            depth: Int,
        ) {
            if (depth > 6 || found.size >= 500) return
            val list = runCatching { dir.listFiles() }.getOrNull() ?: return
            for (f in list) {
                if (found.size >= 500) return
                if (f.isDirectory) {
                    if (f.name in SKIP_DIRS || f.name.startsWith(".")) continue
                    walk(f, depth + 1)
                } else {
                    val ext = f.extension.lowercase()
                    if (f.name.lowercase() in SKIP_NAMES) continue
                    if (ext == "json" && !looksLikeGeoJson(f)) continue
                    if (ext in SCAN_EXTS && f.length() > 0L) found.add(f.absolutePath)
                }
            }
        }
        walk(File(home, "Documents"), 0)
        walk(File(home, "Downloads"), 0)
        return found
    }

    /** `.json` is only an import format when it is GeoJSON, not the app's own state files. */
    private fun looksLikeGeoJson(file: File): Boolean =
        runCatching {
            val head =
                file.inputStream().use { input ->
                    val buffer = ByteArray(512)
                    val read = input.read(buffer)
                    if (read <= 0) "" else String(buffer, 0, read, Charsets.UTF_8)
                }
            head.contains("FeatureCollection", ignoreCase = true) || head.contains("\"features\"", ignoreCase = true)
        }.getOrDefault(false)

    actual fun externalName(absolutePath: String): String = absolutePath.substringAfterLast('/').substringAfterLast('\\')

    actual fun externalSize(absolutePath: String): Long =
        runCatching {
            File(absolutePath).length()
        }.getOrDefault(-1L)

    actual fun readExternalFile(absolutePath: String): ByteArray? =
        runCatching {
            val f = File(absolutePath)
            if (f.isFile && f.canRead()) f.readBytes() else null
        }.getOrNull()

    actual fun copyExternalToNavData(
        absolutePath: String,
        relativePath: String,
    ): Boolean =
        runCatching {
            val target = File(root, relativePath)
            target.parentFile?.mkdirs()
            File(absolutePath).copyTo(target, overwrite = true)
            true
        }.getOrDefault(false)

    actual fun scanFolderCount(): Int = 0

    actual fun hasScanFolders(): Boolean = true

    actual fun pickScanFolder() = Unit

    actual fun clearScanFolders() = Unit

    /** Writes via a temp file + rename so a crash mid-write never leaves a truncated file. */
    private fun writeAtomically(
        file: File,
        bytes: ByteArray,
    ) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + "." + System.nanoTime() + ".tmp")
        tmp.outputStream().use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

actual object PlatformInfo {
    actual val name: String = System.getProperty("os.name") ?: "Windows"
    actual val isDesktop: Boolean = true
}
