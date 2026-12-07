package ru.azimut.app.core.storage

import ru.azimut.app.core.map.MbTiles
import ru.azimut.app.core.platform.PlatformFiles
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

actual object Backup {
    private val root: File
        get() = File(PlatformFiles.navDataRoot())

    private val dir: File
        get() = File(root, "backups").apply { mkdirs() }

    /** Move [from] over [to]; atomic when the filesystem supports it. */
    private fun moveAtomically(
        from: File,
        to: File,
    ) {
        to.parentFile?.mkdirs()
        runCatching {
            Files.move(
                from.toPath(),
                to.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }.onFailure {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    actual fun create(): String? =
        runCatching {
            PlatformFiles.ensureDirs()
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
            var name = "azimut-backup-$stamp.zip"
            var target = File(dir, name)
            var suffix = 2
            while (target.exists()) {
                name = "azimut-backup-$stamp-$suffix.zip"
                target = File(dir, name)
                suffix++
            }
            // Write next to the target and only then rename: a killed process must not leave a
            // truncated zip that list() would offer as a valid backup.
            val tmp = File(dir, "$name.tmp")
            val ok =
                runCatching {
                    ZipOutputStream(tmp.outputStream().buffered()).use { zip ->
                        val base = root
                        base
                            .walkTopDown()
                            .filter { it.isFile }
                            .filterNot { it.name.endsWith(".tmp", ignoreCase = true) }
                            .filterNot { it.relativeTo(base).invariantSeparatorsPath.startsWith("backups/") }
                            .filterNot { it.relativeTo(base).invariantSeparatorsPath.startsWith(".restore-") }
                            .forEach { file ->
                                val entryName = file.relativeTo(base).invariantSeparatorsPath
                                zip.putNextEntry(ZipEntry(entryName))
                                file.inputStream().use { it.copyTo(zip) }
                                zip.closeEntry()
                            }
                    }
                    // A backup that cannot be opened is not a backup.
                    ZipFile(tmp).use { zip -> require(zip.entries().asSequence().any()) }
                    moveAtomically(tmp, target)
                }.isSuccess
            if (!ok) {
                tmp.delete()
                return null
            }
            name
        }.getOrNull()

    actual fun list(): List<BackupEntry> =
        runCatching {
            dir
                .listFiles()
                ?.filter { it.isFile && it.name.endsWith(".zip", ignoreCase = true) }
                // A truncated archive from an older build must not be offered for restore.
                ?.filter { file -> runCatching { ZipFile(file).use { it.entries().asSequence().any() } }.getOrDefault(false) }
                ?.map { BackupEntry(it.name, it.length(), it.lastModified()) }
                ?.sortedByDescending { it.modifiedAt }
                ?: emptyList()
        }.getOrDefault(emptyList())

    actual fun restore(name: String): Boolean =
        runCatching {
            if (name.contains('/') || name.contains('\\') || !name.endsWith(".zip", ignoreCase = true)) {
                return false
            }
            val source = File(dir, name)
            if (!source.isFile) return false
            // Never restore without a rollback point.
            if (create() == null) return false
            MbTiles.closeAll()

            // Extract into a staging directory first: a broken archive or a failed write must not
            // leave half of NavData replaced. Only a fully extracted set is moved into place.
            val staging =
                File(root, ".restore-staging").apply {
                    deleteRecursively()
                    mkdirs()
                }
            val stagingPath = staging.canonicalFile.toPath()
            val extracted =
                runCatching {
                    ZipInputStream(source.inputStream().buffered()).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            if (entry.isDirectory) continue
                            val relative = entry.name.replace('\\', '/')
                            if (relative.startsWith("backups/") || relative.startsWith(".restore-")) continue
                            val dest = File(staging, relative).canonicalFile
                            if (!dest.path.startsWith(stagingPath.toString() + File.separator)) continue
                            dest.parentFile?.mkdirs()
                            dest.outputStream().use { zip.copyTo(it) }
                            zip.closeEntry()
                        }
                    }
                    true
                }.getOrDefault(false)
            if (!extracted) {
                staging.deleteRecursively()
                return false
            }

            val rootPath = root.canonicalFile
            val moved =
                runCatching {
                    staging
                        .walkTopDown()
                        .filter { it.isFile }
                        .toList()
                        .forEach { file ->
                            val relative = file.relativeTo(staging).invariantSeparatorsPath
                            moveAtomically(file, File(rootPath, relative))
                        }
                    true
                }.getOrDefault(false)
            staging.deleteRecursively()
            moved
        }.getOrDefault(false)
}
