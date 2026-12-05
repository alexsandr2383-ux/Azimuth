package ru.azimut.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.azimut.app.core.gpx.GpxImportOutcome
import ru.azimut.app.core.import.TrackImportDetect
import ru.azimut.app.core.gpx.GpxImporter
import ru.azimut.app.core.location.TrackRecorder
import ru.azimut.app.core.map.UserMaps
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackSummary
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.platform.AppCommands
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.platform.PlatformLocation
import ru.azimut.app.core.platform.applyBarIcons
import ru.azimut.app.core.platform.applySystemBars
import ru.azimut.app.core.export.AutoExport
import ru.azimut.app.core.storage.AutoScan
import ru.azimut.app.core.points.PointMerge
import ru.azimut.app.core.storage.PhoneScan
import ru.azimut.app.core.storage.PointsStore
import ru.azimut.app.core.storage.SettingsStore
import ru.azimut.app.core.storage.TrackStore
import ru.azimut.app.ui.LocalLang
import ru.azimut.app.ui.components.PlatformBackHandler
import ru.azimut.app.ui.components.ShareFeedback
import ru.azimut.app.core.photo.WikimediaPhotos
import ru.azimut.app.ui.components.deletePhoto
import ru.azimut.app.ui.components.deleteVoice
import ru.azimut.app.ui.screens.AboutScreen
import ru.azimut.app.ui.screens.HelpScreen
import ru.azimut.app.ui.screens.JournalScreen
import ru.azimut.app.ui.screens.MapScreen
import ru.azimut.app.ui.screens.PlanPickHint
import ru.azimut.app.ui.screens.PointsScreen
import ru.azimut.app.ui.screens.RoutePlanDraft
import ru.azimut.app.ui.screens.RoutePlannerScreen
import ru.azimut.app.ui.screens.SettingsScreen
import ru.azimut.app.ui.screens.ToolsScreen
import ru.azimut.app.ui.theme.AzimutTheme
import ru.azimut.app.ui.tr

enum class Screen {
    Map,
    Points,
    Journal,
    Routes,
    RoutePlanner,
    Settings,
    Tools,
    Help,
    About,
}

/** One file pending import: from NavData/import/ (navKey) or anywhere on the phone (absPath). */
private data class ScanItem(
    val name: String,
    val navKey: String?,
    val absPath: String?,
    val fingerprint: String,
)

@Composable
fun App() {
    val settingsStore = remember { SettingsStore() }
    val pointsStore = remember { PointsStore() }
    val trackStore = remember { TrackStore() }
    val scope = rememberCoroutineScope()
    val pointsSaveMutex = remember { Mutex() }

    var settings by remember { mutableStateOf(AppSettings()) }
    var points by remember { mutableStateOf<List<Waypoint>>(emptyList()) }
    var summaries by remember { mutableStateOf<List<TrackSummary>>(emptyList()) }
    var trash by remember { mutableStateOf<List<ru.azimut.app.core.storage.TrashedTrack>>(emptyList()) }
    var screen by remember { mutableStateOf(Screen.Map) }
    val backStack = remember { mutableStateListOf<Screen>() }
    val showMapRequest by AppCommands.showMap.collectAsState()
    // A file shared into the app bumps this counter and re-runs the import scan.
    val rescanRequest by AppCommands.rescan.collectAsState()
    LaunchedEffect(showMapRequest) {
        if (showMapRequest > 0) {
            backStack.clear()
            screen = Screen.Map
        }
    }
    var ready by remember { mutableStateOf(false) }
    // Bumped whenever NavData content may have changed, so DEM caches and the
    // protected-areas layer reload without an app restart.
    var dataVersion by remember { mutableIntStateOf(0) }
    var pendingRecovery by remember { mutableStateOf<Track?>(null) }
    var shownTrack by remember { mutableStateOf<Track?>(null) }
    var backgroundTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var following by remember { mutableStateOf(false) }
    var followSetup by remember {
        mutableStateOf(
            ru.azimut.app.core.routing
                .FollowSetup(),
        )
    }
    var startupScanMessage by remember { mutableStateOf<String?>(null) }
    var trackDeleteError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val t0 = System.currentTimeMillis()

        fun mark(label: String) =
            ru.azimut.app.core.log.AppLog
                .debug("SPLASH", "$label ${System.currentTimeMillis() - t0} ms")
        PlatformFiles.ensureDirs()
        mark("ensureDirs")
        UserMaps.refresh()
        mark("userMaps")
        ru.azimut.app.core.map.UserXyz
            .refresh()
        mark("userXyz")
        // points.json can hold thousands of imported POIs; keep decoding off the UI thread.
        settings = withContext(Dispatchers.Default) { settingsStore.load() }
        mark("settings")
        points = withContext(Dispatchers.Default) { pointsStore.load() }
        mark("points ${points.size}")
        // Never parse big GPX on the splash: listQuick uses the stored index or placeholders,
        // the (potentially minute-long) rebuild runs in the background after the map is up.
        summaries = withContext(Dispatchers.Default) { trackStore.listQuick() }
        mark("tracks ${summaries.size}")
        // Restore the tracks the user had on the map; ids may point at deleted files.
        if (settings.shownTrackIds.isNotEmpty()) {
            backgroundTracks =
                withContext(Dispatchers.Default) {
                    settings.shownTrackIds.mapNotNull { id -> runCatching { trackStore.load(id) }.getOrNull() }
                }
        }
        trash =
            withContext(Dispatchers.Default) {
                runCatching { trackStore.purgeExpired() }
                trackStore.listTrash()
            }
        mark("trash")
        // The autosave belongs to the live recording if the service is still running.
        pendingRecovery =
            if (TrackRecorder.state.value.recording) {
                null
            } else {
                val recovered = withContext(Dispatchers.Default) { trackStore.loadAutosave() }
                // A single-point autosave (GPS glitch, a test, an accidental REC tap) is junk:
                // offering to recover it every launch was maddening, so drop it silently.
                if (recovered != null && recovered.points.size < 2) {
                    withContext(Dispatchers.Default) { trackStore.clearAutosave() }
                    null
                } else {
                    recovered
                }
            }
        mark("autosave")
        ready = true
    }

    // Background journal index rebuild: parsing a multi-MB GPX takes ~a minute on ART,
    // so it must never sit between the app icon and the first map frame.
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        launch(Dispatchers.Default) {
            val full = runCatching { trackStore.rebuildIfStale() }.getOrNull() ?: return@launch
            if (full != summaries && full.isNotEmpty()) {
                summaries = full
                dataVersion++
            }
        }
    }

    if (!ready) {
        AzimutTheme {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        return
    }

    LaunchedEffect(settings.gpsSource, settings.gpsBaud) {
        PlatformLocation.configure(settings.gpsSource, settings.gpsBaud)
    }

    LaunchedEffect(settings.recordingIntervalSec, settings.batterySaver, settings.backgroundRecording, settings.skipStops) {
        TrackRecorder.configure(settings.recordingIntervalSec, settings.batterySaver, settings.skipStops)
        PlatformLocation.applySettings(
            settings.recordingIntervalSec,
            settings.batterySaver,
            settings.backgroundRecording,
        )
        // Re-arm GPS updates when the cadence changes mid-recording.
        if (TrackRecorder.state.value.recording) PlatformLocation.start()
    }

    LaunchedEffect(settings.hideSystemButtons) {
        applySystemBars(settings.hideSystemButtons)
        applyBarIcons(dark = settings.theme != "light")
    }

    // The journal and the Explorer counter follow every saved track (map button or tray).
    LaunchedEffect(Unit) {
        TrackRecorder.saved.collect { track ->
            summaries = trackStore.list()
            if (track.susanin) {
                settings = settings.copy(susaninCount = settings.susaninCount + 1)
                settingsStore.save(settings)
            }
            // AlpineQuest-style auto-export: best-effort GPX copy, never blocks the save flow.
            if (settings.autoExport) {
                val folder = settings.autoExportFolder
                scope.launch(Dispatchers.Default) { AutoExport.saveTrackCopy(track, folder) }
            }
        }
    }

    // Debounced async save: settings changes arrive in bursts (camera-pan interval,
    // slider drags) and the blocking settings.json write must not run on the UI thread.
    val appScope = rememberCoroutineScope()
    val settingsSaveJob = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val updateSettings: (AppSettings) -> Unit = { next ->
        settings = next
        settingsSaveJob.value?.cancel()
        settingsSaveJob.value =
            appScope.launch(Dispatchers.IO) {
                kotlinx.coroutines.delay(300)
                withContext(Dispatchers.IO) { settingsStore.save(next) }
            }
    }

    fun navigate(next: Screen) {
        if (next != screen) {
            backStack.add(screen)
            screen = next
        }
    }

    // Switching between the collection tabs keeps Back pointing to where the user came from.
    fun switchTab(next: Screen) {
        screen = next
    }

    /** «Назад» goes one step up the navigation stack, ending at the map. */
    fun goBack() {
        screen = backStack.removeLastOrNull() ?: Screen.Map
    }

    /** Shown tracks are persisted: without this a restart silently hid everything. */
    fun showTracks(tracks: List<Track>) {
        backgroundTracks = tracks
        updateSettings(settings.copy(shownTrackIds = tracks.map { it.id }.toSet()))
    }

    fun toggleTrackShown(track: Track) {
        if (shownTrack?.id == track.id) {
            shownTrack = null
            following = false
            updateSettings(settings.copy(shownTrackIds = backgroundTracks.map { it.id }.toSet()))
        } else if (backgroundTracks.any { it.id == track.id }) {
            showTracks(backgroundTracks.filterNot { it.id == track.id })
        } else {
            showTracks(backgroundTracks + track)
        }
    }

    fun renameTrack(
        track: Track,
        name: String,
    ) {
        runCatching { trackStore.save(track.copy(name = name)) }
        summaries = trackStore.list()
        if (shownTrack?.id == track.id) shownTrack = track.copy(name = name)
        backgroundTracks = backgroundTracks.map { if (it.id == track.id) track.copy(name = name) else it }
    }

    val trackDeleteFailedMessage =
        tr(
            "Не удалось удалить трек: файл занят или нет доступа. Закройте его на карте и повторите.",
            "Could not delete the track: the file is locked or access is denied. Close it on the map and retry.",
        )

    fun deleteTrack(id: String) {
        val deleted = runCatching { trackStore.delete(id) }.getOrDefault(false)
        if (!deleted) {
            trackDeleteError = trackDeleteFailedMessage
            return
        }
        if (shownTrack?.id == id) {
            shownTrack = null
            following = false
        }
        backgroundTracks = backgroundTracks.filterNot { it.id == id }
        // Keep the saved selection in sync, otherwise every launch retries missing ids.
        updateSettings(settings.copy(shownTrackIds = backgroundTracks.map { it.id }.toSet()))
        summaries = trackStore.list()
        trash = trackStore.listTrash()
    }
    // Saving rewrites the whole points.json/points.gpx, so it runs off the UI thread.
    // The mutex keeps writes in order when several edits happen quickly.
    val savePoints: suspend (List<Waypoint>) -> Boolean = { next ->
        pointsSaveMutex.withLock {
            withContext(Dispatchers.IO) { runCatching { pointsStore.save(next) }.getOrDefault(false) }
        }
    }
    // A failed disk write must not leave the UI showing an edit that is not on disk: revert and
    // tell the user instead of silently losing the change on the next launch.
    val pointsSaveFailedMessage =
        tr(
            "Не удалось сохранить точки на диск — изменение отменено.",
            "Could not save points to disk — the change was reverted.",
        )
    var pointsSaveError by remember { mutableStateOf<String?>(null) }

    fun persistPoints(
        before: List<Waypoint>,
        next: List<Waypoint>,
    ) {
        points = next
        scope.launch {
            if (!savePoints(next)) {
                points = before
                pointsSaveError = pointsSaveFailedMessage
            }
        }
    }

    val addPoint: (Waypoint) -> Unit = { point ->
        val before = points
        persistPoints(before, before + point)
    }
    val updatePoint: (Waypoint) -> Unit = { point ->
        val before = points
        persistPoints(before, before.map { if (it.id == point.id) point else it })
    }
    val deletePoint: (Waypoint) -> Unit = { point ->
        val before = points
        persistPoints(before, before.filter { it.id != point.id })
        point.photos.forEach(::deletePhoto)
        point.voiceNotes.forEach(::deleteVoice)
    }
    // Wikimedia Commons photos of the point: downloaded once, then they are ordinary local
    // photos (offline, shareable). Author and licence go into the description.
    val commonsNoPhotos = tr("Поблизости нет фото Wikimedia", "No Wikimedia photos nearby")
    val commonsAdded = tr("Добавлено фото из Wikimedia: ", "Photos added from Wikimedia: ")
    val commonsFailed = tr("Не удалось скачать фото", "Could not download the photos")
    val importCommonsPhotos: (Waypoint) -> Unit = { point ->
        appScope.launch {
            val found =
                withContext(Dispatchers.IO) {
                    runCatching { WikimediaPhotos.findNearby(point.lat, point.lon) }.getOrDefault(emptyList())
                }
            if (found.isEmpty()) {
                ShareFeedback.show(commonsNoPhotos)
            } else {
                val added = mutableListOf<String>()
                val credits = mutableListOf<String>()
                found.take(3).forEachIndexed { index, photo ->
                    val bytes =
                        withContext(Dispatchers.IO) {
                            runCatching { WikimediaPhotos.downloadImage(photo) }.getOrNull()
                        } ?: return@forEachIndexed
                    val name = "commons-${System.currentTimeMillis()}-$index.jpg"
                    val saved =
                        withContext(Dispatchers.IO) {
                            runCatching { PlatformFiles.writeBytes("photos/$name", bytes) }.isSuccess
                        }
                    if (saved) {
                        added += name
                        credits += "${photo.title} — ${photo.author.ifBlank { "Wikimedia Commons" }}, ${photo.license}"
                    }
                }
                if (added.isEmpty()) {
                    ShareFeedback.show(commonsFailed)
                } else {
                    updatePoint(
                        point.copy(
                            photos = point.photos + added,
                            description = (point.description.trim() + "\n" + credits.joinToString("\n")).trim(),
                        ),
                    )
                    ShareFeedback.show(commonsAdded + added.size)
                }
            }
        }
    }
    val importGpx: suspend (String, String) -> GpxImportOutcome = { fileName, xml ->
        val parsed =
            withContext(Dispatchers.Default) {
                GpxImporter.parse(fileName, xml, settings.transportProfile, settings.language)
            }
        if (parsed.outcome.failed || parsed.outcome.empty) {
            parsed.outcome
        } else {
            var savedTracks = 0
            withContext(Dispatchers.Default) {
                parsed.tracks.forEach { track ->
                    if (runCatching { trackStore.save(track) }.isSuccess) savedTracks++
                }
            }
            var savedWaypoints = 0
            if (parsed.waypoints.isNotEmpty()) {
                val next =
                    withContext(Dispatchers.Default) {
                        val importedIds = parsed.waypoints.map { it.id }.toSet()
                        points.filterNot { it.id in importedIds } + parsed.waypoints
                    }
                if (savePoints(next)) {
                    points = next
                    savedWaypoints = parsed.waypoints.size
                }
            }
            summaries = withContext(Dispatchers.Default) { trackStore.list() }
            parsed.outcome.copy(
                tracks = savedTracks,
                waypoints = savedWaypoints,
                empty = savedTracks == 0 && savedWaypoints == 0,
            )
        }
    }

    fun reloadData() {
        dataVersion++
        scope.launch {
            settings = withContext(Dispatchers.Default) { settingsStore.load() }
            points = withContext(Dispatchers.Default) { pointsStore.load() }
            summaries = withContext(Dispatchers.Default) { trackStore.list() }
            UserMaps.refresh()
            ru.azimut.app.core.map.UserXyz
                .refresh()
            shownTrack = null
            backgroundTracks = emptyList()
            following = false
            pendingRecovery = null
        }
    }

    // Files dropped into NavData/import/ and (optionally) anywhere on the phone are
    // picked up once, without blocking the first frame. Keyed by the scan settings:
    // the first pass runs on defaults before settings.json finishes loading.
    LaunchedEffect(settings.autoScan, settings.phoneScan, rescanRequest) {
        if (!settings.autoScan) return@LaunchedEffect

        suspend fun readText(item: ScanItem): String? =
            withContext(Dispatchers.Default) {
                if (item.navKey != null) {
                    AutoScan.readText(item.navKey)
                } else {
                    PlatformFiles.readExternalFile(item.absPath!!)?.decodeToString()
                }
            }

        suspend fun readBytes(item: ScanItem): ByteArray? =
            withContext(Dispatchers.Default) {
                if (item.navKey != null) {
                    AutoScan.readBytes(item.navKey)
                } else {
                    PlatformFiles.readExternalFile(item.absPath!!)
                }
            }

        // Maps/DEM importers work on NavData paths: stage a phone file there first.
        suspend fun stage(item: ScanItem): Boolean =
            withContext(Dispatchers.Default) {
                item.navKey != null || PlatformFiles.copyExternalToNavData(item.absPath!!, "import/${item.name}")
            }
        val items =
            withContext(Dispatchers.Default) {
                buildList {
                    AutoScan.pending().forEach { add(ScanItem(it.name, it.name, null, it.fingerprint)) }
                    if (settings.phoneScan && PlatformFiles.hasScanFolders()) {
                        PhoneScan.pending().forEach { add(ScanItem(it.name, null, it.path, it.fingerprint)) }
                    }
                }
            }
        // No folder picked yet: the settings switch explains it, no startup dialog on every launch.
        if (items.isEmpty()) return@LaunchedEffect
        var tracks = 0
        var waypoints = 0
        val importedTracks = mutableListOf<Track>()
        var maps = 0
        var zones = 0
        val done = mutableListOf<ScanItem>()
        // Waypoints from every imported file are staged and written once at the end: saving the
        // whole collection per file made a 500-file import quadratic and rewrote megabytes each time.
        var pendingPoints: List<Waypoint>? = null

        fun stageWaypoints(
            incoming: List<Waypoint>,
            source: String,
            dedupe: Boolean,
        ) {
            val base = pendingPoints ?: points
            val ids = incoming.map { it.id }.toSet()
            val cleaned = incoming.map { w -> if (w.source.isBlank()) w.copy(source = source) else w }
            pendingPoints = if (dedupe) base.filterNot { it.id in ids } + cleaned else base + cleaned
        }
        val failed = mutableListOf<String>()
        for (file in items) {
            val lower = file.name.lowercase()
            when {
                lower.endsWith(".gpx") ||
                    lower.endsWith(".kml") ||
                    lower.endsWith(".tcx") ||
                    lower.endsWith(".geojson") ||
                    lower.endsWith(".json") -> {
                    val content = readText(file)
                    if (content == null) {
                        failed += file.name
                        continue
                    }
                    // Our own GPX exports land in Download and were re-imported as new
                    // tracks on the next launch. A file we wrote is not external data.
                    if (lower.endsWith(".gpx") &&
                        content.startsWith("<?xml") &&
                        content.contains("creator=\"Azimuth\"", ignoreCase = true)
                    ) {
                        done += file
                        continue
                    }
                    if (TrackImportDetect.isOopt(content)) {
                        val result =
                            withContext(Dispatchers.Default) {
                                ru.azimut.app.core.import.TrackImport
                                    .importOopt(file.name, content)
                            }
                        if (result == ru.azimut.app.core.protected.ProtectedImportResult.OK) {
                            zones++
                            done += file
                        } else {
                            failed += file.name
                        }
                    } else {
                        val parsed =
                            withContext(Dispatchers.Default) {
                                ru.azimut.app.core.import.TrackImport.parse(
                                    file.name,
                                    content,
                                    settings.transportProfile,
                                    settings.language,
                                )
                            }
                        if (parsed.outcome.failed || parsed.outcome.empty) {
                            failed += file.name
                        } else {
                            val savedTracks =
                                withContext(Dispatchers.Default) {
                                    parsed.tracks.mapNotNull { track ->
                                        runCatching {
                                            trackStore.save(track)
                                            track
                                        }.getOrNull()
                                    }
                                }
                            tracks += savedTracks.size
                            importedTracks += savedTracks
                            if (parsed.waypoints.isNotEmpty()) {
                                stageWaypoints(parsed.waypoints, file.name, dedupe = true)
                                waypoints += parsed.waypoints.size
                            }
                            done += file
                        }
                    }
                }
                lower.endsWith(".kmz") -> {
                    val bytes = readBytes(file)
                    val kml =
                        bytes?.let {
                            ru.azimut.app.core.import.ZipKml
                                .extract(it)
                        }
                    val parsed =
                        kml?.let {
                            ru.azimut.app.core.import.TrackImport.parse(
                                file.name.substringBeforeLast('.') + ".kml",
                                it,
                                settings.transportProfile,
                                settings.language,
                            )
                        }
                    if (parsed == null || parsed.outcome.empty || parsed.outcome.failed) {
                        failed += file.name
                    } else {
                        val savedTracks =
                            withContext(Dispatchers.Default) {
                                parsed.tracks.mapNotNull { track ->
                                    runCatching {
                                        trackStore.save(track)
                                        track
                                    }.getOrNull()
                                }
                            }
                        tracks += savedTracks.size
                        importedTracks += savedTracks
                        if (parsed.waypoints.isNotEmpty()) {
                            stageWaypoints(parsed.waypoints, file.name, dedupe = false)
                            waypoints += parsed.waypoints.size
                        }
                        done += file
                    }
                }
                lower.endsWith(".wpt") -> {
                    // OziExplorer: windows-1251 text, so parse from bytes, not the UTF-8 text.
                    val bytes = readBytes(file)
                    val parsed =
                        bytes?.let {
                            withContext(Dispatchers.Default) {
                                ru.azimut.app.core.import.WptReader
                                    .parse(it, file.name)
                            }
                        }
                    if (parsed.isNullOrEmpty()) {
                        failed += file.name
                    } else {
                        stageWaypoints(parsed, file.name, dedupe = true)
                        waypoints += parsed.size
                        done += file
                    }
                }
                lower.endsWith(".osf") -> {
                    // OsmAnd profile export: a zip with favorites.gpx and track files.
                    val bytes = readBytes(file)
                    val parsed =
                        bytes?.let {
                            withContext(Dispatchers.Default) {
                                ru.azimut.app.core.import.OsmandExport
                                    .parse(it, settings.transportProfile, settings.language)
                            }
                        }
                    if (parsed == null || (parsed.tracks.isEmpty() && parsed.waypoints.isEmpty())) {
                        failed += file.name
                    } else {
                        val savedTracks =
                            withContext(Dispatchers.Default) {
                                parsed.tracks.mapNotNull { track ->
                                    runCatching {
                                        trackStore.save(track)
                                        track
                                    }.getOrNull()
                                }
                            }
                        tracks += savedTracks.size
                        importedTracks += savedTracks
                        if (parsed.waypoints.isNotEmpty()) {
                            stageWaypoints(parsed.waypoints, file.name, dedupe = true)
                            waypoints += parsed.waypoints.size
                        }
                        done += file
                    }
                }
                lower.endsWith(".mbtiles") -> {
                    if (!stage(file)) {
                        failed += file.name
                        continue
                    }
                    val imported = withContext(Dispatchers.Default) { AutoScan.importMap(file.name) }
                    if (file.navKey == null) PlatformFiles.delete("import/${file.name}")
                    if (imported) {
                        maps++
                        done += file
                    } else {
                        failed += file.name
                    }
                }
                lower.endsWith(".sqlitedb") || lower.endsWith(".gpkg") -> {
                    if (!stage(file)) {
                        failed += file.name
                        continue
                    }
                    val converted = withContext(Dispatchers.Default) { AutoScan.importTileDb(file.name) }
                    if (file.navKey == null) PlatformFiles.delete("import/${file.name}")
                    if (converted) {
                        maps++
                        done += file
                    } else {
                        failed += file.name
                    }
                }
                lower.endsWith(".hgt") || lower.endsWith(".tif") || lower.endsWith(".tiff") -> {
                    if (!stage(file)) {
                        failed += file.name
                        continue
                    }
                    val result =
                        withContext(Dispatchers.Default) {
                            ru.azimut.app.core.dem.DemImport
                                .moveImported(file.name)
                        }
                    if (result == ru.azimut.app.core.dem.DemImportResult.OK) {
                        done += file
                    } else if (result != ru.azimut.app.core.dem.DemImportResult.DUPLICATE) {
                        failed += file.name
                    } else {
                        done += file
                    }
                }
                else -> failed += file.name
            }
        }
        pendingPoints?.let { next ->
            if (savePoints(next)) {
                points = next
            } else {
                failed += "points.json"
            }
        }
        withContext(Dispatchers.Default) {
            AutoScan.mark(done.mapNotNull { s -> s.navKey?.let { AutoScan.Pending(it, s.fingerprint) } })
            PhoneScan.mark(done.mapNotNull { s -> s.absPath?.let { PhoneScan.Found(s.name, it, s.fingerprint) } })
        }
        if (importedTracks.isNotEmpty() || (waypoints > 0 && !settings.showPois)) {
            // Show what was just imported: an empty map after a successful import reads
            // as "nothing happened" and hides the whole mechanism from the user.
            // Points-only imports must not wipe the saved track selection.
            if (importedTracks.isNotEmpty()) {
                // The journal is built from summaries: refresh them, otherwise freshly
                // imported tracks show on the map but stay absent from Collections.
                summaries = withContext(Dispatchers.Default) { trackStore.list() }
                val nextShown = (backgroundTracks + importedTracks).distinctBy { it.id }.takeLast(12)
                backgroundTracks = nextShown
                updateSettings(
                    settings.copy(
                        shownTrackIds = nextShown.map { it.id }.toSet(),
                        showPois = if (waypoints > 0) true else settings.showPois,
                    ),
                )
            } else {
                updateSettings(settings.copy(showPois = true))
            }
        }
        if (maps > 0) UserMaps.refresh()
        if (done.isNotEmpty()) dataVersion++
        val en = settings.language == "en"
        val summary =
            if (done.isNotEmpty()) {
                if (en) {
                    "Tracks: $tracks, waypoints: $waypoints, maps: $maps, DEM/zones: $zones."
                } else {
                    "Треков: $tracks, точек: $waypoints, карт: $maps, DEM/зон: $zones."
                }
            } else {
                ""
            }
        val problems =
            buildList {
                if (failed.isNotEmpty()) {
                    add((if (en) "Could not import: " else "Не удалось импортировать: ") + failed.joinToString(", "))
                }
            }.joinToString("\n")
        val text =
            listOf(summary, problems)
                .filter { it.isNotBlank() }
                .joinToString("\n")
        if (text.isNotBlank()) startupScanMessage = text
    }

    // Core formatters (units, bearings, track names) read the language from UiLanguage; set it
    // here, not in the auto-scan effect which may return early.
    ru.azimut.app.core.text.UiLanguage.code = settings.language
    CompositionLocalProvider(LocalLang provides settings.language) {
        AzimutTheme(darkTheme = settings.theme != "light") {
            PlatformBackHandler(enabled = screen != Screen.Map) { goBack() }
            Surface(
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    // Navigation lives in the map's right rail menu; non-map screens keep clear of the system bar.
                    Column(
                        Modifier.fillMaxSize().then(
                            if (screen == Screen.Map) Modifier else Modifier.navigationBarsPadding(),
                        ),
                    ) {
                        Box(Modifier.weight(1f)) {
                            when (screen) {
                                Screen.Map ->
                                    MapScreen(
                                        settings = settings,
                                        onSettingsChange = updateSettings,
                                        points = points,
                                        onAddPoint = addPoint,
                                        onDeletePoint = deletePoint,
                                        onOpenJournal = { navigate(Screen.Journal) },
                                        onOpenPlanner = { screen = Screen.RoutePlanner },
                                        onFetchPointPhotos = importCommonsPhotos,
                                        onExternalPick =
                                            RoutePlanDraft.pick?.let { target ->
                                                { point ->
                                                    RoutePlanDraft.set(target, point)
                                                    RoutePlanDraft.pick = null
                                                    screen = Screen.RoutePlanner
                                                }
                                            },
                                        onShowAllTracks = {
                                            scope.launch {
                                                // Never load the whole journal: dozens of long tracks would
                                                // exhaust memory and stall the first frame.
                                                val recent = summaries.take(12)
                                                val all =
                                                    withContext(Dispatchers.IO) {
                                                        recent.mapNotNull { s ->
                                                            runCatching { trackStore.load(s.id) }.getOrNull()
                                                        }
                                                    }
                                                showTracks(all)
                                            }
                                        },
                                        onHideAllTracks = {
                                            shownTrack = null
                                            following = false
                                            showTracks(emptyList())
                                        },
                                        trackSummaries = summaries,
                                        onShowSaved = { summary, follow ->
                                            scope.launch {
                                                val track = withContext(Dispatchers.IO) { trackStore.load(summary.id) }
                                                if (track != null) {
                                                    shownTrack = track
                                                    backgroundTracks = backgroundTracks.filterNot { it.id == track.id }
                                                    following = follow
                                                    followSetup =
                                                        ru.azimut.app.core.routing
                                                            .FollowSetup()
                                                }
                                            }
                                        },
                                        onOpenSettings = { navigate(Screen.Settings) },
                                        onOpenHelp = { navigate(Screen.Help) },
                                        onOpenAbout = { navigate(Screen.About) },
                                        // Tools (import/export, batch import) is useful on the phone too: the pickers are platform ones.
                                        onOpenTools = { navigate(Screen.Tools) },
                                        shownTrack = shownTrack,
                                        backgroundTracks = backgroundTracks,
                                        following = following,
                                        onShowTrack = { track, follow, setup ->
                                            shownTrack = track
                                            backgroundTracks = backgroundTracks.filterNot { track != null && it.id == track.id }
                                            following = follow && track != null
                                            followSetup = setup
                                        },
                                        onSavePlan = { plan ->
                                            // GPX serialization + index rewrite — off the UI thread.
                                            withContext(Dispatchers.IO) {
                                                val result = runCatching { trackStore.save(plan) }
                                                summaries = trackStore.list()
                                                result
                                            }
                                        },
                                        onToggleTrackShown = ::toggleTrackShown,
                                        onToggleTrackId = { id, show ->
                                            if (show) {
                                                appScope.launch {
                                                    val track =
                                                        withContext(Dispatchers.IO) {
                                                            runCatching { trackStore.load(id) }.getOrNull()
                                                        } ?: return@launch
                                                    shownTrack = null
                                                    following = false
                                                    showTracks(backgroundTracks.filterNot { it.id == id } + track)
                                                }
                                            } else {
                                                if (shownTrack?.id == id) {
                                                    shownTrack = null
                                                    following = false
                                                }
                                                showTracks(backgroundTracks.filterNot { it.id == id })
                                            }
                                        },
                                        onClearShownTracks = {
                                            shownTrack = null
                                            following = false
                                            showTracks(emptyList())
                                        },
                                        onSetTrackColor = { id, hex ->
                                            updateSettings(
                                                settings.copy(
                                                    trackColors =
                                                        if (hex.isEmpty()) {
                                                            settings.trackColors - id
                                                        } else {
                                                            settings.trackColors + (id to hex)
                                                        },
                                                ),
                                            )
                                        },
                                        onRenameTrack = ::renameTrack,
                                        onDeleteTrack = ::deleteTrack,
                                        dataVersion = dataVersion,
                                    )

                                Screen.Points ->
                                    PointsScreen(
                                        points = points,
                                        photoQuality = settings.photoQuality,
                                        voiceEnabled = settings.voiceNotes,
                                        onAddPoint = addPoint,
                                        onUpdatePoint = updatePoint,
                                        onDeletePoint = deletePoint,
                                        onAddPoints = { fresh ->
                                            val before = points
                                            persistPoints(before, PointMerge.merge(before, fresh))
                                        },
                                        onSwitchTab = ::switchTab,
                                        onBack = { goBack() },
                                    )

                                Screen.Journal, Screen.Routes ->
                                    JournalScreen(
                                        routesOnly = screen == Screen.Routes,
                                        summaries = summaries,
                                        loadTrack = { id -> trackStore.load(id) },
                                        onShow = { track, follow, setup ->
                                            shownTrack = track
                                            backgroundTracks = backgroundTracks.filterNot { it.id == track.id }
                                            following = follow
                                            followSetup = setup
                                            screen = Screen.Map
                                        },
                                        shownTrackIds =
                                            buildSet {
                                                shownTrack?.let { add(it.id) }
                                                backgroundTracks.forEach { add(it.id) }
                                            },
                                        onToggleShown = { track -> toggleTrackShown(track) },
                                        onShowComparison = { recorded, planned ->
                                            shownTrack = recorded
                                            following = false
                                            // The plan is always a background line: drop both from backgrounds, keep the plan.
                                            backgroundTracks = backgroundTracks
                                                .filterNot { it.id == recorded.id || it.id == planned.id } + planned
                                            screen = Screen.Map
                                        },
                                        onDelete = { id -> deleteTrack(id) },
                                        trash = trash,
                                        onRestore = { id ->
                                            runCatching { trackStore.restore(id) }
                                            summaries = trackStore.list()
                                            trash = trackStore.listTrash()
                                        },
                                        onPurge = { id ->
                                            runCatching { trackStore.purge(id) }
                                            trash = trackStore.listTrash()
                                        },
                                        onPurgeMany = { ids ->
                                            runCatching { trackStore.purgeMany(ids) }
                                            trash = trackStore.listTrash()
                                        },
                                        onSwitchTab = ::switchTab,
                                        onBack = { goBack() },
                                    )

                                Screen.RoutePlanner -> {
                                    val savedMessage = tr("Маршрут сохранён в журнал", "Route saved to the journal")
                                    val saveErrorMessage = tr("Не удалось сохранить маршрут", "Could not save the route")
                                    RoutePlannerScreen(
                                        points = points,
                                        susanin = settings.susaninEnabled,
                                        onPickOnMap = { target ->
                                            RoutePlanDraft.pick = target
                                            screen = Screen.Map
                                        },
                                        onShowOnMap = { track ->
                                            shownTrack = track
                                            following = false
                                            showTracks(listOf(track))
                                            screen = Screen.Map
                                        },
                                        onSave = { plan ->
                                            appScope.launch {
                                                val ok =
                                                    runCatching {
                                                        withContext(Dispatchers.IO) { trackStore.save(plan) }
                                                    }.isSuccess
                                                summaries = trackStore.list()
                                                ShareFeedback.show(if (ok) savedMessage else saveErrorMessage)
                                            }
                                        },
                                        onBack = { goBack() },
                                    )
                                }

                                Screen.Settings ->
                                    SettingsScreen(
                                        settings = settings,
                                        onSettingsChange = updateSettings,
                                        onImportGpx = importGpx,
                                        onOpenAbout = { navigate(Screen.About) },
                                        onOpenHelp = { navigate(Screen.Help) },
                                        onDataRestored = { reloadData() },
                                        onBack = { goBack() },
                                    )

                                Screen.Tools ->
                                    ToolsScreen(
                                        points = points,
                                        summaries = summaries,
                                        profile = settings.transportProfile,
                                        onImportTracks = { imported ->
                                            if (imported.isNotEmpty()) {
                                                scope.launch {
                                                    val saved =
                                                        withContext(Dispatchers.IO) {
                                                            imported.filter { runCatching { trackStore.save(it) }.isSuccess }
                                                        }
                                                    summaries = withContext(Dispatchers.IO) { trackStore.list() }
                                                    if (saved.isNotEmpty()) {
                                                        // Same feedback as the auto-import: show what just arrived.
                                                        val nextShown = (backgroundTracks + saved).distinctBy { it.id }.takeLast(12)
                                                        backgroundTracks = nextShown
                                                        updateSettings(settings.copy(shownTrackIds = nextShown.map { it.id }.toSet()))
                                                        dataVersion++
                                                    }
                                                }
                                            }
                                        },
                                        onImportPoints = { imported ->
                                            if (imported.isNotEmpty()) {
                                                scope.launch {
                                                    val fresh =
                                                        imported.map { point ->
                                                            if (point.source.isBlank()) point.copy(source = "import") else point
                                                        }
                                                    val before = points
                                                    persistPoints(before, PointMerge.merge(before, fresh))
                                                }
                                            }
                                        },
                                        // Parsing the GPX happens in this coroutine: keep it off the UI thread.
                                        onLoadTrack = { id -> withContext(Dispatchers.IO) { trackStore.load(id) } },
                                        onBack = { goBack() },
                                    )

                                Screen.Help -> HelpScreen(onBack = { goBack() })

                                Screen.About -> AboutScreen(onBack = { goBack() })
                            }
                        }
                    }
                    // Clipboard confirmation for the desktop share action; nothing is visible
                    // on the map otherwise.
                    ru.azimut.app.ui.components.ShareNotice(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                    )
                    PlanPickHint(
                        pick = RoutePlanDraft.pick,
                        onCancel = {
                            RoutePlanDraft.pick = null
                            screen = Screen.RoutePlanner
                        },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 96.dp),
                    )
                }
            }

            AppStateDialogs(
                trackDeleteError = trackDeleteError,
                onDismissTrackDeleteError = { trackDeleteError = null },
                pointsSaveError = pointsSaveError,
                startupScanMessage = startupScanMessage,
                pendingRecovery = pendingRecovery,
                onDismissPointsError = { pointsSaveError = null },
                onDismissStartupScan = { startupScanMessage = null },
                onDismissRecovery = { pendingRecovery = null },
                onResumeRecovery = { track ->
                    if (TrackRecorder.restore(track)) {
                        PlatformLocation.start()
                        pendingRecovery = null
                        screen = Screen.Map
                    }
                },
                onSaveRecovery = { track ->
                    // GPX serialization + index rewrite — off the UI thread.
                    appScope.launch(Dispatchers.IO) {
                        val ok = runCatching { trackStore.save(track) }.isSuccess
                        if (ok) {
                            trackStore.clearAutosave()
                            summaries = trackStore.list()
                            pendingRecovery = null
                        }
                    }
                },
                onDeleteRecovery = {
                    trackStore.clearAutosave()
                    // Also drop the recorder state: otherwise its pending flush re-creates the file.
                    if (!TrackRecorder.state.value.recording) TrackRecorder.clear()
                    pendingRecovery = null
                },
            )
        }
    }
}
