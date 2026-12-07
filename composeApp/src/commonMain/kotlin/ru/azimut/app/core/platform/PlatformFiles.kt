package ru.azimut.app.core.platform

/**
 * Storage root for the shared NavData/ folder.
 * All paths passed to read/write are relative to that root.
 */
expect object PlatformFiles {
    fun navDataRoot(): String

    fun ensureDirs()

    fun readText(relativePath: String): String?

    fun readBytes(relativePath: String): ByteArray?

    /** SHA-256 of a NavData file, streamed (no full-file buffer); null when unreadable. */
    fun sha256(relativePath: String): String?

    fun writeText(
        relativePath: String,
        text: String,
    )

    fun writeBytes(
        relativePath: String,
        bytes: ByteArray,
    )

    fun listFiles(relativeDir: String): List<String>

    /** All file paths under [relativeDir] (or the whole NavData root), relative to the root. */
    fun listAllFiles(relativeDir: String = ""): List<String>

    /** Free space on the NavData volume in bytes; -1 when unknown. */
    fun freeSpaceBytes(): Long

    fun copy(
        fromRelativePath: String,
        toRelativePath: String,
    ): Boolean

    fun size(relativePath: String): Long

    /** Epoch millis of the last modification; 0 when unknown. */
    fun lastModified(relativePath: String): Long

    fun delete(relativePath: String): Boolean

    fun exists(relativePath: String): Boolean

    /** Absolute path of a fresh temp file inside NavData; `.tmp` files are never synced. */
    fun newTempPath(prefix: String = "sync"): String

    fun readAbsolute(absolutePath: String): ByteArray?

    fun writeAbsolute(
        absolutePath: String,
        bytes: ByteArray,
    ): Boolean

    /** Moves/replaces a NavData file; used to commit a streamed download atomically. */
    fun moveAbsoluteTo(
        absolutePath: String,
        relativePath: String,
    ): Boolean

    /** Copies a NavData file to an absolute temp path; used to upload without loading it. */
    fun copyRelativeToAbsolute(
        relativePath: String,
        absolutePath: String,
    ): Boolean

    fun deleteAbsolute(absolutePath: String): Boolean

    /**
     * Scan of user-approved folders (Android: folders picked once with the system picker; files
     * arrive as content URIs). Returns matching paths/URIs, or empty when nothing was approved.
     */
    fun scanExternalFiles(): List<String>

    /** File name of an external (path or content URI) item. */
    fun externalName(absolutePath: String): String

    /** Size in bytes of an external (absolute-path) file; -1 when unavailable. */
    fun externalSize(absolutePath: String): Long

    fun readExternalFile(absolutePath: String): ByteArray?

    /** Stages an external file into NavData (e.g. import/) so the normal import pipeline can take it. */
    fun copyExternalToNavData(
        absolutePath: String,
        relativePath: String,
    ): Boolean

    /** Number of folders approved for scanning (desktop: 0). */
    fun scanFolderCount(): Int

    /** Android: at least one folder approved for scanning (desktop: always true). */
    fun hasScanFolders(): Boolean

    /** Opens the system folder picker and remembers the chosen folder (desktop: no-op). */
    fun pickScanFolder()

    /** Forgets every folder approved for scanning and releases the system grants. */
    fun clearScanFolders()
}

expect object PlatformInfo {
    val name: String

    /** Mouse-driven UI: plain clicks only pan/select, actions live in the right-click menu. */
    val isDesktop: Boolean
}
