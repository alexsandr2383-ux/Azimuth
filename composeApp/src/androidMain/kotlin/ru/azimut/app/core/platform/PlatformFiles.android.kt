package ru.azimut.app.core.platform

import java.io.File
import java.security.MessageDigest
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

actual object PlatformFiles {
    private val root: File
        get() {
            val base = AndroidApp.context.getExternalFilesDir(null) ?: AndroidApp.context.filesDir
            return File(base, "NavData")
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
            val source = File(absolutePath)
            val target = File(root, relativePath)
            target.parentFile?.mkdirs()
            Files.move(
                source.toPath(),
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

    // --- Phone-wide scan ---
    // Android 11+ hides other apps' folders behind «All files access», which Google Play does
    // not grant to navigation apps. Instead the user picks the folders to scan once: the system
    // grant is persistable and needs no dangerous permission. Picked folders are kept in
    // SharedPreferences and walked through DocumentsContract, so files are read by content URI.
    private val SCAN_EXTS = ru.azimut.app.core.import.ImportExts.ALL
    private val SCAN_PREFS = "azimut_scan"
    private val SCAN_KEY = "trees"

    /**
     * Folders approved for scanning. Grants can be revoked from system settings or expire, so the
     * stored list is intersected with the live persisted permissions — otherwise the UI would keep
     * promising a scan that silently finds nothing.
     */
    private fun scanTrees(): List<android.net.Uri> =
        runCatching {
            val granted =
                AndroidApp.context.contentResolver.persistedUriPermissions
                    .filter { it.isReadPermission }
                    .map { it.uri }
                    .toSet()
            AndroidApp.context
                .getSharedPreferences(SCAN_PREFS, android.content.Context.MODE_PRIVATE)
                .getStringSet(SCAN_KEY, emptySet())
                .orEmpty()
                .mapNotNull { runCatching { android.net.Uri.parse(it) }.getOrNull() }
                .filter { it in granted }
        }.getOrDefault(emptyList())

    /** Keeps the picked folder for later scans (called from the system folder picker). */
    fun addScanTree(uri: android.net.Uri) {
        val persisted =
            runCatching {
                AndroidApp.context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                true
            }.getOrElse {
                ru.azimut.app.core.log.AppLog.warn(
                    "SCAN",
                    "folder grant is not persistable ($uri): ${it.javaClass.simpleName}",
                )
                false
            }
        if (!persisted) return
        val trees = scanTrees().map { it.toString() }.toMutableSet()
        trees += uri.toString()
        AndroidApp.context
            .getSharedPreferences(SCAN_PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .putStringSet(SCAN_KEY, trees)
            .apply()
    }

    actual fun scanExternalFiles(): List<String> {
        // A file reachable through two overlapping trees must appear once: duplicates would be
        // imported twice (tracks, points).
        val found = LinkedHashSet<String>()
        scanTrees().forEach { walkTree(it, found, 0) }
        return found.toList()
    }

    private fun walkTree(
        tree: android.net.Uri,
        found: MutableSet<String>,
        depth: Int,
    ) {
        if (depth > SafScanPolicy.MAX_DEPTH || found.size >= SafScanPolicy.MAX_FILES) return
        // A tree root URI is /tree/<id>, not /document/<id>: getDocumentId() throws there, which
        // silently killed the whole scan. Children built below are document URIs.
        val parentId =
            runCatching {
                if (android.provider.DocumentsContract.isDocumentUri(AndroidApp.context, tree)) {
                    android.provider.DocumentsContract.getDocumentId(tree)
                } else {
                    android.provider.DocumentsContract.getTreeDocumentId(tree)
                }
            }.getOrNull() ?: return
        val children =
            runCatching {
                android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            }.getOrNull() ?: return
        val projection =
            arrayOf(
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
        runCatching {
            AndroidApp.context.contentResolver.query(children, projection, null, null, null)?.use { c ->
                while (c.moveToNext() && found.size < SafScanPolicy.MAX_FILES) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    val doc =
                        runCatching {
                            android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id)
                        }.getOrNull() ?: continue
                    if (mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (!SafScanPolicy.shouldDescend(name, depth, found.size)) continue
                        walkTree(doc, found, depth + 1)
                    } else if (SafScanPolicy.isImportable(name, SCAN_EXTS)) {
                        found += doc.toString()
                    }
                }
            }
        }
    }

    private fun isContentPath(path: String): Boolean = path.startsWith("content://")

    private fun queryName(uri: android.net.Uri): String? =
        runCatching {
            AndroidApp.context.contentResolver
                .query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()

    actual fun externalName(absolutePath: String): String {
        if (isContentPath(absolutePath)) {
            queryName(android.net.Uri.parse(absolutePath))?.takeIf { it.isNotBlank() }?.let { return it }
            // Providers that do not answer DISPLAY_NAME: decode the document id tail instead of
            // showing "primary%3ADownload%2Ftrack.gpx".
            return contentUriFileName(absolutePath)
        }
        return absolutePath.substringAfterLast('/').substringAfterLast('\\')
    }

    actual fun externalSize(absolutePath: String): Long =
        runCatching {
            if (isContentPath(absolutePath)) {
                AndroidApp.context.contentResolver
                    .query(
                        android.net.Uri.parse(absolutePath),
                        arrayOf(android.provider.OpenableColumns.SIZE),
                        null,
                        null,
                        null,
                    )?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L } ?: -1L
            } else {
                File(absolutePath).length()
            }
        }.getOrDefault(-1L)

    actual fun readExternalFile(absolutePath: String): ByteArray? =
        runCatching {
            if (isContentPath(absolutePath)) {
                AndroidApp.context.contentResolver
                    .openInputStream(android.net.Uri.parse(absolutePath))
                    ?.use { it.readBytes() }
            } else {
                val f = File(absolutePath)
                if (f.isFile && f.canRead()) f.readBytes() else null
            }
        }.getOrNull()

    actual fun copyExternalToNavData(
        absolutePath: String,
        relativePath: String,
    ): Boolean =
        runCatching {
            val target = File(root, relativePath)
            target.parentFile?.mkdirs()
            if (isContentPath(absolutePath)) {
                AndroidApp.context.contentResolver
                    .openInputStream(android.net.Uri.parse(absolutePath))
                    ?.use { input -> target.outputStream().use { out -> input.copyTo(out, 64 * 1024) } }
                    ?: return@runCatching false
            } else {
                File(absolutePath).copyTo(target, overwrite = true)
            }
            true
        }.getOrDefault(false)

    actual fun scanFolderCount(): Int = scanTrees().size

    actual fun hasScanFolders(): Boolean = scanTrees().isNotEmpty()

    actual fun pickScanFolder() {
        ScanFolderPicker.request()
    }

    actual fun clearScanFolders() {
        scanTrees().forEach { uri ->
            runCatching {
                AndroidApp.context.contentResolver.releasePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        AndroidApp.context
            .getSharedPreferences(SCAN_PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .remove(SCAN_KEY)
            .apply()
    }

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

/** Bound to the activity's folder picker in MainActivity; a no-op until the activity exists. */
object ScanFolderPicker {
    var request: () -> Unit = {}
}

actual object PlatformInfo {
    actual val name: String = "Android"
    actual val isDesktop: Boolean = false
}
