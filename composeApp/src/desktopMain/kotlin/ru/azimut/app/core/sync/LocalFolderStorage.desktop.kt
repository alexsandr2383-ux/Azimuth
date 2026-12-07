package ru.azimut.app.core.sync

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

actual class LocalFolderStorage actual constructor(
    private val config: String,
) : RemoteStorage {
    private val dir: File = File(config)
    override val name: String
        get() = dir.absolutePath.substringAfterLast(File.separatorChar).ifBlank { dir.absolutePath }

    private fun resolve(relativePath: String): File {
        // Zip-slip guard: the resolved path must stay under the root.
        val root = dir.canonicalFile
        val target = File(dir, relativePath.replace('\\', '/')).canonicalFile
        require(target.path.startsWith(root.path + File.separator) || target == root) {
            "path escapes the sync root"
        }
        return target
    }

    override suspend fun read(relativePath: String): ByteArray? =
        runCatching {
            val file = resolve(relativePath)
            if (file.isFile) file.readBytes() else null
        }.getOrNull()

    override suspend fun write(
        relativePath: String,
        bytes: ByteArray,
    ): Boolean =
        runCatching {
            val file = resolve(relativePath)
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".sync-tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(file) || file.delete() && tmp.renameTo(file)
        }.getOrDefault(false)

    override suspend fun downloadTo(
        relativePath: String,
        absolutePath: String,
    ): Boolean =
        runCatching {
            val source = resolve(relativePath)
            if (!source.isFile) return false
            val target = File(absolutePath)
            target.parentFile?.mkdirs()
            Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        }.getOrDefault(false)

    override suspend fun uploadFrom(
        relativePath: String,
        absolutePath: String,
    ): Boolean =
        runCatching {
            val source = File(absolutePath)
            if (!source.isFile) return false
            val target = resolve(relativePath)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".sync-tmp")
            Files.copy(source.toPath(), tmp.toPath(), StandardCopyOption.REPLACE_EXISTING)
            tmp.renameTo(target) || target.delete() && tmp.renameTo(target)
        }.getOrDefault(false)

    override suspend fun delete(relativePath: String): Boolean =
        runCatching {
            resolve(relativePath).delete()
        }.getOrDefault(false)

    override suspend fun listAll(): List<SyncEntry> =
        runCatching {
            if (!dir.isDirectory) return emptyList()
            dir
                .walkTopDown()
                .filter { it.isFile }
                .map { SyncEntry(it.relativeTo(dir).invariantSeparatorsPath, it.length(), it.lastModified()) }
                .toList()
        }.getOrDefault(emptyList())
}
