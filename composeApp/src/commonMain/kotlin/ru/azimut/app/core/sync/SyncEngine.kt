package ru.azimut.app.core.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.azimut.app.core.platform.PlatformFiles

/** One synced file in a manifest: path, size, mtime. Hashes of big blobs (maps) are skipped.
 *  [remoteModifiedAt]/[remoteSize] record the remote side's state at the last successful sync
 *  (baseline): 0 = file was not on the remote side then. Lets plan() tell "unchanged echo"
 *  apart from a real edit on either device. */
@Serializable
data class SyncEntry(
    val path: String,
    val size: Long,
    val modifiedAt: Long,
    val hash: String = "",
    val remoteModifiedAt: Long = 0,
    val remoteSize: Long = 0,
)

@Serializable
data class SyncManifest(
    val entries: List<SyncEntry> = emptyList(),
    val savedAt: Long = 0,
)

/** A remote side (local folder via SAF/java.nio, or a WebDAV root). */
interface RemoteStorage {
    val name: String

    suspend fun read(relativePath: String): ByteArray?

    suspend fun write(
        relativePath: String,
        bytes: ByteArray,
    ): Boolean

    suspend fun delete(relativePath: String): Boolean

    /** All files under the root with their sizes and mtimes (epoch millis; 0 = unknown). */
    suspend fun listAll(): List<SyncEntry>

    /**
     * Streams a remote file to an absolute temp path. Default keeps the old ByteArray path for
     * fakes/tests; real storages override it, so a 500 MB map never lands in memory.
     */
    suspend fun downloadTo(
        relativePath: String,
        absolutePath: String,
    ): Boolean = read(relativePath)?.let { PlatformFiles.writeAbsolute(absolutePath, it) } ?: false

    /** Streams an absolute temp file to the remote side; default is the ByteArray fallback. */
    suspend fun uploadFrom(
        relativePath: String,
        absolutePath: String,
    ): Boolean = PlatformFiles.readAbsolute(absolutePath)?.let { write(relativePath, it) } ?: false
}

object SyncEngine {
    const val MANIFEST = "sync_manifest.json"

    /**
     * Files are streamed through temp files: `RemoteStorage.downloadTo/uploadFrom` never build a
     * ByteArray of the whole file, so multi-hundred-MB maps/DEM do not OOM the app.
     */
    private const val HASH_LIMIT_BYTES = 1024L * 1024

    /** Small unchanged files are byte-compared once per run: mtime alone can be preserved by tools. */
    private const val VERIFY_UNCHANGED_LIMIT_BYTES = 256L * 1024

    private fun contentHash(bytes: ByteArray): String {
        var h = 0xcbf29ce484222325uL
        for (b in bytes) {
            h = h xor (b.toLong() and 0xFF).toULong()
            h *= 0x100000001b3uL
        }
        return h.toString(16)
    }

    /** Folders/files never synced: backups recursively, temp files, the sync manifest itself. */
    private fun excluded(path: String): Boolean =
        when {
            path == MANIFEST -> true
            path.startsWith("backups/") -> true
            path.endsWith(".tmp", ignoreCase = true) -> true
            // Recording autosave chunks are device-local state, not content.
            path.startsWith("tracks/autosave-") || path == "tracks/autosave.gpx" -> true
            // Per-device state: weather of another place, scan bookmarks, half-written files.
            path == "weather.json" || path == "phone-scan.json" || path == "import/autoscan.json" -> true
            path.endsWith(".sync-tmp", ignoreCase = true) -> true
            path.startsWith("import/") -> false // import/ is synced so both devices pick it up
            else -> false
        }

    private val json = Json { ignoreUnknownKeys = true }

    /** Local manifest of NavData content. Hash only small state files, not map tile caches. */
    fun localManifest(): SyncManifest {
        val entries =
            PlatformFiles
                .listAllFiles("")
                .filterNot(::excluded)
                .map { path ->
                    val size = PlatformFiles.size(path)
                    val mtime = PlatformFiles.lastModified(path)
                    // FNV-1a over bytes: the previous String.hashCode() was text-only and 32-bit,
                    // so two different binary files could hash equal and be skipped as identical.
                    // Tile caches hold tens of thousands of tiny files; hashing them made the
                    // first sync crawl for minutes, so maps/ relies on size+mtime only.
                    val hash =
                        if (size <= HASH_LIMIT_BYTES && !path.startsWith("maps/")) {
                            PlatformFiles.readBytes(path)?.let(::contentHash) ?: ""
                        } else {
                            ""
                        }
                    SyncEntry(path, size, mtime, hash)
                }
        return SyncManifest(entries, System.currentTimeMillis())
    }

    data class Plan(
        val upload: List<String>,
        val download: List<String>,
        val conflicts: List<Conflict>,
        /** Same size and close mtimes with no hash: contents must be compared before deciding. */
        val verify: List<String> = emptyList(),
    )

    data class Conflict(
        val path: String,
        val localModifiedAt: Long,
        val remoteModifiedAt: Long,
    )

    /**
     * Computes the transfer plan. With a baseline manifest (saved by the last successful
     * run) each file is classified by what changed since then: untouched echo files are
     * skipped, a one-sided edit transfers, edits on both sides conflict. Without a
     * baseline the legacy policy applies: newer mtime wins; near-tie with differing
     * content is a conflict.
     */
    fun plan(
        local: SyncManifest,
        remote: List<SyncEntry>,
        baseline: SyncManifest? = null,
    ): Plan {
        // Defensive: callers may hand in unfiltered manifests; backups/tmp never sync.
        val localEntries = local.entries.filterNot { excluded(it.path) }
        val remoteEntries = remote.filterNot { excluded(it.path) }
        val remoteByPath = remoteEntries.associateBy { it.path }
        val localByPath = localEntries.associateBy { it.path }
        val baseByPath = baseline?.entries?.associateBy { it.path } ?: emptyMap()
        val upload = mutableListOf<String>()
        val download = mutableListOf<String>()
        val conflicts = mutableListOf<Conflict>()
        val verify = mutableListOf<String>()
        // Sub-second FS jitter: differences under 500 ms count as a tie.
        for (entry in localEntries) {
            val remoteEntry = remoteByPath[entry.path]
            if (remoteEntry == null) {
                upload.add(entry.path)
                continue
            }
            val base = baseByPath[entry.path]
            if (base != null && base.remoteModifiedAt != 0L) {
                val localChanged = entry.modifiedAt != base.modifiedAt || entry.size != base.size
                val remoteChanged =
                    remoteEntry.modifiedAt != base.remoteModifiedAt || remoteEntry.size != base.remoteSize
                when {
                    !localChanged && !remoteChanged ->
                        if (entry.size <= VERIFY_UNCHANGED_LIMIT_BYTES) verify.add(entry.path) else Unit
                    localChanged && !remoteChanged -> upload.add(entry.path)
                    remoteChanged && !localChanged -> download.add(entry.path)
                    entry.size == remoteEntry.size && entry.hash.isNotBlank() && entry.hash == remoteEntry.hash -> continue
                    else -> conflicts.add(Conflict(entry.path, entry.modifiedAt, remoteEntry.modifiedAt))
                }
                continue
            }
            when {
                entry.modifiedAt > remoteEntry.modifiedAt + 500 -> upload.add(entry.path)
                remoteEntry.modifiedAt > entry.modifiedAt + 500 -> download.add(entry.path)
                entry.size == remoteEntry.size && entry.hash.isNotBlank() && entry.hash == remoteEntry.hash -> {
                    // Identical content under shifted mtimes (echo of an earlier transfer).
                }
                // Equal size, near-equal mtimes and no hash (files above the hash limit):
                // the old code fell through here and did nothing, so such a file was
                // never synced again. Compare the bytes instead of guessing.
                entry.size == remoteEntry.size && (entry.hash.isBlank() || remoteEntry.hash.isBlank()) ->
                    verify.add(entry.path)
                else -> conflicts.add(Conflict(entry.path, entry.modifiedAt, remoteEntry.modifiedAt))
            }
        }
        for (entry in remoteEntries) {
            if (!localByPath.containsKey(entry.path)) download.add(entry.path)
        }
        return Plan(upload, download, conflicts, verify)
    }

    /** Writes the local manifest next to the data so the next run knows the last state. */
    fun saveManifest(manifest: SyncManifest) {
        runCatching { PlatformFiles.writeText(MANIFEST, json.encodeToString(manifest)) }
    }

    fun loadManifest(): SyncManifest? {
        val text = PlatformFiles.readText(MANIFEST) ?: return null
        return runCatching { json.decodeFromString<SyncManifest>(text.removePrefix("\uFEFF")) }.getOrNull()
    }

    sealed class Result {
        data class Done(
            val uploaded: Int,
            val downloaded: Int,
            val conflictCopies: Int,
        ) : Result()

        data class Cancelled(
            val uploaded: Int,
            val downloaded: Int,
        ) : Result()

        data class Failed(
            val message: String,
        ) : Result()
    }

    /**
     * Runs the two-way sync. Never deletes: files missing on one side are copied,
     * not dropped. A conflict keeps both versions — the older side as a stamped copy —
     * and transfers the winner so the next run converges instead of re-detecting.
     */
    suspend fun run(
        storage: RemoteStorage,
        isCancelled: () -> Boolean = { false },
        onProgress: (done: Int, total: Int, phase: String) -> Unit = { _, _, _ -> },
        // Pre-sync safety snapshot is done by the caller (Backup.create()), blocking restore lock is UI's job.
    ): Result {
        val baseline = loadManifest()
        val localNow = localManifest()
        val remoteNow = storage.listAll()
        val plan = plan(localNow, remoteNow, baseline)
        val localByPath = localNow.entries.associateBy { it.path }
        val remoteByPath = remoteNow.associateBy { it.path }
        // Paths from a remote listing are untrusted: a hostile WebDAV server or a
        // spoofed manifest must not write outside NavData.
        val failed = mutableSetOf<String>()
        val unsafe =
            (plan.upload + plan.download + plan.conflicts.map { it.path } + plan.verify)
                .filterNot { safePath(it) }
        failed.addAll(unsafe)
        var uploaded = 0
        var downloaded = 0
        var conflictCopies = 0
        val uploads = plan.upload.filter(::safePath)
        val downloads = plan.download.filter(::safePath)
        val conflicts = plan.conflicts.filter { safePath(it.path) }.toMutableList()

        // Equal size, close mtime, no hash: decide by content, never by guessing.
        for (path in plan.verify.filter(::safePath)) {
            if (isCancelled()) return Result.Cancelled(uploaded, downloaded)
            val localBytes = PlatformFiles.readBytes(path)
            val remoteBytes = storage.read(path)
            if (localBytes != null && remoteBytes != null && localBytes.contentEquals(remoteBytes)) continue
            conflicts.add(
                Conflict(
                    path,
                    localByPath[path]?.modifiedAt ?: 0L,
                    remoteByPath[path]?.modifiedAt ?: 0L,
                ),
            )
        }

        val total = uploads.size + downloads.size + conflicts.size
        var done = 0

        for (path in downloads) {
            if (isCancelled()) return Result.Cancelled(uploaded, downloaded)
            onProgress(done++, total, "download")
            val temp = PlatformFiles.newTempPath("sync-dl")
            if (!storage.downloadTo(path, temp)) {
                PlatformFiles.deleteAbsolute(temp)
                failed.add(path)
                continue
            }
            val remoteEntry = remoteByPath[path]
            val localEntry = localByPath[path]
            val remoteSize = remoteEntry?.size ?: 0L
            // A local file that would be overwritten in a conflict case is kept as a copy.
            if (PlatformFiles.exists(path) &&
                localEntry != null &&
                remoteEntry != null &&
                PlatformFiles.size(path) != remoteSize &&
                abs(localEntry.modifiedAt - remoteEntry.modifiedAt) <= 1_000
            ) {
                val copy = PlatformFiles.newTempPath("sync-copy")
                if (PlatformFiles.copyRelativeToAbsolute(path, copy) &&
                    PlatformFiles.moveAbsoluteTo(copy, conflictPath(path))
                ) {
                    conflictCopies++
                } else {
                    PlatformFiles.deleteAbsolute(copy)
                }
            }
            if (!PlatformFiles.moveAbsoluteTo(temp, path)) {
                PlatformFiles.deleteAbsolute(temp)
                failed.add(path)
                continue
            }
            if (remoteSize > 0 && PlatformFiles.size(path) != remoteSize) {
                failed.add(path)
                continue
            }
            downloaded++
        }
        for (path in uploads) {
            if (isCancelled()) return Result.Cancelled(uploaded, downloaded)
            onProgress(done++, total, "upload")
            val temp = PlatformFiles.newTempPath("sync-ul")
            if (!PlatformFiles.copyRelativeToAbsolute(path, temp)) {
                failed.add(path)
                continue
            }
            if (storage.uploadFrom(path, temp)) uploaded++ else failed.add(path)
            PlatformFiles.deleteAbsolute(temp)
        }
        for (conflict in conflicts) {
            if (isCancelled()) return Result.Cancelled(uploaded, downloaded)
            onProgress(done++, total, "conflict")
            // Same mtime, differing content: keep the older side as a stamped copy
            // and transfer the winner, so both sides end up identical.
            val localTemp = PlatformFiles.newTempPath("sync-local")
            val remoteTemp = PlatformFiles.newTempPath("sync-remote")
            val localOk = PlatformFiles.copyRelativeToAbsolute(conflict.path, localTemp)
            val remoteOk = storage.downloadTo(conflict.path, remoteTemp)
            if (localOk && remoteOk) {
                val ok =
                    if (conflict.localModifiedAt >= conflict.remoteModifiedAt) {
                        val loserUploaded = storage.uploadFrom(conflictPath(conflict.path), remoteTemp)
                        val winnerUploaded = storage.uploadFrom(conflict.path, localTemp)
                        if (winnerUploaded) uploaded++ else failed.add(conflict.path)
                        loserUploaded && winnerUploaded
                    } else {
                        val loserKept = PlatformFiles.moveAbsoluteTo(localTemp, conflictPath(conflict.path))
                        val winnerKept = PlatformFiles.moveAbsoluteTo(remoteTemp, conflict.path)
                        if (winnerKept) downloaded++ else failed.add(conflict.path)
                        loserKept && winnerKept
                    }
                if (!ok && conflict.path !in failed) failed.add(conflict.path)
                conflictCopies++
            } else {
                failed.add(conflict.path)
            }
            PlatformFiles.deleteAbsolute(localTemp)
            PlatformFiles.deleteAbsolute(remoteTemp)
        }
        // Baseline for the next run: what each side looked like after this sync.
        // Paths that failed keep no remote baseline (0), so the next run retries them
        // instead of believing both sides were already in sync.
        val next = baselineManifest(localManifest(), storage.listAll())
        saveManifest(
            next.copy(
                entries =
                    next.entries.map {
                        if (it.path in failed) it.copy(remoteModifiedAt = 0L, remoteSize = 0L) else it
                    },
            ),
        )
        return Result.Done(uploaded, downloaded, conflictCopies)
    }

    /** NavData-relative paths only: no absolute paths, no "..", no backslashes. */
    private fun safePath(path: String): Boolean = path.isNotBlank() && !path.startsWith("/") && !path.contains("..") && !path.contains('\\')

    /** Merges local and remote listings into the next-run baseline ([SyncEntry.remoteModifiedAt]). */
    private fun baselineManifest(
        local: SyncManifest,
        remote: List<SyncEntry>,
    ): SyncManifest {
        val remoteByPath = remote.associateBy { it.path }
        return SyncManifest(
            local.entries.map { entry ->
                val r = remoteByPath[entry.path]
                entry.copy(remoteModifiedAt = r?.modifiedAt ?: 0L, remoteSize = r?.size ?: 0L)
            },
            System.currentTimeMillis(),
        )
    }

    private fun conflictPath(path: String): String {
        val dir = path.substringBeforeLast('/')
        val name = path.substringAfterLast('/')
        val stamp = System.currentTimeMillis()
        return if (dir == path) "conflict-$stamp-$name" else "$dir/conflict-$stamp-$name"
    }
}

private fun abs(value: Long): Long = if (value < 0) -value else value
