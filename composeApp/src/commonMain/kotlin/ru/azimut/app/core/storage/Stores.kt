package ru.azimut.app.core.storage

import kotlin.time.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.azimut.app.core.ai.AI_API_KEY_SECRET
import ru.azimut.app.core.ai.AiProviders
import ru.azimut.app.core.gpx.Gpx
import ru.azimut.app.core.log.AppLog
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.model.KIND_ROUTE
import ru.azimut.app.core.model.KIND_TRACK
import ru.azimut.app.core.model.TrackSummary
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.toSummary
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.sync.SecretStore

private val json =
    Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

private inline fun <reified T> decode(text: String): T? = runCatching { json.decodeFromString<T>(text.removePrefix("\uFEFF")) }.getOrNull()

/**
 * Decodes [path]; if the file exists but is unreadable, keeps a copy next to it so the
 * next save cannot silently wipe the user's data.
 */
private inline fun <reified T> loadOrPreserve(path: String): T? {
    val text = PlatformFiles.readText(path) ?: return null
    return decode<T>(text) ?: run {
        runCatching { PlatformFiles.writeText("$path.corrupt", text) }
        null
    }
}

class SettingsStore {
    fun load(): AppSettings {
        val stored = loadOrPreserve<AppSettings>("settings.json") ?: return AppSettings()
        // v1: "cache" appeared after geocache import; v2: "competition" for checkpoints.
        // Existing installs keep a saved poiTypes set, so new types stay invisible without this.
        var next = stored
        // Migration: the cloud key used to sit in plain text (and in every backup). Move it to
        // the encrypted store once, then keep settings.json free of it.
        if (next.aiApiKey.isNotBlank()) {
            SecretStore.saveSecret(AI_API_KEY_SECRET, next.aiApiKey)
            next = next.copy(aiApiKey = "", aiKeySet = true)
            runCatching { save(next) }
                .onFailure { AppLog.error("STORE", "settings key migration write failed", it) }
        }
        // Old installs only knew YandexGPT and have aiProvider absent (default "gemini"),
        // while settings.json still points at the Yandex endpoint. Keep a configured Yandex
        // account as-is; otherwise switch to the free default so no key is demanded.
        if (next.aiProvider == AiProviders.gemini.id && next.aiBaseUrl.contains("yandex")) {
            val yandexConfigured =
                next.aiKeySet ||
                    next.aiFolderId.isNotBlank() ||
                    !SecretStore.loadSecret(AI_API_KEY_SECRET).isNullOrBlank()
            next =
                if (yandexConfigured) {
                    next.copy(aiProvider = AiProviders.yandex.id)
                } else {
                    next.copy(
                        aiBaseUrl = AiProviders.gemini.baseUrl,
                        aiModel = AiProviders.gemini.model,
                        aiFolderId = "",
                    )
                }
            runCatching { save(next) }
                .onFailure { AppLog.error("STORE", "AI provider migration write failed", it) }
        }
        if (next.poiTypesVersion < 1) {
            next =
                next.copy(
                    poiTypes = if (next.poiTypes.isEmpty()) PoiTypes.defaults else next.poiTypes + PoiTypes.CACHE,
                    poiTypesVersion = 1,
                )
        }
        if (next.poiTypesVersion < 2) {
            next =
                next.copy(
                    poiTypes = if (next.poiTypes.isEmpty()) PoiTypes.defaults else next.poiTypes + PoiTypes.COMPETITION,
                    poiTypesVersion = 2,
                )
        }
        // v3: food, fuel and transport existed as types but were missing from the saved set,
        // so hundreds of imported POIs of these kinds stayed invisible on the map.
        if (next.poiTypesVersion < 3) {
            next =
                next.copy(
                    poiTypes =
                        if (next.poiTypes.isEmpty()) {
                            PoiTypes.defaults
                        } else {
                            next.poiTypes + listOf(PoiTypes.FOOD, PoiTypes.SHOP, PoiTypes.FUEL, PoiTypes.TRANSPORT)
                        },
                    poiTypesVersion = 3,
                )
        }
        // v4: shops got their own type (a bag instead of the food cup).
        if (next.poiTypesVersion < 4) {
            next =
                next.copy(
                    poiTypes = if (next.poiTypes.isEmpty()) PoiTypes.defaults else next.poiTypes + PoiTypes.SHOP,
                    poiTypesVersion = 4,
                )
        }
        return next
    }

    /** False when settings.json could not be written; callers show the failure instead of lying. */
    fun save(settings: AppSettings): Boolean {
        PlatformFiles.ensureDirs()
        return runCatching {
            PlatformFiles.writeText("settings.json", json.encodeToString(settings))
            true
        }.onFailure { AppLog.error("STORE", "settings.json write failed", it) }.getOrDefault(false)
    }
}

class PointsStore {
    /** Set when [load] had to rebuild points.json from a snapshot in backups/. */
    var recoveredFrom: String? = null
        private set

    fun load(): List<Waypoint> {
        recoveredFrom = null
        val text = PlatformFiles.readText("points.json") ?: return emptyList()
        decode<List<Waypoint>>(text)?.let { return it }
        // Corrupt file: keep the exact bytes for manual recovery, then try the newest valid
        // snapshot instead of silently returning an empty collection (the next save would wipe it).
        runCatching { PlatformFiles.writeText("points.json.corrupt", text) }
        val (snapshot, restored) = PointsBackup.readLatestValid() ?: return emptyList()
        if (restored.isEmpty()) return emptyList()
        runCatching {
            PlatformFiles.writeText("points.json", json.encodeToString(restored))
            PlatformFiles.writeText("points.gpx", Gpx.writeWaypoints(restored))
        }.onFailure { AppLog.error("STORE", "points recovery write failed", it) }
        recoveredFrom = snapshot
        AppLog.warn("STORE", "points.json corrupt; restored ${restored.size} points from $snapshot")
        return restored
    }

    /** False when points.json could not be written; callers keep the edit visibly unsaved. */
    fun save(points: List<Waypoint>): Boolean {
        PlatformFiles.ensureDirs()
        val jsonText = json.encodeToString(points)
        // Snapshot the state we are about to overwrite, so an import or a wipe can be undone.
        // It has its own guard: a full disk or a failed snapshot must never block the actual save.
        runCatching { PointsBackup.capture(jsonText) }
            .onFailure { AppLog.error("STORE", "points snapshot failed", it) }
        return runCatching {
            PlatformFiles.writeText("points.json", jsonText)
            PlatformFiles.writeText("points.gpx", Gpx.writeWaypoints(points))
            true
        }.onFailure { AppLog.error("STORE", "points.json write failed", it) }.getOrDefault(false)
    }
}

/**
 * Rotation of points.json snapshots in backups/: the last [KEEP] states that differed from the
 * one being written. Kept deliberately dumb — no zip, no timestamps parsing — because this is
 * the last line of defence for the whole point collection.
 */
object PointsBackup {
    const val KEEP = 3
    private const val DIR = "backups"
    private const val PREFIX = "points-"

    /** Snapshot names, oldest first. */
    fun list(): List<String> =
        PlatformFiles
            .listFiles(DIR)
            .filter { it.startsWith(PREFIX) && it.endsWith(".json") }
            .sorted()

    /** Newest snapshot that still decodes, for recovery from a corrupt points.json. */
    fun readLatestValid(): Pair<String, List<Waypoint>>? {
        for (name in list().asReversed()) {
            val text = PlatformFiles.readText("$DIR/$name") ?: continue
            decode<List<Waypoint>>(text)?.let { return name to it }
        }
        return null
    }

    /** Names that must go so that at most [keep] snapshots survive (oldest first). */
    fun prune(
        names: List<String>,
        keep: Int = KEEP,
    ): List<String> = names.dropLast(keep.coerceAtLeast(0))

    /** Snapshots are throttled: a point edit every second must not rewrite three copies of 3 MB. */
    const val MIN_INTERVAL_MS = 10L * 60 * 1000

    fun capture(
        nextJson: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val current = PlatformFiles.readText("points.json") ?: return
        if (current == nextJson) return
        val lastSnapshotAt = list().lastOrNull()?.let { PlatformFiles.lastModified("$DIR/$it") } ?: 0L
        if (lastSnapshotAt > 0 && nowMillis - lastSnapshotAt < MIN_INTERVAL_MS) return
        var stamp = nowMillis
        while (PlatformFiles.exists("$DIR/$PREFIX$stamp.json")) stamp++
        PlatformFiles.writeText("$DIR/$PREFIX$stamp.json", current)
        prune(list()).forEach { PlatformFiles.delete("$DIR/$it") }
    }
}

@Serializable
data class TrashedTrack(
    val summary: TrackSummary,
    val deletedAt: Long,
)

/** Pure trash rules, kept free of I/O so they can be unit-tested. */
object TrashPolicy {
    const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000

    fun expired(
        items: List<TrashedTrack>,
        now: Long,
    ): List<TrashedTrack> = items.filter { now - it.deletedAt > RETENTION_MS }

    fun add(
        items: List<TrashedTrack>,
        entry: TrashedTrack,
    ): List<TrashedTrack> = listOf(entry) + items.filterNot { it.summary.id == entry.summary.id }
}

class TrackStore {
    fun save(track: Track) {
        PlatformFiles.ensureDirs()
        PlatformFiles.writeText("tracks/${track.id}.gpx", Gpx.writeTrack(track))
        val summaries = list().toMutableList()
        summaries.removeAll { it.id == track.id }
        summaries.add(0, track.toSummary())
        PlatformFiles.writeText("tracks/index.json", json.encodeToString(summaries))
    }

    fun list(): List<TrackSummary> {
        val stored = loadOrPreserve<List<TrackSummary>>("tracks/index.json") ?: return rebuildIndex()
        if (stored.none { it.durationSeconds == null }) return stored
        // One-time upgrade: an index written before durationSeconds existed gets its entries
        // re-parsed from the GPX files. Routes legitimately have no duration (plannedTimeSeconds
        // arrived later and is absent from older GPX), so only recorded tracks trigger this.
        if (stored.none { it.durationSeconds == null && it.kind != KIND_ROUTE }) return stored
        val fresh = rebuildIndex()
        if (fresh.isEmpty()) return stored
        // Upgrade in place: keep the stored entry identity (dates, names) and fill in only
        // the duration; entries whose GPX is gone survive as they are.
        val byId = fresh.associateBy { it.id }
        return stored.map { s -> byId[s.id]?.let { s.copy(durationSeconds = it.durationSeconds ?: s.durationSeconds) } ?: s }
    }

    /**
     * Splash-safe listing: the stored index, or file-name placeholders when it is
     * missing/broken — parsing a multi-megabyte GPX on ART takes a minute, so the
     * real rebuild happens in the background via [rebuildIfStale].
     */
    fun listQuick(): List<TrackSummary> {
        loadOrPreserve<List<TrackSummary>>("tracks/index.json")?.let { return it }
        return PlatformFiles
            .listFiles("tracks")
            .filter { it.endsWith(".gpx", ignoreCase = true) && it != "autosave.gpx" }
            .map {
                val id = it.substringBeforeLast('.')
                TrackSummary(
                    id = id,
                    name = id,
                    profile = "enduro",
                    startedAt = PlatformFiles.lastModified("tracks/$it"),
                    distanceMeters = 0.0,
                    pointCount = 0,
                    kind = KIND_TRACK,
                )
            }.sortedByDescending { it.startedAt }
    }

    /** Returns the freshly rebuilt index when it was stale, or null when nothing changed. */
    fun rebuildIfStale(): List<TrackSummary>? {
        val stored = loadOrPreserve<List<TrackSummary>>("tracks/index.json")
        val stale =
            stored == null ||
                stored.any { it.durationSeconds == null && it.kind != KIND_ROUTE }
        if (stale) return rebuildIndex().ifEmpty { stored }
        return reconcileMissingFiles(stored)
    }

    /**
     * The GPX file and `index.json` are written separately, so a crash, a second instance or an
     * interrupted import can leave a valid track in `tracks/` that the journal never lists.
     * Parse only the files the index does not know about and merge them in.
     */
    private fun reconcileMissingFiles(stored: List<TrackSummary>): List<TrackSummary>? {
        val known = stored.mapTo(HashSet()) { it.id }
        val missing =
            PlatformFiles
                .listFiles("tracks")
                .filter { it.endsWith(".gpx", ignoreCase = true) && it != "autosave.gpx" }
                .map { it.substringBeforeLast('.') }
                .filterNot { it in known }
        if (missing.isEmpty()) return null
        val parsed = missing.mapNotNull { parseSummary("$it.gpx") }
        if (parsed.isEmpty()) return null
        ru.azimut.app.core.log.AppLog
            .debug("REBUILD", "index missed ${parsed.size} tracks: ${parsed.joinToString { it.id }}")
        val merged = (parsed + stored).sortedByDescending { it.startedAt }
        PlatformFiles.writeText("tracks/index.json", json.encodeToString(merged))
        return merged
    }

    /** Summary of one stored GPX, or null when the file is missing or cannot be parsed. */
    private fun parseSummary(fileName: String): TrackSummary? {
        val text = PlatformFiles.readText("tracks/$fileName") ?: return null
        val track = runCatching { Gpx.parseImport(text).tracks.firstOrNull() }.getOrNull() ?: return null
        return track.copy(id = fileName.substringBeforeLast('.')).toSummary()
    }

    /** Recreates the journal index from the GPX files in tracks/ when it is missing or damaged. */
    private fun rebuildIndex(): List<TrackSummary> {
        val t0 = System.currentTimeMillis()
        val summaries =
            PlatformFiles
                .listFiles("tracks")
                .filter { it.endsWith(".gpx", ignoreCase = true) && it != "autosave.gpx" }
                .mapNotNull { fileName ->
                    val fileStart = System.currentTimeMillis()
                    val summary = parseSummary(fileName)
                    if (summary != null) {
                        ru.azimut.app.core.log.AppLog
                            .debug("REBUILD", "$fileName ${System.currentTimeMillis() - fileStart} ms")
                    }
                    summary
                }.sortedByDescending { it.startedAt }
        ru.azimut.app.core.log.AppLog
            .debug("REBUILD", "total ${System.currentTimeMillis() - t0} ms, ${summaries.size} tracks")
        if (summaries.isNotEmpty()) {
            runCatching { PlatformFiles.writeText("tracks/index.json", json.encodeToString(summaries)) }
        }
        return summaries
    }

    fun load(id: String): Track? {
        val text = PlatformFiles.readText("tracks/$id.gpx") ?: return null
        return runCatching { Gpx.parseImport(text).tracks.firstOrNull() }.getOrNull()?.let { track ->
            val summary = list().firstOrNull { it.id == id }
            track.copy(
                id = id,
                name = summary?.name ?: track.name,
                kind = summary?.kind ?: track.kind,
                // Barometric/GPS spikes would ruin the profile, the totals and the grades.
                points =
                    ru.azimut.app.core.model
                        .AltitudeFilter
                        .clean(track.points),
            )
        }
    }

    /** Moves the track to the trash (kept [TrashPolicy.RETENTION_MS]); falls back to a plain delete if it cannot be copied. */
    fun delete(id: String): Boolean {
        val path = "tracks/$id.gpx"
        val summary = list().firstOrNull { it.id == id }
        if (summary != null && PlatformFiles.exists(path) && PlatformFiles.copy(path, "tracks/trash/$id.gpx")) {
            val entry = TrashedTrack(summary, Clock.System.now().toEpochMilliseconds())
            runCatching { PlatformFiles.writeText(TRASH_INDEX, json.encodeToString(TrashPolicy.add(listTrash(), entry))) }
        }
        var deleted = PlatformFiles.delete(path) || !PlatformFiles.exists(path)
        if (!deleted) {
            // Windows can keep the handle for a moment (cloud sync, antivirus): truncate, retry.
            runCatching { PlatformFiles.writeBytes(path, ByteArray(0)) }
            deleted = PlatformFiles.delete(path) || !PlatformFiles.exists(path)
        }
        if (!deleted) {
            ru.azimut.app.core.log.AppLog
                .error("TRACKS", "cannot delete tracks/$id.gpx")
            return false
        }
        val summaries = list().filterNot { it.id == id }
        PlatformFiles.writeText("tracks/index.json", json.encodeToString(summaries))
        // The journal shows the stored index: make sure the entry is really gone, otherwise the
        // row would stay with placeholder stats.
        val stillListed = list().any { it.id == id }
        if (stillListed) {
            ru.azimut.app.core.log.AppLog
                .error("TRACKS", "index still lists $id after delete")
        }
        return !stillListed
    }

    fun listTrash(): List<TrashedTrack> = loadOrPreserve<List<TrashedTrack>>(TRASH_INDEX) ?: emptyList()

    private fun saveTrash(items: List<TrashedTrack>) = PlatformFiles.writeText(TRASH_INDEX, json.encodeToString(items))

    fun restore(id: String): Boolean {
        val entry = listTrash().firstOrNull { it.summary.id == id } ?: return false
        if (!PlatformFiles.copy("tracks/trash/$id.gpx", "tracks/$id.gpx")) return false
        val summaries = list().filterNot { it.id == id }.toMutableList()
        summaries.add(0, entry.summary)
        PlatformFiles.writeText("tracks/index.json", json.encodeToString(summaries))
        PlatformFiles.delete("tracks/trash/$id.gpx")
        saveTrash(listTrash().filterNot { it.summary.id == id })
        return true
    }

    fun purge(id: String) = purgeMany(listOf(id))

    /** Removes several trash entries with a single index write; missing files are not an error. */
    fun purgeMany(ids: Collection<String>) {
        if (ids.isEmpty()) return
        ids.forEach { PlatformFiles.delete("tracks/trash/$it.gpx") }
        saveTrash(listTrash().filterNot { it.summary.id in ids })
    }

    /** Permanently removes trash entries older than the retention period. */
    fun purgeExpired() {
        val now = Clock.System.now().toEpochMilliseconds()
        TrashPolicy.expired(listTrash(), now).forEach { purge(it.summary.id) }
    }

    /**
     * Crash-safe autosave as append-only chunks instead of rewriting the whole track.
     * A 10-hour recording used to rewrite its entire GPX (~5 MB) every few points —
     * O(N^2) writes, flash wear and visible stalls. Now every flush rewrites at most
     * the open chunk of [AUTOSAVE_CHUNK] points.
     */
    fun autosave(track: Track) {
        PlatformFiles.ensureDirs()
        runCatching {
            if (autosaveTrackId != track.id) {
                clearAutosave()
                autosaveTrackId = track.id
                autosaveFlushed = 0
            }
            while (track.points.size - autosaveFlushed >= AUTOSAVE_CHUNK) {
                writeAutosaveChunk(autosaveFlushed / AUTOSAVE_CHUNK, track, autosaveFlushed, AUTOSAVE_CHUNK)
                autosaveFlushed += AUTOSAVE_CHUNK
            }
            writeAutosaveChunk(
                autosaveFlushed / AUTOSAVE_CHUNK,
                track,
                autosaveFlushed,
                track.points.size - autosaveFlushed,
            )
        }
    }

    private fun writeAutosaveChunk(
        index: Int,
        track: Track,
        from: Int,
        count: Int,
    ) {
        val sb = StringBuilder()
        if (index == 0) {
            sb.append(autosaveJson.encodeToString(AutosaveHeader.from(track))).append('\n')
        }
        for (i in from until from + count) {
            sb.append(autosaveJson.encodeToString(track.points[i])).append('\n')
        }
        PlatformFiles.writeText("tracks/$AUTOSAVE_PREFIX$index.jsonl", sb.toString())
    }

    fun loadAutosave(): Track? {
        val chunks =
            PlatformFiles
                .listFiles("tracks")
                .filter { it.startsWith(AUTOSAVE_PREFIX) && it.endsWith(".jsonl") }
                .sortedBy { it.removePrefix(AUTOSAVE_PREFIX).removeSuffix(".jsonl").toIntOrNull() ?: Int.MAX_VALUE }
        if (chunks.isNotEmpty()) {
            var header: AutosaveHeader? = null
            val points = mutableListOf<TrackPoint>()
            for (name in chunks) {
                val text = PlatformFiles.readText("tracks/$name") ?: continue
                for (line in text.lineSequence()) {
                    if (line.isBlank()) continue
                    if (header == null) {
                        val parsed = runCatching { autosaveJson.decodeFromString<AutosaveHeader>(line) }.getOrNull()
                        if (parsed != null) {
                            header = parsed
                            continue
                        }
                    }
                    runCatching { autosaveJson.decodeFromString<TrackPoint>(line) }.getOrNull()?.let { points.add(it) }
                }
            }
            val meta = header
            if (meta != null && points.isNotEmpty()) {
                return Track(
                    id = meta.id,
                    name = meta.name,
                    profile = meta.profile,
                    startedAt = meta.startedAt,
                    points = points,
                    susanin = meta.susanin,
                    kind = meta.kind,
                )
            }
        }
        // Autosave written by an older version: one full GPX file.
        val text = PlatformFiles.readText("tracks/autosave.gpx") ?: return null
        return runCatching { Gpx.parseImport(text).tracks.firstOrNull() }.getOrNull()
    }

    fun clearAutosave() {
        runCatching {
            PlatformFiles
                .listFiles("tracks")
                .filter { (it.startsWith(AUTOSAVE_PREFIX) && it.endsWith(".jsonl")) || it == "autosave.gpx" }
                .forEach { PlatformFiles.delete("tracks/$it") }
        }
        autosaveTrackId = null
        autosaveFlushed = 0
    }

    /** Track metadata for the chunked autosave; points are stored one JSON per line. */
    @Serializable
    private data class AutosaveHeader(
        val id: String,
        val name: String,
        val profile: String,
        val startedAt: Long,
        val susanin: Boolean = false,
        val kind: String = KIND_TRACK,
    ) {
        companion object {
            fun from(track: Track) =
                AutosaveHeader(
                    track.id,
                    track.name,
                    track.profile,
                    track.startedAt,
                    track.susanin,
                    track.kind,
                )
        }
    }

    private var autosaveTrackId: String? = null
    private var autosaveFlushed = 0

    /** Compact JSON: one point per line, so chunks can be parsed line by line. */
    private val autosaveJson = Json { ignoreUnknownKeys = true }

    private companion object {
        const val TRASH_INDEX = "tracks/trash/index.json"
        const val AUTOSAVE_PREFIX = "autosave-"
        const val AUTOSAVE_CHUNK = 200
    }
}
