package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.location.RecordingControl
import ru.azimut.app.core.location.TrackRecorder
import ru.azimut.app.core.platform.AppCommands
import ru.azimut.app.core.map.MapStyles
import ru.azimut.app.core.map.UserMaps
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.model.TransportProfile
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.bearingDegrees
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.platform.PlatformInfo
import ru.azimut.app.core.platform.PlatformLocation
import ru.azimut.app.core.fuel.FuelRangeResult
import ru.azimut.app.core.fuel.fuelRange
import ru.azimut.app.core.gpx.Gpx
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.platform.PlatformAlert
import ru.azimut.app.core.routing.FollowProgress
import ru.azimut.app.core.routing.RouteEngine
import ru.azimut.app.core.routing.RouteFollower
import ru.azimut.app.core.routing.toPlannedTrack
import ru.azimut.app.core.routing.trackSections
import ru.azimut.app.core.astro.SolarPosition
import ru.azimut.app.core.astro.TerrainSunTimes
import ru.azimut.app.core.astro.TimeUtil
import ru.azimut.app.core.dem.DemIndex
import ru.azimut.app.core.dem.DataNeed
import ru.azimut.app.core.dem.DemShade
import ru.azimut.app.core.dem.HillshadeTile
import ru.azimut.app.ui.components.gpxFileName
import ru.azimut.app.ui.components.rememberGpxSaver
import ru.azimut.app.core.routing.RouteData
import ru.azimut.app.core.routing.RouteError
import ru.azimut.app.core.routing.RouteRequest
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.core.routing.SegmentDownloader
import ru.azimut.app.ui.components.BG_TRACK_HEX_COLORS
import ru.azimut.app.ui.components.PlatformBackHandler
import ru.azimut.app.ui.map.MapCamera
import ru.azimut.app.ui.map.PlatformMap
import ru.azimut.app.ui.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun MapScreen(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    points: List<Waypoint>,
    onAddPoint: (Waypoint) -> Unit,
    onDeletePoint: (Waypoint) -> Unit = {},
    onOpenJournal: () -> Unit,
    /** Downloads Wikimedia Commons photos for a saved point (stored locally afterwards). */
    onFetchPointPhotos: (Waypoint) -> Unit = {},
    /** Show/hide every saved track at once from the map menu. */
    onShowAllTracks: () -> Unit = {},
    onHideAllTracks: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit,
    /** Desktop-only В«РРЅСЃС‚СЂСѓРјРµРЅС‚С‹В» entry; null keeps the row out of the menu (Android). */
    onOpenTools: (() -> Unit)? = null,
    /** Bumped by the app when NavData content changes; reloads DEM cache and OOPT layer. */
    dataVersion: Int = 0,
    /** Saved track/plan shown on the map (from the journal or a built route). */
    shownTrack: Track?,
    /** Extra saved tracks drawn as thin background lines (journal eye toggle). */
    backgroundTracks: List<Track> = emptyList(),
    following: Boolean,
    /** Pre-start choices from the В«Р’РµРґРµРЅРёРµ РїРѕ С‚СЂРµРєСѓВ» screen (reversed/loop/threshold/auto-target). */
    followSetup: ru.azimut.app.core.routing.FollowSetup =
        ru.azimut.app.core.routing
            .FollowSetup(),
    onShowTrack: (track: Track?, follow: Boolean, setup: ru.azimut.app.core.routing.FollowSetup) -> Unit,
    onSavePlan: suspend (Track) -> Result<Unit>,
    /** Journal eye toggle from the map context menu: show a hidden track or hide a shown one. */
    onToggleTrackShown: (Track) -> Unit = {},
    /** Track picker sheet: show/hide a saved track by id, and set its line colour. */
    onToggleTrackId: (String, Boolean) -> Unit = { _, _ -> },
    onSetTrackColor: (String, String) -> Unit = { _, _ -> },
    /** Turns every drawn track off (sheet button В«РџРѕРіР°СЃРёС‚СЊ РІСЃРµВ»). */
    onClearShownTracks: () -> Unit = {},
    onRenameTrack: (Track, String) -> Unit = { _, _ -> },
    onDeleteTrack: (String) -> Unit = {},
    /** Journal contents for the route window's В«Tracks & plansВ» tab. */
    trackSummaries: List<ru.azimut.app.core.model.TrackSummary> = emptyList(),
) {
    val recorder by TrackRecorder.state.collectAsState()
    val locateRequest by AppCommands.locate.collectAsState()
    val current = recorder.lastFix
    val currentGeo = current?.let { GeoPoint(it.lat, it.lon, it.altitude) }

    // Two orientation modes: course-up while moving and north-up.
    val orientation = if (settings.orientationMode == "course") "course" else "north"
    val moving = current?.bearing != null && (current.speed ?: 0f) >= MIN_COURSE_SPEED_MPS
    var lastCourse by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(current) { if (moving) lastCourse = current?.bearing }
    val course = if (moving) current?.bearing else null
    val mapBearing =
        (if (orientation == "course") (course ?: lastCourse ?: 0f) else 0f)
            .roundToInt()
            .toFloat()
    // Actual camera bearing reported by the map; null on platforms without manual rotation.
    var cameraBearing by remember { mutableStateOf<Float?>(null) }
    var orientationReset by remember { mutableStateOf(0) }
    var poiVersion by remember { mutableStateOf(0) }
    val visiblePoints =
        remember(points, settings.showPois, settings.poiTypes, poiVersion) {
            if (!settings.showPois) {
                emptyList()
            } else {
                points.filter { it.poiType in settings.poiTypes } +
                    ru.azimut.app.core.poi.PoiCache
                        .asWaypoints()
                        .filter { it.poiType in settings.poiTypes }
            }
        }
    val poiTypeCounts = remember(points) { points.groupingBy { it.poiType }.eachCount() }

    var showMenu by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(false) }
    var showPoiTypes by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<GeoPoint?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val saveFailedMessage =
        tr(
            "Не удалось сохранить трек. Точки остались в файле автосохранения.",
            "Could not save the track. Points are kept in the autosave file.",
        )
    val trackSavedPrefix = tr("Трек сохранён: ", "Track saved: ")
    val emptyTrackMessage = tr("Трек пустой — сохранять нечего.", "Track is empty — nothing to save.")
    LaunchedEffect(Unit) { TrackRecorder.saveFailed.collect { message = saveFailedMessage } }
    LaunchedEffect(Unit) { TrackRecorder.emptyStop.collect { message = emptyTrackMessage } }
    LaunchedEffect(Unit) {
        TrackRecorder.saved.collect { track ->
            message = trackSavedPrefix + track.name
            onShowTrack(
                track,
                false,
                ru.azimut.app.core.routing
                    .FollowSetup(),
            )
        }
    }
    var showExit by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var selectedWaypoint by remember { mutableStateOf<Waypoint?>(null) }
    var showStartRecording by remember { mutableStateOf(false) }
    // Journal track finished recently вЂ” ask "continue or new?" before the preset dialog.
    var continueCandidate by remember { mutableStateOf<Track?>(null) }
    val trackStore =
        remember {
            ru.azimut.app.core.storage
                .TrackStore()
        }
    var recElapsedSec by remember { mutableStateOf(0L) }
    LaunchedEffect(recorder.recording, recorder.startedAt) {
        while (recorder.recording) {
            val startedAt = recorder.startedAt
            recElapsedSec =
                if (startedAt > 0) {
                    (
                        (
                            kotlin.time.Clock.System
                                .now()
                                .toEpochMilliseconds() - startedAt
                        ) / 1000
                    ).coerceAtLeast(0)
                } else {
                    0L
                }
            delay(1_000)
        }
    }
    var showStopRecording by remember { mutableStateOf(false) }
    var gotoTarget by remember { mutableStateOf<GeoPoint?>(null) }
    var gotoKey by remember { mutableStateOf(0) }
    var routeFrom by remember { mutableStateOf<GeoPoint?>(null) }
    var routeTo by remember { mutableStateOf<GeoPoint?>(null) }
    var routeVia by remember { mutableStateOf(emptyList<GeoPoint>()) }
    var pendingPlanPoint by remember { mutableStateOf<GeoPoint?>(null) }
    // Finish already chosen, start not: the next map tap answers "is this the start?".
    var pendingStartPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var planSheetOpen by remember { mutableStateOf(false) }
    // Bumped on every new build and on clear: a stale response must not overwrite the new state.
    var routeGeneration by remember { mutableStateOf(0) }
    var planNameFor by remember { mutableStateOf<RouteResult?>(null) }
    var corridorRequest by remember { mutableStateOf<Pair<String, List<GeoPoint>>?>(null) }
    var routeProfile by remember { mutableStateOf(settings.transportProfile) }
    var routeAvoidTrails by remember { mutableStateOf(settings.avoidTrails) }
    var routeResult by remember { mutableStateOf<RouteResult?>(null) }
    var routeBusy by remember { mutableStateOf(false) }
    var segmentsProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var fuelResult by remember { mutableStateOf<FuelRangeResult?>(null) }
    val segmentsSavedMessage = tr("Данные для роутинга загружены.", "Routing data downloaded.")
    val segmentsFailedPrefix = tr("Не удалось скачать: ", "Could not download: ")
    var trailWarning by remember { mutableStateOf<RouteResult?>(null) }
    var pickTarget by remember { mutableStateOf<RouteTarget?>(null) }
    var showTrackPicker by remember { mutableStateOf(false) }
    var areaDataDialog by remember { mutableStateOf(false) }
    var showButtonsDialog by remember { mutableStateOf(false) }
    var layoutEdit by remember { mutableStateOf(false) }
    // Live offsets of a group while its grip is dragged: the whole cluster follows the handle and
    // settings are written once, on release.
    val liveGroupOffsets = remember { androidx.compose.runtime.mutableStateMapOf<String, Pair<Float, Float>>() }
    var transientHint by remember { mutableStateOf<String?>(null) }
    var poiFetchTick by remember { mutableStateOf(0) }
    var zonesFetchTick by remember { mutableStateOf(0) }
    var zonesFetchBusy by remember { mutableStateOf(false) }
    var roadSearchTick by remember { mutableStateOf(0) }
    var roadSearchBusy by remember { mutableStateOf(false) }
    var photoFetchTick by remember { mutableStateOf(0) }
    var photoFetchBusy by remember { mutableStateOf(false) }
    var secondaryMenu by remember { mutableStateOf<SecondaryMenu?>(null) }

    // Fuel ramps: recomputed when the route result or the fuel settings change (off = tank/consumption 0).
    val fuelEnabled = settings.fuelTankLiters > 0 && settings.fuelConsumptionL100 > 0
    LaunchedEffect(
        routeResult,
        fuelEnabled,
        settings.fuelTankLiters,
        settings.fuelConsumptionL100,
        settings.fuelReserveLiters,
    ) {
        val res = routeResult
        if (!fuelEnabled || res?.ok != true || res.points.size < 2) {
            fuelResult = null
        } else {
            fuelResult =
                withContext(Dispatchers.Default) {
                    fuelRange(res.points, settings.fuelTankLiters, settings.fuelConsumptionL100, settings.fuelReserveLiters)
                }
        }
    }
    var renamingTrack by remember { mutableStateOf<Track?>(null) }

    // Fuel line for the top route card and the route dialog; hidden entirely when
    // fuel settings are zero/blank вЂ” display must not rely on stale fuelResult alone.
    val fuelText =
        if (!fuelEnabled) {
            null
        } else {
            fuelResult?.let { f ->
                val range = f.rangeKm ?: return@let null
                val route = f.routeKm ?: return@let null
                val fmt: (Double) -> String = { formatDistance(it * 1000.0) }
                val parts = mutableListOf(tr("Бак хватает на ", "The tank covers ") + fmt(range))
                if (f.emptyCut == null) {
                    parts += tr("— маршрут ", "— the route ") + fmt(route) + tr(" помещается", " fits")
                } else {
                    parts += tr("из маршрута ", "of the route ") + fmt(route)
                }
                if (f.reserveCutKm != null) parts += tr("резерв через ", "reserve after ") + fmt(f.reserveCutKm)
                if (f.emptyCutKm != null) parts += tr("сухой бак через ", "dry tank after ") + fmt(f.emptyCutKm)
                parts.joinToString(" · ")
            }
        }
    var renameTrackText by remember { mutableStateOf("") }
    var infoExpanded by rememberSaveable { mutableStateOf(false) }
    var routeCollapsed by rememberSaveable { mutableStateOf(false) }
    var exitArmed by remember { mutableStateOf(false) }
    var bottomPanelHeightPx by remember { mutableStateOf(0) }
    val satellites by PlatformLocation.satellites.collectAsState()
    val routeScope = rememberCoroutineScope()

    // REC button and the "Не записано" card share one entry point: a journal track
    // finished within the continue window gets a continue-or-new question first.
    val preciseLocationRequired =
        tr(
            "Нужен точный доступ к геопозиции: включите «Точное местоположение» в разрешениях приложения.",
            "Precise location is required: enable «Use precise location» in the app permissions.",
        )

    fun startRecordingOrExplain(continueFrom: ru.azimut.app.core.model.Track? = null) {
        if (!RecordingControl.start(settings, continueFrom = continueFrom)) message = preciseLocationRequired
    }

    fun onRecPressed() {
        if (recorder.recording) {
            showStopRecording = true
            return
        }
        routeScope.launch {
            val summary =
                withContext(Dispatchers.IO) {
                    trackStore
                        .list()
                        .filter { it.kind == ru.azimut.app.core.model.KIND_TRACK }
                        .maxByOrNull { it.startedAt }
                }
            val last = summary?.let { s -> withContext(Dispatchers.IO) { trackStore.load(s.id) } }
            val endedAt = last?.points?.lastOrNull()?.timeMillis ?: 0L
            val recent =
                last != null &&
                    endedAt > 0 &&
                    kotlin.time.Clock.System
                        .now()
                        .toEpochMilliseconds() - endedAt < CONTINUE_WINDOW_MS
            if (recent) continueCandidate = last else showStartRecording = true
        }
    }

    // DEM + zone watches: one store and one episode-watcher for the whole screen.
    val demStore =
        remember {
            ru.azimut.app.core.dem
                .DemStore()
        }
    LaunchedEffect(dataVersion) {
        if (dataVersion > 0) {
            demStore.clearCache()
            ru.azimut.app.core.dem.DemShade
                .clearCache()
        }
    }
    val susaninWatch =
        remember {
            ru.azimut.app.core.dem
                .SusaninWatch(demStore)
        }
    // Parsing every zone JSON on the main thread stalls the first frame and every
    // dataVersion bump вЂ” load the polygons on Default and start empty meanwhile.
    var protectedPolygons by remember(settings.showProtected) {
        mutableStateOf<List<ru.azimut.app.core.protected.ProtectedPolygon>>(emptyList())
    }
    var zoneFilesLoaded by remember { mutableStateOf(false) }
    val protectedWatch =
        remember(protectedPolygons, settings.protectedWarnings) {
            ru.azimut.app.core.protected
                .ProtectedWatch(protectedPolygons)
        }
    // Fired once per zone/condition; clears when the condition goes away.
    val langEn = settings.language == "en"
    val zoneNameFallback = if (langEn) "Protected area" else "ООПТ"

    // --- A1 pause / A2 proximity / A3 compass target state ---
    val navTarget = remember { mutableStateOf<Waypoint?>(null) }
    val proximityAlerted = remember { HashSet<String>() }
    val nearPointPrefix = tr("Точка рядом: ", "Waypoint nearby: ")
    val heading by ru.azimut.app.core.platform.PlatformHeading.heading
        .collectAsState()
    DisposableEffect(settings.headingSmoothing) {
        // Compass runs whenever the map is open: the location arrow needs it even
        // when just turning in place, not only during navigation.
        if (ru.azimut.app.core.platform.PlatformHeading.available) {
            ru.azimut.app.core.platform.PlatformHeading
                .start(settings.headingSmoothing)
        } else {
            ru.azimut.app.core.platform.PlatformHeading
                .stop()
        }
        // Leaving the map screen must release the compass sensor too.
        onDispose {
            ru.azimut.app.core.platform.PlatformHeading
                .stop()
        }
    }

    // --- Unified "Загрузить?" funnel: one scanner, one dialog, one downloader ---
    var dataOfferShown by rememberSaveable { mutableStateOf(false) }
    var dataOfferNeeds by remember { mutableStateOf<List<ru.azimut.app.core.dem.DataNeed>?>(null) }
    var localZonesReload by remember { mutableStateOf(0) }
    LaunchedEffect(settings.showProtected, dataVersion, localZonesReload) {
        val polygons =
            if (settings.showProtected) {
                withContext(Dispatchers.Default) {
                    ru.azimut.app.core.protected.ProtectedAreas
                        .allPolygons()
                }
            } else {
                emptyList()
            }
        protectedPolygons = polygons
        zoneFilesLoaded =
            withContext(Dispatchers.Default) {
                ru.azimut.app.core.protected.ProtectedAreas
                    .list()
                    .isNotEmpty()
            }
    }

    fun offerFor(
        lat: Double,
        lon: Double,
    ) {
        val needs =
            ru.azimut.app.core.dem.DataNeeds
                .missing(demStore, lat, lon, zoneFilesLoaded)
        // Only nag about terrain: missing restriction zones alone are not worth a dialog on
        // every launch (they can be fetched from "Данные района" when the user wants them).
        if (ru.azimut.app.core.dem.DataNeed.DEM in needs) dataOfferNeeds = needs
    }
    LaunchedEffect(currentGeo, recorder.recording) {
        val fixNow = currentGeo ?: return@LaunchedEffect
        if (!recorder.recording || dataOfferShown) return@LaunchedEffect
        dataOfferShown = true
        offerFor(fixNow.lat, fixNow.lon)
    }
    // Hillshade switched on without DEM around the fix.
    LaunchedEffect(settings.hillshade, currentGeo) {
        if (settings.hillshade && currentGeo != null && !dataOfferShown) {
            offerFor(currentGeo.lat, currentGeo.lon)
            dataOfferShown = true
        }
    }
    // A track opened on the map in a district without DEM.
    LaunchedEffect(shownTrack?.id) {
        val start = shownTrack?.points?.firstOrNull() ?: return@LaunchedEffect
        if (!dataOfferShown && !demStore.hasTileFor(start.lat, start.lon)) {
            offerFor(start.lat, start.lon)
            dataOfferShown = true
        }
    }
    val offerTitle = tr("Загрузить данные района?", "Fetch district data?")
    val offerText =
        tr(
            "Для этого района нет DEM-рельефа и/или зон запретов из OSM. Загрузить сейчас? " +
                "Нужна сеть один раз; дальше работает офлайн.",
            "This district has no DEM terrain and/or OSM restriction zones yet. Fetch now? " +
                "Network is needed once; everything works offline afterwards.",
        )
    val offerYes = tr("Загрузить", "Fetch")
    val offerNo = tr("Не сейчас", "Not now")
    val offerZonesDone = tr("Зоны OSM загружены: ", "OSM zones loaded: ")
    val offerZonesNone = tr("Зон OSM в районе не найдено.", "No OSM zones in the district.")
    val offerZonesBusy = tr("Сервер OSM перегружен, попробуйте позже.", "The OSM server is busy, try later.")
    val offerZonesFail = tr("Зоны OSM загрузить не удалось.", "Could not fetch OSM zones.")
    val offerDemDone = tr("DEM загружен.", "DEM loaded.")
    val offerDemNoNet = tr("DEM не скачан: нет сети.", "DEM not fetched: no network.")
    val offerDemFail = tr("DEM не скачан. Проверьте сеть и повторите позже.", "DEM not fetched. Check the network and retry later.")
    dataOfferNeeds?.let { needs ->
        val needsText =
            needs.joinToString(", ") {
                if (langEn) it.titleEn else it.titleRu
            }
        AlertDialog(
            onDismissRequest = { dataOfferNeeds = null },
            title = { Text(offerTitle) },
            text = { Text(offerText + " (" + needsText + ")") },
            confirmButton = {
                TextButton(onClick = {
                    val needsToFetch = needs
                    dataOfferNeeds = null
                    val loc = currentGeo ?: return@TextButton
                    routeScope.launch {
                        val report =
                            ru.azimut.app.core.dem.DataFetcher.fetch(
                                needsToFetch,
                                loc.lat,
                                loc.lon,
                                ru.azimut.app.core.dem.DemSources
                                    .byId(settings.demSource)
                                    ?: ru.azimut.app.core.dem.DemSources.builtIn
                                        .first(),
                                settings.demUrlTemplate,
                            )
                        demStore.clearCache()
                        ru.azimut.app.core.dem.DemShade
                            .clearCache()
                        if (ru.azimut.app.core.dem.DataNeed.ZONES in needsToFetch &&
                            (report.zones > 0 || !report.offline && !report.serverBusy && !report.failed)
                        ) {
                            localZonesReload++
                        }
                        message =
                            buildString {
                                if (ru.azimut.app.core.dem.DataNeed.ZONES in needsToFetch) {
                                    append(
                                        when {
                                            report.zones > 0 -> offerZonesDone + report.zones
                                            report.serverBusy -> offerZonesBusy
                                            report.offline -> offerDemNoNet
                                            report.failed -> offerZonesFail
                                            else -> offerZonesNone
                                        },
                                    )
                                }
                                if (ru.azimut.app.core.dem.DataNeed.DEM in needsToFetch) {
                                    if (isNotEmpty()) append("\n")
                                    append(
                                        when {
                                            report.demImported > 0 -> offerDemDone + " (${report.demImported})"
                                            report.offline -> offerDemNoNet
                                            report.failed -> offerDemFail
                                            else -> offerDemDone + " (0)"
                                        },
                                    )
                                }
                            }
                    }
                }) { Text(offerYes) }
            },
            dismissButton = {
                TextButton(onClick = { dataOfferNeeds = null }) { Text(offerNo) }
            },
        )
    }

    // --- A6 sunset azimuth: terrain-corrected when DEM covers the point ---
    val timeZoneNow = kotlinx.datetime.TimeZone.currentSystemDefault()
    val today =
        kotlin.time.Clock.System
            .now()
            .toLocalDateTime(timeZoneNow)
            .date
    // TerrainSunTimes rebuilds the full horizon (hundreds of DEM samples) вЂ” recompute
    // only on ~1 km movement (0.01В° cells) and off the main thread.
    val sunsetCellLat = currentGeo?.lat?.let { kotlin.math.round(it * 100.0) }
    val sunsetCellLon = currentGeo?.lon?.let { kotlin.math.round(it * 100.0) }
    var sunsetAzimuthDeg by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(sunsetCellLat, sunsetCellLon, today, demStore, settings.showSunsetAzimuth) {
        if (!settings.showSunsetAzimuth) {
            sunsetAzimuthDeg = null
            return@LaunchedEffect
        }
        val loc =
            currentGeo ?: run {
                sunsetAzimuthDeg = null
                return@LaunchedEffect
            }
        sunsetAzimuthDeg =
            withContext(Dispatchers.Default) {
                runCatching {
                    val terrain = TerrainSunTimes.forDate(today, loc.lat, loc.lon, timeZoneNow, demStore)
                    val sunset = terrain?.effective?.sunset ?: return@runCatching null
                    val millis = TimeUtil.millis(today, sunset, timeZoneNow) ?: return@runCatching null
                    SolarPosition.at(millis, loc.lat, loc.lon)?.azimuthDeg
                }.getOrNull()
            }
    }

    // --- A4 grade colors for the recorded track (DEM first, GPS altitude fallback) ---
    // O(N) DEM sampling per fix: run on Default, keyed by point count.
    var trackGrades by remember { mutableStateOf<List<Float>?>(null) }
    LaunchedEffect(recorder.points.size, demStore) {
        val pts = recorder.points
        if (pts.size < 2) {
            trackGrades = null
            return@LaunchedEffect
        }
        trackGrades =
            withContext(Dispatchers.Default) {
                runCatching { computeGrades(pts, demStore) }.getOrNull()
            }
    }

    // Grade colors for the track opened from the journal (same palette as the chart).
    var shownTrackGrades by remember { mutableStateOf<List<Float>?>(null) }
    LaunchedEffect(shownTrack?.id, demStore) {
        val t = shownTrack
        shownTrackGrades =
            if (t == null || t.points.size < 2) {
                null
            } else {
                withContext(Dispatchers.Default) {
                    runCatching { computeGrades(t.points, demStore) }.getOrNull()
                }
            }
    }

    val noDemForGradesMessage =
        tr(
            "Нет DEM для района этого трека — уклоны не раскрашены. Скачайте данные района.",
            "No DEM for this track area — grade colours are unavailable. Download the area data.",
        )
    val avoidTrailsMessage = tr("Строю вариант без троп…", "Building a no-trail option…")
    val areaDataUpToDateMessage =
        tr("DEM и зоны запретов для этого района уже загружены.", "DEM and restriction zones for this district are already downloaded.")
    // A track outside the imported DEM cannot be grade-coloured; say so instead of showing a
    // plain line that looks like the feature is broken.
    LaunchedEffect(shownTrack?.id) {
        val track = shownTrack ?: return@LaunchedEffect
        val first = track.points.firstOrNull() ?: return@LaunchedEffect
        if (track.points.size >= 2 && !demStore.hasTileFor(first.lat, first.lon)) {
            message = noDemForGradesMessage
        }
    }
    LaunchedEffect(current, settings.susaninEnabled, settings.protectedWarnings) {
        val fixNow = current
        if (fixNow == null) return@LaunchedEffect
        val course = fixNow.bearing?.toDouble()?.takeIf { (fixNow.speed ?: 0f) >= MIN_COURSE_SPEED_MPS }
        if (settings.susaninEnabled && recorder.recording) {
            val warning =
                susaninWatch.check(
                    fixNow.lat,
                    fixNow.lon,
                    kotlinx.datetime.TimeZone.currentSystemDefault(),
                    movingCourseDeg = course,
                )
            if (warning != null) message = if (langEn) warning.messageEn else warning.messageRu
        }
        if (settings.protectedWarnings && recorder.recording && protectedPolygons.isNotEmpty()) {
            val zone = protectedWatch.onPosition(fixNow.lat, fixNow.lon)
            if (zone != null) {
                val name = zone.polygon.name.ifBlank { zoneNameFallback }
                val access = zone.polygon.access
                message =
                    if (access.isNotBlank()) {
                        if (langEn) {
                            "You entered zone $name (access=$access)"
                        } else {
                            "Вы въехали в зону $name (access=$access)"
                        }
                    } else {
                        if (langEn) {
                            "You entered zone $name"
                        } else {
                            "Вы въехали в зону $name"
                        }
                    }
            }
        }
        // A2: waypoint proximity alarm (once per waypoint until we move away again).
        if (settings.proximityAlerts) {
            val pos = GeoPoint(fixNow.lat, fixNow.lon)
            val target = navTarget.value
            if (target != null && distanceMeters(pos, GeoPoint(target.lat, target.lon)) < 15.0) {
                navTarget.value = null
            }
            var nearest: Waypoint? = null
            var nearestDist = Double.MAX_VALUE
            for (waypoint in points) {
                val d = distanceMeters(pos, GeoPoint(waypoint.lat, waypoint.lon))
                if (d < nearestDist) {
                    nearestDist = d
                    nearest = waypoint
                }
            }
            if (nearest != null && nearestDist < 200.0) {
                if (proximityAlerted.add(nearest.id)) {
                    message = nearPointPrefix + nearest.name + " · " + formatDistance(nearestDist)
                    PlatformAlert.offRoute()
                }
            } else if (nearest != null && nearestDist > 400.0) {
                proximityAlerted.clear()
            }
        }
    }

    LaunchedEffect(transientHint) {
        if (transientHint != null) {
            delay(2_500)
            transientHint = null
        }
    }

    val explorerMessagePrefix = tr("Дорог нет — построен экспериментальный прямой маршрут, ", "No roads — an experimental straight route is built, ")
    val explorerMessageSuffix = tr("км. Он помечен как «Сусанин»: проверьте проходимость сами.", "km. It is marked as Explorer: check passability yourself.")
    val explorerSteeperMessage = tr("Прямой путь перекрыт: уклон до ", "The straight line is blocked by a slope up to ")
    val explorerBlockedMessage = tr("Прямой путь не проверен: нет DEM для этого района.", "The straight line is unchecked: no DEM for this area.")
    val explorerShortMessage =
        tr(
            "Точки слишком близко (меньше 25 м): прямой путь не нужен.",
            "The points are less than 25 m apart: no straight path is needed.",
        )

    val routeNoSegmentsMessage =
        tr(
            "Нет данных BRouter для этого района — маршрут не построен. Загрузите сегменты в Настройках.",
            "No BRouter data for this area — the route was not built. Download segments in Settings.",
        )
    val routeNotFoundMessage = tr("Маршрут не найден: дорог между точками нет.", "No route: there is no road between the points.")
    val routeFailedMessage = tr("Не удалось построить маршрут.", "Could not build the route.")

    fun buildRoute(
        from: GeoPoint,
        to: GeoPoint,
    ) {
        val profile = TransportProfile.byId(routeProfile)
        routeBusy = true
        routeResult = null
        routeCollapsed = false
        val generation = ++routeGeneration
        routeScope.launch {
            val result =
                RouteEngine.route(
                    RouteRequest(
                        from,
                        to,
                        profile,
                        routeVia,
                        avoidTrails = routeAvoidTrails,
                        susanin = settings.susaninEnabled,
                    ),
                )
            if (generation != routeGeneration) return@launch
            routeResult = result
            routeBusy = false
            if (result.ok) {
                planSheetOpen = false
                pickTarget = null
            } else if (!settings.susaninEnabled || result.error == ru.azimut.app.core.routing.RouteError.NO_SEGMENTS) {
                message =
                    when (result.error) {
                        ru.azimut.app.core.routing.RouteError.NO_SEGMENTS -> routeNoSegmentsMessage
                        ru.azimut.app.core.routing.RouteError.NO_ROUTE -> routeNotFoundMessage
                        else -> routeFailedMessage
                    }
            } else if (settings.susaninEnabled) {
                // Explorer mode: BRouter found no way at all, so offer the straight corridor when
                // the DEM shows nothing impassable between the two points.
                val explorer =
                    ru.azimut.app.core.routing.SusaninRoute
                        .build(listOf(from) + routeVia + listOf(to), demStore)
                val explorerRoute = explorer.route
                if (explorerRoute != null) {
                    // The corridor is a route, not a background track: the route card offers
                    // «Очистить» and «Сохранить», and nothing is persisted in shownTrackIds.
                    routeResult = explorerRoute
                    pickTarget = null
                    planSheetOpen = false
                    routeCollapsed = false
                    message =
                        explorerMessagePrefix +
                        "%.1f ".format(explorer.lengthMeters / 1000.0) +
                        explorerMessageSuffix
                } else {
                    message =
                        when (explorer.obstacle) {
                            ru.azimut.app.core.routing.SusaninRoute.Obstacle.STEEPER ->
                                explorerSteeperMessage + "%.0f%%".format(explorer.maxGradePercent)
                            ru.azimut.app.core.routing.SusaninRoute.Obstacle.TOO_SHORT -> explorerShortMessage
                            else -> explorerBlockedMessage
                        }
                }
            }
            // Shown once per built route, not on every redraw.
            if (result.ok && (result.trailCount > 0 || result.restrictedMeters > 0)) trailWarning = result
        }
    }

    // Follow Track: progress along the shown line, alarm once when leaving it (repeated each minute).
    val follower =
        remember(shownTrack, followSetup) {
            shownTrack?.let { track ->
                var line = track.points.map { GeoPoint(it.lat, it.lon) }
                if (followSetup.reversed) line = line.reversed()
                RouteFollower(line, followSetup.offRouteMeters, autoStart = followSetup.autoTarget)
            }
        }
    var followProgress by remember(shownTrack) { mutableStateOf<FollowProgress?>(null) }
    var offRoute by remember(shownTrack) { mutableStateOf(false) }
    var lastAlarmAt by remember(shownTrack) { mutableStateOf(0L) }
    val finishedMessage = tr("Финиш маршрута!", "Route finished!")
    LaunchedEffect(current, following, follower) {
        val position = currentGeo
        if (!following || follower == null || position == null) {
            followProgress = null
            offRoute = false
            return@LaunchedEffect
        }
        val progress = follower.update(position) ?: return@LaunchedEffect
        followProgress = progress
        val now = Clock.System.now().toEpochMilliseconds()
        if (follower.offRoute && (!offRoute || now - lastAlarmAt > 60_000)) {
            PlatformAlert.offRoute()
            lastAlarmAt = now
        }
        offRoute = follower.offRoute
        if (progress.finished) {
            message = finishedMessage
            onShowTrack(shownTrack, false, followSetup)
        }
    }

    val saveGpxErrorMessage = tr("Не удалось сохранить GPX.", "Could not save GPX.")
    val gpxSavedPrefix = tr("GPX сохранён: ", "GPX saved: ")
    val saveGpx =
        rememberGpxSaver(
            onSaved = { message = gpxSavedPrefix + it },
            onError = { message = saveGpxErrorMessage },
        )
    val planSavedMessage = tr("Маршрут сохранён в журнал.", "Route saved to the journal.")
    val planSaveErrorMessage = tr("Не удалось сохранить маршрут: ", "Could not save the route: ")
    val planNamePrefix = tr("Маршрут", "Route")

    fun defaultPlanName(): String = planNamePrefix + " " + shortDateTime(Clock.System.now().toEpochMilliseconds())

    fun planOf(
        result: RouteResult,
        name: String,
    ): Track {
        val now = Clock.System.now().toEpochMilliseconds()
        val track = result.toPlannedTrack("plan-$now", name.ifBlank { defaultPlanName() }, routeProfile, now)
        // Default "Маршрут 13.11 01:20" tells nothing; plans get "Маршрут dd.MM · длина".
        val isDefault = name.isBlank() || name.startsWith(planNamePrefix)
        return if (isDefault) {
            val dt =
                kotlin.time.Instant
                    .fromEpochMilliseconds(now)
                    .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
            val two: (Int) -> String = { it.toString().padStart(2, '0') }
            track.copy(
                name =
                    "$planNamePrefix ${two(dt.day)}.${two(dt.monthNumber)} · " +
                        "%.1f км".format(track.distanceMeters / 1000),
            )
        } else {
            track
        }
    }

    fun clearRoute() {
        routeGeneration++
        routeBusy = false
        routeFrom = null
        routeTo = null
        routeVia = emptyList()
        routeResult = null
        trailWarning = null
        pickTarget = null
    }
    val hasRoute = routeFrom != null || routeTo != null || routeVia.isNotEmpty() || routeResult != null

    // Background tracks split at recording gaps, with their ids, so the colour list stays aligned.
    val backgroundDraws =
        remember(backgroundTracks) {
            backgroundTracks.mapNotNull { track ->
                val segments =
                    ru.azimut.app.core.model
                        .splitSegments(track.points)
                        .filter { it.size >= 2 }
                        .map { seg -> seg.map { GeoPoint(it.lat, it.lon) } }
                if (segments.isEmpty()) null else track.id to segments
            }
        }

    val shownRoutePoints =
        remember(shownTrack) {
            shownTrack?.points?.map { GeoPoint(it.lat, it.lon) }.orEmpty()
        }

    /** Recording gaps of the shown track: a bridge between these must not be drawn solid. */
    val shownTrackGaps =
        remember(shownTrack) {
            shownTrack
                ?.points
                ?.mapIndexedNotNull { i, p ->
                    if (i > 0 && p.segStart) shownRoutePoints[i - 1] to shownRoutePoints[i] else null
                }.orEmpty()
        }
    // Frame a track opened from the journal: without this the camera stays where it was and
    // the track can be a barely visible line on another part of the map.
    var fitKey by remember { mutableStateOf(0) }
    LaunchedEffect(shownTrack?.id) {
        if (shownTrack != null) fitKey++
    }
    val fitBounds =
        remember(shownRoutePoints) {
            if (shownRoutePoints.isEmpty()) return@remember null
            var minLat = shownRoutePoints[0].lat
            var maxLat = minLat
            var minLon = shownRoutePoints[0].lon
            var maxLon = minLon
            for (p in shownRoutePoints) {
                minLat = minOf(minLat, p.lat)
                maxLat = maxOf(maxLat, p.lat)
                minLon = minOf(minLon, p.lon)
                maxLon = maxOf(maxLon, p.lon)
            }
            // A zero-area box (a track standing still) would make MapLibre zoom to maximum.
            if (maxLat - minLat < 1e-5 && maxLon - minLon < 1e-5) {
                null
            } else {
                GeoPoint(minLat, minLon) to GeoPoint(maxLat, maxLon)
            }
        }
    val shownRouteSections =
        remember(shownTrack) {
            shownTrack?.let { track -> trackSections(track.points) }.orEmpty()
        }

    val noFixMessage = tr("Нет GPS-фикса. Дождитесь определения координат.", "No GPS fix yet.")
    val nextPointHint = tr("Выберите следующую точку", "Pick the next point")
    val viaWaitingHint = tr("Точка добавлена. Укажите финиш — «Сюда».", "Point added. Pick the finish — «To here».")
    val baseSavedMessage = tr("Точка «база» сохранена.", "Base point saved.")
    val waypointName = tr("Точка", "Waypoint")
    val waypointSavedMessage = tr("Точка сохранена.", "Waypoint saved.")

    // Offered right in the route dialog when the router has no segment data for the area.
    fun downloadRoutingData() {
        val from = routeFrom ?: currentGeo
        val to = routeTo
        if (from == null || to == null) {
            message = noFixMessage
            return
        }
        val missing = RouteData.missingSegments(listOf(from) + routeVia + listOf(to))
        if (missing.isEmpty() || segmentsProgress != null) return
        segmentsProgress = 0 to missing.size
        routeScope.launch {
            val failed =
                SegmentDownloader.download(missing) { done, total ->
                    segmentsProgress = done to total
                }
            segmentsProgress = null
            message =
                if (failed.isEmpty()) {
                    segmentsSavedMessage
                } else {
                    segmentsFailedPrefix + failed.joinToString(", ")
                }
            if (failed.isEmpty()) buildRoute(from, to)
        }
    }

    val exitHint = tr("Нажмите «Назад» ещё раз для выхода", "Press Back again to exit")
    LaunchedEffect(exitArmed) {
        if (exitArmed) {
            delay(2000)
            exitArmed = false
            if (message == exitHint) message = null
        }
    }
    PlatformBackHandler(enabled = !exitArmed) {
        when {
            pickTarget != null -> pickTarget = null
            secondaryMenu != null -> secondaryMenu = null
            showMenu -> showMenu = false
            showLayers -> showLayers = false
            infoExpanded -> infoExpanded = false
            else -> {
                exitArmed = true
                message = exitHint
            }
        }
    }
    // Dialogs get their own В«BackВ». Declared after the handler above, they win while open;
    // without them the map would arm the exit confirmation instead of closing the dialog.
    PlatformBackHandler(enabled = dataOfferNeeds != null) { dataOfferNeeds = null }
    PlatformBackHandler(enabled = renamingTrack != null) { renamingTrack = null }
    PlatformBackHandler(enabled = showPoiTypes) { showPoiTypes = false }
    PlatformBackHandler(enabled = showExit) { showExit = false }
    PlatformBackHandler(enabled = trailWarning != null) { trailWarning = null }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val compact = maxHeight < 600.dp
        val panelMaxHeight = maxHeight * 0.6f
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val controlSize = if (compact) 44.dp else 48.dp
        val controlSpacing = if (compact) 6.dp else 8.dp
        val recordSize = if (compact) 52.dp else 62.dp
        val density = LocalDensity.current
        LaunchedEffect(maxHeight) {
            if (maxHeight < 420.dp) infoExpanded = false
        }
        // Viewport reported by the map: drives the "back to location" button and the
        // saved last position restored on the next launch (mobile).
        var camera by remember { mutableStateOf<MapCamera?>(null) }
        var recenter by remember { mutableStateOf(0) }
        var handledLocate by remember { mutableStateOf(0L) }
        LaunchedEffect(locateRequest, currentGeo) {
            if (locateRequest > handledLocate && currentGeo != null) {
                handledLocate = locateRequest
                recenter++
            }
        }
        var areaDownload by remember { mutableStateOf(0) }
        var corridorKey by remember { mutableStateOf(0) }
        var corridorBounds by remember { mutableStateOf<Pair<GeoPoint, GeoPoint>?>(null) }
        var corridorMaxZoom by remember { mutableStateOf(15) }
        var corridorProgress by remember { mutableStateOf<Pair<Long, Long>?>(null) }
        val corridorDoneMessage = tr("Карты вдоль маршрута сохранены.", "Route maps saved.")
        val corridorFailedMessage =
            tr(
                "Не удалось скачать карты маршрута (возможно, слишком большая область).",
                "Could not download route maps (the area may be too large).",
            )
        // Mobile В«РљР°СЂС‚С‹ РІРґРѕР»СЊ РјР°СЂС€СЂСѓС‚Р°В»: bbox of the track with ~2 km padding, zoom cap
        // scales with the area so a long route does not request tens of thousands of tiles.
        val corridorShortMessage = tr("Маршрут слишком короткий.", "The route is too short.")
        val roadFoundPrefix = tr("Ближайшая дорога: ", "Nearest road: ")
        val roadUnnamed = tr("без названия", "unnamed")
        val roadNoNetMessage = tr("Нет сети — поиск дороги недоступен.", "No network — road search unavailable.")
        val roadNotFoundMessage = tr("Дорога в радиусе 2 км не найдена.", "No road within 2 km.")
        val noTrackForCorridorMessage =
            tr(
                "Нет трека или маршрута: постройте маршрут или откройте трек.",
                "No track or route: build a route or open a track first.",
            )

        val photosNoneMessage = tr("Фото поблизости не найдено.", "No photos found nearby.")
        val photosAddedPrefix = tr("Добавлено фото: ", "Photos added: ")

        fun requestCorridor(track: Track) {
            val pts = track.points
            if (pts.size < 2) {
                message = corridorShortMessage
                return
            }
            val minLat = pts.minOf { it.lat }
            val maxLat = pts.maxOf { it.lat }
            val minLon = pts.minOf { it.lon }
            val maxLon = pts.maxOf { it.lon }
            val pad = 0.02
            val span = maxOf(maxLat - minLat + 2 * pad, maxLon - minLon + 2 * pad)
            corridorMaxZoom =
                when {
                    span > 2.0 -> 12
                    span > 1.0 -> 13
                    span > 0.4 -> 14
                    else -> 15
                }
            corridorBounds = GeoPoint(minLat - pad, minLon - pad) to GeoPoint(maxLat + pad, maxLon + pad)
            corridorKey++
        }
        // --- Hillshade tiles around the viewport centre (A4 companion / DEM shading) ---
        val c0 = camera
        val hillshadeKey =
            if (settings.hillshade && c0 != null && c0.zoom >= 9.0) {
                val c = c0
                // Key on the 1-degree tile names of the same three probe points: full-precision
                // lat/lon would rebuild the shaded tiles on every camera move.
                buildSet {
                    add(
                        ru.azimut.app.core.dem.DemIndex
                            .tileOf(c.lat, c.lon),
                    )
                    add(
                        ru.azimut.app.core.dem.DemIndex
                            .tileOf(c.lat + 0.35, c.lon - 0.35),
                    )
                    add(
                        ru.azimut.app.core.dem.DemIndex
                            .tileOf(c.lat - 0.35, c.lon + 0.35),
                    )
                }.sorted().joinToString()
            } else {
                null
            }
        // Rendered off the main thread: one tile is a 384x384 Horn pass over the DEM,
        // and doing it synchronously in composition froze the whole UI (white screen
        // on restart, since the setting persists and the render ran at first frame).
        var hillshadeTiles by remember { mutableStateOf(emptyList<HillshadeTile>()) }
        LaunchedEffect(hillshadeKey, settings.hillshadeOpacity) {
            if (hillshadeKey == null) {
                hillshadeTiles = emptyList()
                return@LaunchedEffect
            }
            hillshadeTiles =
                withContext(Dispatchers.Default) {
                    runCatching {
                        buildList {
                            for (part in hillshadeKey.split(",")) {
                                val bounds =
                                    ru.azimut.app.core.dem.DemIndex
                                        .tileBounds(part.trim()) ?: continue
                                DemShade.tileFor(demStore, bounds.first + 0.5, bounds.second + 0.5, opacity = settings.hillshadeOpacity)?.let { add(it) }
                            }
                        }
                    }.getOrDefault(emptyList())
                }
        }
        // Steepness overlay: same 1В° tiles as the hillshade, rendered by SlopeShade and drawn
        // above it. Cached inside SlopeShade, so panning back is instant.
        var slopeTiles by remember { mutableStateOf(emptyList<HillshadeTile>()) }
        LaunchedEffect(hillshadeKey, settings.slopeOverlay) {
            if (!settings.slopeOverlay || hillshadeKey == null) {
                slopeTiles = emptyList()
                return@LaunchedEffect
            }
            slopeTiles =
                withContext(Dispatchers.Default) {
                    runCatching {
                        buildList {
                            for (part in hillshadeKey.split(",")) {
                                val bounds =
                                    ru.azimut.app.core.dem.DemIndex
                                        .tileBounds(part.trim()) ?: continue
                                ru.azimut.app.core.dem.SlopeShade
                                    .tileFor(demStore, bounds.first + 0.5, bounds.second + 0.5)
                                    ?.let { add(it) }
                            }
                        }
                    }.getOrDefault(emptyList())
                }
        }
        val areaDownloadProgressPrefix = tr("Загрузка карт: ", "Downloading maps: ")
        val areaDownloadDoneMessage = tr("Область сохранена для офлайн-просмотра.", "Area saved for offline viewing.")
        val areaDownloadFailedMessage = tr("Не удалось загрузить область.", "Could not download the area.")
        val locationVisible =
            currentGeo != null &&
                camera != null &&
                run {
                    val c = camera!!
                    val metersPerPx = 156543.03392 * cos(c.lat * PI / 180.0) / 2.0.pow(c.zoom)
                    val radiusPx = with(density) { minOf(maxWidth, maxHeight).toPx() } / 2.0
                    distanceMeters(currentGeo!!, GeoPoint(c.lat, c.lon)) < metersPerPx * radiusPx * 0.85
                }
        val latestSettings by rememberUpdatedState(settings)
        val changeSettings by rememberUpdatedState(onSettingsChange)

        var poiBusy by remember { mutableStateOf(false) }

        // POI for the area around the camera: auto alongside the map area download, or
        // explicitly from the menu. The bbox span follows the zoom level.
        val poiOkPrefix = tr("POI загружены: ", "POI downloaded: ")
        val poiEmptyMsg = tr("В этой области POI не найдены.", "No POI found in this area.")
        val poiNoNetMsg = tr("Нет сети или сервис недоступен — POI не загружены.", "No network or service unreachable — POI not downloaded.")
        val poiBusyMsg = tr("Сервис POI занят, попробуйте позже.", "POI service busy, try later.")
        val poiFailedMsg = tr("Не удалось загрузить POI.", "Could not download POI.")
        val zonesOkMessage = tr("Зоны ООПТ загружены: ", "Protected zones downloaded: ")
        val zonesEmptyMessage = tr("В этой области зон ООПТ не найдено.", "No protected zones found here.")
        val zonesNoNetMessage = tr("Нет сети — зоны ООПТ не загружены.", "No network — zones not downloaded.")
        val zonesBusyMessage = tr("Сервис Overpass занят, повторите позже.", "Overpass is busy, try again later.")
        val zonesFailedMessage = tr("Не удалось загрузить зоны ООПТ.", "Could not download protected zones.")

        fun onControlMoved(
            id: String,
            x: Float,
            y: Float,
        ) {
            // latestSettings: the drag callback may outlive the composition that created it.
            val base = latestSettings
            val merged = mergeControlOffset(base.controlOffsets, id, x, y)
            ru.azimut.app.core.log.AppLog.debug(
                "LAYOUT",
                "move $id to ${merged[id]}; stored keys=${merged.keys.sorted()}",
            )
            changeSettings(base.copy(controlOffsets = merged))
        }

        fun downloadPoiHere() {
            if (poiBusy) return
            val cam =
                camera ?: currentGeo?.let {
                    ru.azimut.app.ui.map
                        .MapCamera(it.lat, it.lon, 14.0)
                }
            if (cam == null) {
                message = noFixMessage
                return
            }
            val span =
                when {
                    cam.zoom >= 13 -> 0.05
                    cam.zoom >= 11 -> 0.15
                    cam.zoom >= 9 -> 0.4
                    else -> 0.8
                }
            poiBusy = true
            routeScope.launch {
                val result =
                    withContext(Dispatchers.IO) {
                        ru.azimut.app.core.poi.PoiCache.fetchRegion(
                            cam.lat - span,
                            cam.lon - span,
                            cam.lat + span,
                            cam.lon + span,
                        )
                    }
                poiBusy = false
                poiVersion++
                message =
                    when (result.outcome) {
                        ru.azimut.app.core.poi.PoiCache.Outcome.OK -> poiOkPrefix + result.count
                        ru.azimut.app.core.poi.PoiCache.Outcome.EMPTY -> poiEmptyMsg
                        ru.azimut.app.core.poi.PoiCache.Outcome.NO_NET -> poiNoNetMsg
                        ru.azimut.app.core.poi.PoiCache.Outcome.SERVER_BUSY -> poiBusyMsg
                        ru.azimut.app.core.poi.PoiCache.Outcome.FAILED -> poiFailedMsg
                    }
            }
        }
        LaunchedEffect(areaDownload) {
            if (areaDownload > 0 && latestSettings.poiAutoLoad) downloadPoiHere()
        }
        LaunchedEffect(photoFetchTick) {
            if (photoFetchTick == 0) return@LaunchedEffect
            val center = currentGeo ?: camera?.let { GeoPoint(it.lat, it.lon) }
            if (center == null) {
                message = noFixMessage
                return@LaunchedEffect
            }
            photoFetchBusy = true
            val found =
                withContext(Dispatchers.IO) {
                    runCatching {
                        ru.azimut.app.core.photo.AreaPhotos
                            .fetchAround(center.lat, center.lon)
                    }.getOrDefault(emptyList())
                }
            photoFetchBusy = false
            var added = 0
            found.forEach { photo ->
                onAddPoint(
                    Waypoint(
                        id = "photo-${Clock.System.now().toEpochMilliseconds()}-$added",
                        name = photo.title,
                        description = photo.credit,
                        lat = photo.lat,
                        lon = photo.lon,
                        createdAt = Clock.System.now().toEpochMilliseconds(),
                        category = ru.azimut.app.core.model.PoiTypes.SIGHT,
                        photos = listOf(photo.fileName),
                        source = "Wikimedia Commons",
                    ),
                )
                added++
            }
            message = if (added == 0) photosNoneMessage else photosAddedPrefix + added
        }
        LaunchedEffect(poiFetchTick) {
            if (poiFetchTick > 0) downloadPoiHere()
        }
        LaunchedEffect(roadSearchTick) {
            if (roadSearchTick == 0) return@LaunchedEffect
            val here = currentGeo ?: recorder.points.lastOrNull()?.let { GeoPoint(it.lat, it.lon) }
            if (here == null) {
                message = noFixMessage
                return@LaunchedEffect
            }
            roadSearchBusy = true
            val result =
                withContext(Dispatchers.IO) {
                    ru.azimut.app.core.routing.NearestRoad
                        .find(here.lat, here.lon)
                }
            roadSearchBusy = false
            val target = result.point
            if (result.outcome == ru.azimut.app.core.routing.NearestRoad.Outcome.OK && target != null) {
                routeFrom = here
                routeTo = target
                buildRoute(here, target)
                message =
                    roadFoundPrefix +
                    result.name.ifBlank { roadUnnamed } +
                    " · ${formatDistance(result.distanceMeters)}"
            } else {
                message =
                    if (result.outcome == ru.azimut.app.core.routing.NearestRoad.Outcome.NO_NET) {
                        roadNoNetMessage
                    } else {
                        roadNotFoundMessage
                    }
            }
        }
        LaunchedEffect(zonesFetchTick) {
            if (zonesFetchTick == 0) return@LaunchedEffect
            val center = currentGeo ?: camera?.let { GeoPoint(it.lat, it.lon) } ?: return@LaunchedEffect
            zonesFetchBusy = true
            val result =
                withContext(Dispatchers.IO) {
                    ru.azimut.app.core.protected
                        .OverpassZones
                        .fetchAround(center.lat, center.lon, 0.5)
                }
            zonesFetchBusy = false
            localZonesReload++
            message =
                when (result.outcome) {
                    ru.azimut.app.core.protected.OverpassZones.Outcome.OK -> zonesOkMessage + result.zones
                    ru.azimut.app.core.protected.OverpassZones.Outcome.EMPTY -> zonesEmptyMessage
                    ru.azimut.app.core.protected.OverpassZones.Outcome.NO_NET -> zonesNoNetMessage
                    ru.azimut.app.core.protected.OverpassZones.Outcome.SERVER_BUSY -> zonesBusyMessage
                    ru.azimut.app.core.protected.OverpassZones.Outcome.FAILED -> zonesFailedMessage
                }
        }
        LaunchedEffect(camera) {
            val c = camera ?: return@LaunchedEffect
            if (PlatformInfo.isDesktop) return@LaunchedEffect
            delay(1_000)
            changeSettings(latestSettings.copy(mapCenterLat = c.lat, mapCenterLon = c.lon, mapZoom = c.zoom))
        }
        DisposableEffect(Unit) {
            onDispose {
                if (!PlatformInfo.isDesktop) {
                    camera?.let { c ->
                        changeSettings(latestSettings.copy(mapCenterLat = c.lat, mapCenterLon = c.lon, mapZoom = c.zoom))
                    }
                }
            }
        }
        PlatformMap(
            modifier = Modifier.fillMaxSize(),
            currentLocation = currentGeo,
            trackPoints = recorder.points,
            waypoints = visiblePoints,
            routePoints = routeResult?.takeIf { it.ok }?.points ?: emptyList(),
            routeSections = routeResult?.takeIf { it.ok }?.sections ?: emptyList(),
            shownTrackPoints = if (shownTrack != null) shownRoutePoints else emptyList(),
            shownTrackGaps = if (shownTrack != null) shownTrackGaps else emptyList(),
            shownTrackGrades = shownTrackGrades,
            routeStops =
                if (routeResult != null || planSheetOpen || pickTarget != null) {
                    listOfNotNull(routeFrom) + routeVia + listOfNotNull(routeTo)
                } else {
                    emptyList()
                },
            fuelReserve = fuelResult?.reserveCut,
            fuelEmpty = fuelResult?.emptyCut,
            mapLayer = settings.mapLayer,
            mapStyle = settings.mapStyle,
            baseOpacity = settings.mapOpacity,
            overlayEnabled = settings.overlayEnabled,
            overlayLayer = settings.overlayLayer,
            overlayOpacity = settings.overlayOpacity,
            cacheOnly = settings.cacheOnly,
            showPois = settings.showPois,
            mapBearing = mapBearing,
            orientationResetKey = orientationReset,
            onCameraBearingChange = { cameraBearing = it },
            initialCamera =
                settings.mapCenterLat?.let { lat ->
                    MapCamera(lat, settings.mapCenterLon ?: lat, settings.mapZoom ?: 14.0)
                },
            onViewportChange = { lat, lon, zoom ->
                camera = MapCamera(lat, lon, zoom)
                transientHint = null
            },
            recenterKey = recenter,
            // Split each saved track at its recording gaps so a pause is not drawn as one line.
            backgroundTracks = backgroundDraws.map { it.second },
            demOpacity = settings.demOpacity,
            zoneOpacity = settings.zoneOpacity,
            planFrom = routeFrom,
            planTo = routeTo,
            planVia = routeVia + listOfNotNull(pendingPlanPoint),
            backgroundTrackColors =
                backgroundDraws.mapIndexed { index, draw ->
                    settings.trackColors[draw.first]
                        ?: BG_TRACK_HEX_COLORS[index % BG_TRACK_HEX_COLORS.size]
                },
            protectedAreas = if (settings.showProtected) protectedPolygons else emptyList(),
            trackGrades = trackGrades,
            sunsetAzimuthDeg = sunsetAzimuthDeg,
            gotoTarget = gotoTarget,
            gotoKey = gotoKey,
            fitBounds = fitBounds,
            fitKey = fitKey,
            hillshadeTiles = hillshadeTiles,
            slopeTiles = slopeTiles,
            // Compass for the arrow; GPS course takes over when the compass is absent (or
            // the device lies flat) and the fix is definitely moving.
            headingDegrees =
                heading
                    ?: recorder.lastFix?.bearing?.takeIf { (recorder.lastFix?.speed ?: 0f) > 1.5f },
            areaDownloadKey = areaDownload,
            corridorKey = corridorKey,
            corridorBounds = corridorBounds,
            corridorMaxZoom = corridorMaxZoom,
            onCorridorProgress = { downloaded, total, complete, error ->
                when {
                    error -> {
                        corridorProgress = null
                        message = corridorFailedMessage
                    }
                    complete -> {
                        corridorProgress = null
                        message = corridorDoneMessage
                    }
                    else -> corridorProgress = downloaded to total
                }
            },
            onAreaDownloadProgress = { downloaded, total, complete, error ->
                message =
                    when {
                        error -> areaDownloadFailedMessage
                        complete -> areaDownloadDoneMessage
                        else -> areaDownloadProgressPrefix + "$downloaded/$total"
                    }
            },
            followLocation = orientation == "course",
            downloadCorridor = corridorRequest,
            onDownloadCorridorDone = { corridorRequest = null },
            onWaypointTap = { wp ->
                // While the route asks for a point, a marker tap picks that waypoint instead of
                // opening its card: otherwise the choice mode stayed on with nothing picked.
                val target = pickTarget
                if (target != null) {
                    val point = GeoPoint(wp.lat, wp.lon, wp.altitude)
                    when (target) {
                        RouteTarget.FROM -> routeFrom = point
                        RouteTarget.TO -> routeTo = point
                    }
                    pickTarget = null
                    planSheetOpen = true
                } else {
                    selectedWaypoint = wp
                }
            },
            onTap = { point ->
                transientHint = null
                val target = pickTarget
                if (target == null) {
                    selectedWaypoint = null
                    if (routeFrom != null) {
                        // A route is being planned: ask whether the tap is the finish or a via.
                        pendingPlanPoint = point
                    } else if (routeTo != null || routeVia.isNotEmpty()) {
                        // A half-built plan (finish without start): the tap is probably the start.
                        pendingStartPoint = point
                    } else if (!PlatformInfo.isDesktop) {
                        // A plain tap opens the place card instead of instantly creating a
                        // point: with thousands of imported points a tap next to a marker
                        // used to add a stray waypoint. Creation lives in the card.
                        secondaryMenu = SecondaryMenu(point, androidx.compose.ui.geometry.Offset.Zero)
                    }
                } else {
                    when (target) {
                        RouteTarget.FROM -> routeFrom = point
                        RouteTarget.TO -> routeTo = point
                    }
                    pickTarget = null
                    planSheetOpen = true
                }
            },
            onSecondaryTap = { point, offset ->
                selectedWaypoint = null
                secondaryMenu = SecondaryMenu(point, offset)
            },
        )

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            // Small self-hiding hint (no dialog): disappears on its own or on the next interaction.
            transientHint?.let { hint ->
                Surface(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 150.dp)
                            .gestureBarrier(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        hint,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            // A3: compass panel to the selected waypoint.
            navTarget.value?.let { target ->
                val targetPos = GeoPoint(target.lat, target.lon)
                val bearing = currentGeo?.let { bearingDegrees(it, targetPos) }
                val distance = currentGeo?.let { distanceMeters(it, targetPos) }
                val headingNow = heading
                val rotation =
                    if (headingNow != null && bearing != null) {
                        (bearing - headingNow).toFloat()
                    } else {
                        0f
                    }
                Surface(
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 44.dp)
                            .gestureBarrier(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.97f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    tonalElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Navigation,
                            contentDescription = tr("Направление", "Direction"),
                            modifier = Modifier.size(26.dp).rotate(rotation),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(target.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(
                                (distance?.let { formatDistance(it) } ?: "—") +
                                    (bearing?.let { " · ${it.roundToInt()}°" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        IconButton(onClick = { navTarget.value = null }) {
                            Icon(Icons.Filled.Close, contentDescription = tr("Закрыть", "Close"))
                        }
                    }
                }
            }

            MapContextMenu(
                menu = secondaryMenu,
                points = points,
                camera = camera,
                shownTrack = shownTrack,
                backgroundTracks = backgroundTracks,
                hasRoute = hasRoute,
                onDismiss = { secondaryMenu = null },
                onRouteFrom = {
                    // «Отсюда» only marks the start: the planner dialog here was confusing, so a
                    // small self-hiding hint asks for the next point instead.
                    routeFrom = it
                    routeResult = null
                    trailWarning = null
                    transientHint = nextPointHint
                },
                onRouteTo = {
                    routeTo = it
                    routeResult = null
                    trailWarning = null
                    pickTarget = null
                    planSheetOpen = true
                },
                onRouteHere = { point ->
                    val from = routeFrom ?: currentGeo
                    if (from == null) {
                        message = noFixMessage
                    } else {
                        routeFrom = from
                        routeTo = point
                        routeResult = null
                        trailWarning = null
                        pickTarget = null
                        planSheetOpen = true
                    }
                },
                onVia = { point ->
                    routeVia = routeVia + point
                    routeResult = null
                    trailWarning = null
                    val from = routeFrom ?: currentGeo
                    val to = routeTo
                    if (from != null && to != null) {
                        buildRoute(from, to)
                    } else {
                        transientHint = viaWaitingHint
                    }
                },
                onClearRoute = { clearRoute() },
                onToggleTrack = { onToggleTrackShown(it) },
                onRenameTrack = {
                    renamingTrack = it
                    renameTrackText = it.name
                },
                onDeleteTrack = { onDeleteTrack(it.id) },
                onExportTrack = { hit ->
                    routeScope.launch {
                        val content = withContext(Dispatchers.Default) { Gpx.writeTrack(hit) }
                        saveGpx(gpxFileName(hit.name), content)
                    }
                },
                onDeletePoint = { onDeletePoint(it) },
                onAddPoint = { picked = it },
                onFetchPhotos = onFetchPointPhotos,
            )

            renamingTrack?.let { track ->
                RenameTrackDialog(
                    text = renameTrackText,
                    onTextChange = { renameTrackText = it },
                    onSave = { name -> onRenameTrack(track, name) },
                    onDismiss = { renamingTrack = null },
                )
            }

            MapTopStatusCard(
                current = current,
                currentGeo = currentGeo,
                satellites = satellites,
                basePoint = settings.basePoint,
                rallyPoint = settings.rallyPoint,
                expanded = infoExpanded,
                onToggle = { infoExpanded = !infoExpanded },
                recording = recorder.recording,
                elapsedSec = recElapsedSec,
                pointCount = recorder.points.size,
                traveledMeters = recorder.distanceMeters,
                rejectedAccuracy = recorder.rejectedAccuracy,
                corridorProgress = corridorProgress,
                screenWidth = screenWidth,
                controlSize = controlSize,
                controlSpacing = controlSpacing,
                onRecPressed = { onRecPressed() },
            )

            pickTarget?.let { target ->
                Surface(
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .gestureBarrier(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        if (target == RouteTarget.FROM) {
                            tr("Укажите точку «Откуда» (клик по карте)", "Tap map for “From” point")
                        } else {
                            tr("Укажите точку «Куда» (клик по карте)", "Tap map for “To” point")
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            if (layoutEdit) {
                Surface(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 96.dp)
                            .widthIn(max = 320.dp)
                            .gestureBarrier(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        Modifier.padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            tr("Перетащите кнопки", "Drag buttons"),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        TextButton(onClick = {
                            liveGroupOffsets.clear()
                            onSettingsChange(settings.copy(controlOffsets = emptyMap()))
                        }) { Text(tr("Сброс", "Reset")) }
                        TextButton(onClick = {
                            layoutEdit = false
                            liveGroupOffsets.clear()
                        }) { Text(tr("Готово", "Done")) }
                    }
                }
            }

            // POI toggle + Layers, with Search right under Layers: top-right corner.
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .then(groupOffsetModifier("top", settings.controlOffsets, liveGroupOffsets))
                    .gestureBarrier(),
                verticalArrangement = Arrangement.spacedBy(controlSpacing),
                horizontalAlignment = Alignment.End,
            ) {
                if (layoutEdit) {
                    // The buttons themselves swallow drags on some devices, so the cluster is moved
                    // by this small grip (the whole group follows it).
                    Surface(
                        modifier =
                            Modifier
                                .size(28.dp)
                                .then(groupDragOnly("top", layoutEdit, settings.controlOffsets, ::onControlMoved, liveGroupOffsets)),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    ) {
                        Text("⠿", modifier = Modifier.padding(4.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Row(
                    Modifier,
                    horizontalArrangement = Arrangement.spacedBy(controlSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                }
                if ("tracks" !in settings.hiddenControls) {
                    MapControl(
                        // Eye = journal tracks sheet: which tracks are drawn and in which colour.
                        Icons.Filled.Visibility,
                        tr("Треки на карте", "Tracks on the map"),
                        true,
                        size = controlSize,
                        modifier = controlDragModifier("tracks", layoutEdit, settings.controlOffsets, ::onControlMoved),
                        dragMode = layoutEdit,
                    ) {
                        showTrackPicker = true
                    }
                }
                // POI next to the eye: tap toggles the layer, long press picks the types.
                if ("poi" !in settings.hiddenControls) {
                    MapControl(
                        Icons.Filled.Place,
                        tr("Точки POI: вкл/выкл (долгий тап — типы)", "POI points: on/off (long press for types)"),
                        settings.showPois,
                        size = controlSize,
                        modifier = controlDragModifier("poi", layoutEdit, settings.controlOffsets, ::onControlMoved),
                        dragMode = layoutEdit,
                        onLongPress = { showPoiTypes = true },
                    ) {
                        onSettingsChange(settings.copy(showPois = !settings.showPois))
                    }
                    if ("layers" !in settings.hiddenControls) {
                        Box {
                            MapControl(
                                Icons.Filled.Layers,
                                tr("Слои", "Layers"),
                                settings.mapLayer == "satellite" || settings.overlayEnabled,
                                size = controlSize,
                                modifier = controlDragModifier("layers", layoutEdit, settings.controlOffsets, ::onControlMoved),
                                dragMode = layoutEdit,
                            ) {
                                showLayers = true
                            }
                            if (showLayers) {
                                MapLayersSheet(
                                    settings = settings,
                                    onSettingsChange = onSettingsChange,
                                    allStyles =
                                        MapStyles.all +
                                            ru.azimut.app.core.map.UserXyz
                                                .asStyles(),
                                    overlayOptions =
                                        MapStyles.satelliteOptions +
                                            MapStyles.overlayStyles.map {
                                                it.cacheLayer to Pair(it.titleRu, it.titleEn)
                                            } +
                                            ru.azimut.app.core.map.UserXyz.asStyles().map {
                                                it.cacheLayer to Pair(it.titleRu, it.titleEn)
                                            } +
                                            UserMaps.stylesFlow
                                                .collectAsState()
                                                .value
                                                .map { it.cacheLayer to Pair(it.titleRu, it.titleEn) },
                                    onPoiTypes = { showPoiTypes = true },
                                    onDismiss = { showLayers = false },
                                )
                            }
                        }
                    }
                }
                if ("search" !in settings.hiddenControls) {
                    MapControl(
                        Icons.Filled.Search,
                        tr("Поиск", "Search"),
                        size = controlSize,
                        modifier = controlDragModifier("search", layoutEdit, settings.controlOffsets, ::onControlMoved),
                        dragMode = layoutEdit,
                    ) { showSearch = true }
                }
                if (showSearch) {
                    MapSearchSheet(
                        points =
                            points +
                                remember(poiVersion) {
                                    ru.azimut.app.core.poi.PoiCache
                                        .asWaypoints()
                                },
                        onGo = {
                            gotoTarget = it
                            gotoKey++
                        },
                        onDismiss = { showSearch = false },
                    )
                }
            }

            // Shared caption: the В«РњР°СЂС€СЂСѓС‚В» control and the route card below.
            val routeLabel = tr("Маршрут", "Route")
            MapControlStack(
                settings = settings,
                onSettingsChange = onSettingsChange,
                recording = recorder.recording,
                paused = recorder.paused,
                pointCount = recorder.points.size,
                routeActive = routeResult?.ok == true,
                tracksShown = backgroundTracks.isNotEmpty() || shownTrack != null,
                orientation = orientation,
                mapBearing = mapBearing,
                cameraBearing = cameraBearing,
                currentGeo = currentGeo,
                camera = camera,
                showMenu = showMenu,
                routeLabel = routeLabel,
                controlSize = controlSize,
                controlSpacing = controlSpacing,
                recordSize = recordSize,
                compact = compact,
                screenHeight = screenHeight,
                onRecPressed = { onRecPressed() },
                onOpenRoute = {
                    // The route sheet is the only route entry: no separate dialog or screen.
                    planSheetOpen = true
                    // A stale "pick a point" mode must not survive entering the scenario.
                    pickTarget = null
                    secondaryMenu = null
                },
                onOrientationReset = { orientationReset++ },
                onRecenter = { recenter++ },
                onShowMenuChange = { open ->
                    showMenu = open
                    // The menu is a new intent: drop any half-finished "pick a point" mode.
                    if (open) pickTarget = null
                },
                onOpenJournal = onOpenJournal,
                onOpenSettings = onOpenSettings,
                onOpenHelp = onOpenHelp,
                onOpenTools = onOpenTools,
                onDownloadPoi = { downloadPoiHere() },
                onDownloadArea = { areaDownload++ },
                hiddenControls = settings.hiddenControls,
                editLayout = layoutEdit,
                controlOffsets = settings.controlOffsets,
                onControlOffset = ::onControlMoved,
                onToggleLayoutEdit = {
                    layoutEdit = !layoutEdit
                    // A pending live offset belongs to the mode that is ending.
                    liveGroupOffsets.clear()
                },
                onVoiceNote = {
                    val here = currentGeo
                    if (here == null) message = noFixMessage else picked = here
                },
                onCorridor = corridor@{
                    val track = shownTrack ?: backgroundTracks.lastOrNull()
                    if (track == null) {
                        message = noTrackForCorridorMessage
                    } else {
                        requestCorridor(track)
                    }
                },
                onFetchAreaData = { areaDataDialog = true },
                onButtonsLayout = { showButtonsDialog = true },
                onSaveBase = {
                    val fix = recorder.lastFix
                    if (fix == null) {
                        message = noFixMessage
                    } else {
                        onSettingsChange(settings.copy(baseLat = fix.lat, baseLon = fix.lon))
                        message = baseSavedMessage
                    }
                },
                onToggleTracks = {
                    if (backgroundTracks.isEmpty() && shownTrack == null) {
                        onShowAllTracks()
                    } else {
                        onHideAllTracks()
                    }
                },
                onExitHere = { showExit = true },
            )

            // Bottom info
            MapBottomInfoColumn(
                settings = settings,
                current = current,
                traveledMeters = recorder.distanceMeters,
                wide = wide,
                panelMaxHeight = panelMaxHeight,
                routeLabel = routeLabel,
                routeResult = routeResult,
                routeProfileId = routeProfile,
                routeCollapsed = routeCollapsed,
                onRouteCollapsedChange = { routeCollapsed = it },
                fuelText = fuelText,
                onClearRoute = { clearRoute() },
                onRouteSettings = {
                    pickTarget = null
                    planSheetOpen = true
                },
                onSaveRoute = { planNameFor = it },
                onFollowRoute = { result ->
                    onShowTrack(
                        planOf(result, defaultPlanName()),
                        true,
                        ru.azimut.app.core.routing
                            .FollowSetup(),
                    )
                    routeResult = null
                },
                onDownloadRouteMaps = { corridorRequest = defaultPlanName() to it.points },
                shownTrack = shownTrack,
                following = following,
                followProgress = followProgress,
                offRoute = offRoute,
                followSetup = followSetup,
                onShowTrack = onShowTrack,
                onDownloadTrackMaps = { track ->
                    corridorRequest = track.name to track.points.map { GeoPoint(it.lat, it.lon) }
                },
                onRequestTrackMaps = { track -> requestCorridor(track) },
                onHeightChange = { bottomPanelHeightPx = it },
            )
        }
    }

    if (showStartRecording) {
        StartRecordingDialog(
            settings = settings,
            onSettingsChange = onSettingsChange,
            onStart = {
                showStartRecording = false
                startRecordingOrExplain()
            },
            onDismiss = { showStartRecording = false },
        )
    }
    continueCandidate?.let { last ->
        ContinueOrNewDialog(
            lastTrackName = last.name,
            onContinue = {
                continueCandidate = null
                startRecordingOrExplain(last)
            },
            onNew = {
                continueCandidate = null
                showStartRecording = true
            },
            onDismiss = { continueCandidate = null },
        )
    }
    if (showStopRecording) {
        StopRecordingDialog(
            onStop = {
                showStopRecording = false
                RecordingControl.stop()
            },
            onDismiss = { showStopRecording = false },
        )
    }

    picked?.let { point ->
        AddPointDialog(
            point = point,
            photoQuality = settings.photoQuality,
            voiceEnabled = settings.voiceNotes,
            onDismiss = { picked = null },
            onConfirm = { name, description, photos, voiceNotes, type ->
                onAddPoint(
                    Waypoint(
                        id = "wp-${Clock.System.now().toEpochMilliseconds()}",
                        name = name.ifBlank { waypointName },
                        description = description,
                        lat = point.lat,
                        lon = point.lon,
                        altitude = point.altitude,
                        createdAt = Clock.System.now().toEpochMilliseconds(),
                        category = type,
                        photos = photos,
                        voiceNotes = voiceNotes,
                    ),
                )
                picked = null
                message = waypointSavedMessage
            },
        )
    }

    selectedWaypoint?.let { wp ->
        WaypointInfoDialog(
            waypoint = wp,
            onDismiss = { selectedWaypoint = null },
            onDelete = {
                onDeletePoint(wp)
                selectedWaypoint = null
            },
            onNavigate = {
                navTarget.value = wp
                selectedWaypoint = null
            },
        )
    }

    if (exitArmed) ExitHintOverlay(exitHint)
    message?.let { text ->
        if (!(exitArmed && text == exitHint)) MessageDialog(text) { message = null }
    }

    planNameFor?.let { result ->
        PlanSaveDialog(
            defaultName = remember(result) { defaultPlanName() },
            onDismiss = { planNameFor = null },
            onSave = { name ->
                routeScope.launch {
                    val saveResult = onSavePlan(planOf(result, name))
                    planNameFor = null
                    message =
                        saveResult.fold(
                            onSuccess = { planSavedMessage },
                            onFailure = { planSaveErrorMessage + (it.message ?: it.toString()) },
                        )
                }
            },
            onExport = { name ->
                val plan = planOf(result, name)
                planNameFor = null
                routeScope.launch {
                    onSavePlan(plan).onFailure { message = planSaveErrorMessage + (it.message ?: it.toString()) }
                    val content = withContext(Dispatchers.Default) { Gpx.writeTrack(plan) }
                    saveGpx(gpxFileName(name), content)
                }
            },
        )
    }

    if (showPoiTypes) {
        PoiTypesDialog(
            selected = settings.poiTypes,
            counts = poiTypeCounts,
            onToggle = { type ->
                val next =
                    if (type in settings.poiTypes) {
                        settings.poiTypes - type
                    } else {
                        settings.poiTypes + type
                    }
                onSettingsChange(settings.copy(poiTypes = next))
            },
            onAll = { onSettingsChange(settings.copy(poiTypes = PoiTypes.defaults)) },
            onOnly = { only -> onSettingsChange(settings.copy(poiTypes = only + PoiTypes.OWN)) },
            onNone = { onSettingsChange(settings.copy(poiTypes = emptySet())) },
            onDismiss = { showPoiTypes = false },
        )
    }

    trailWarning?.let { result ->
        TrailWarningDialog(
            result = result,
            onDismiss = { trailWarning = null },
            onAvoidTrails = {
                trailWarning = null
                val from = routeFrom
                val to = routeTo
                if (from != null && to != null) {
                    // Same endpoints, but the router is told to stay on roads: an instant
                    // alternative for a track that looks impassable.
                    message = avoidTrailsMessage
                    routeAvoidTrails = true
                    buildRoute(from, to)
                }
            },
        )
    }

    if (showExit) {
        fun distanceText(point: GeoPoint): String? = currentGeo?.let { distanceMeters(it, point) }?.let { formatDistance(it) }
        val targets =
            buildList {
                settings.basePoint?.let { point ->
                    add(Triple(tr("База", "Base"), point, distanceText(point)))
                }
                settings.rallyPoint?.let { point ->
                    add(Triple(tr("Точка сбора", "Rally point"), point, distanceText(point)))
                }
                recorder.points.lastOrNull()?.let {
                    val point = GeoPoint(it.lat, it.lon)
                    add(Triple(tr("Последняя точка трека", "Last track point"), point, distanceText(point)))
                }
            }
        ExitHereDialog(
            targets = targets,
            onPick = { target ->
                val from = currentGeo
                if (from == null) {
                    message = noFixMessage
                } else {
                    routeFrom = from
                    routeTo = target
                    buildRoute(from, target)
                }
            },
            onFindRoad =
                if (roadSearchBusy) {
                    null
                } else {
                    { roadSearchTick++ }
                },
            onDismiss = { showExit = false },
        )
    }

    pendingPlanPoint?.let { point ->
        PlanPointDialog(
            finishSet = routeTo != null,
            onHere = {
                routeTo = point
                pendingPlanPoint = null
                planSheetOpen = true
            },
            onVia = {
                routeVia = routeVia + point
                pendingPlanPoint = null
                val start = routeFrom ?: currentGeo
                val finish = routeTo
                if (start != null && finish != null) {
                    buildRoute(start, finish)
                } else {
                    transientHint = viaWaitingHint
                }
            },
            onDismiss = { pendingPlanPoint = null },
        )
    }

    pendingStartPoint?.let { point ->
        PlanStartDialog(
            onStart = {
                routeFrom = point
                pendingStartPoint = null
                planSheetOpen = true
            },
            onDismiss = { pendingStartPoint = null },
        )
    }

    if (planSheetOpen) {
        RouteSetupSheet(
            profileId = routeProfile,
            onProfile = {
                routeProfile = it
                routeResult = null
            },
            avoidTrails = routeAvoidTrails,
            onAvoidTrails = {
                routeAvoidTrails = it
                routeResult = null
            },
            susanin = settings.susaninEnabled,
            onSusanin = { onSettingsChange(settings.copy(susaninEnabled = it)) },
            vias = routeVia,
            onRemoveVia = { index ->
                routeVia = routeVia.filterIndexed { i, _ -> i != index }
                routeResult = null
            },
            from = routeFrom ?: currentGeo,
            to = routeTo,
            canUseCurrent = currentGeo != null,
            onFromCurrent = { currentGeo?.let { routeFrom = it } },
            onFromPick = {
                pickTarget = RouteTarget.FROM
                planSheetOpen = false
            },
            onToCurrent = { currentGeo?.let { routeTo = it } },
            onToPick = {
                pickTarget = RouteTarget.TO
                planSheetOpen = false
            },
            onSwap = {
                val from = routeFrom
                routeFrom = routeTo
                routeTo = from
                routeVia = routeVia.reversed()
            },
            busy = routeBusy,
            result = routeResult,
            missingSegmentCount =
                run {
                    val start = routeFrom ?: currentGeo
                    val finish = routeTo
                    if (routeResult?.error == RouteError.NO_SEGMENTS && start != null && finish != null) {
                        RouteData.missingSegments(listOf(start) + routeVia + listOf(finish)).size
                    } else {
                        0
                    }
                },
            segmentsProgress = segmentsProgress,
            onDownloadSegments = { downloadRoutingData() },
            onBuild = {
                val start = routeFrom ?: currentGeo
                val finish = routeTo
                if (start != null && finish != null) buildRoute(start, finish)
            },
            onClear = {
                clearRoute()
                planSheetOpen = false
            },
            onDismiss = {
                planSheetOpen = false
                pickTarget = null
            },
        )
    }

    if (showButtonsDialog) {
        val items =
            listOf(
                "poi" to tr("Точки POI", "POI points"),
                "tracks" to tr("Треки на карте", "Tracks on the map"),
                "layers" to tr("Слои", "Layers"),
                "search" to tr("Поиск", "Search"),
                "rail" to tr("Запись и маршрут", "Recording and route"),
                "recenter" to tr("К текущему месту", "Back to location"),
            )
        AlertDialog(
            onDismissRequest = { showButtonsDialog = false },
            title = { Text(tr("Кнопки на экране", "Buttons on screen")) },
            text = {
                Column {
                    items.forEach { (id, label) ->
                        val visible = id !in settings.hiddenControls
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val next =
                                        if (visible) {
                                            settings.hiddenControls + id
                                        } else {
                                            settings.hiddenControls - id
                                        }
                                    onSettingsChange(settings.copy(hiddenControls = next))
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = visible,
                                onCheckedChange = {
                                    val next =
                                        if (it) settings.hiddenControls - id else settings.hiddenControls + id
                                    onSettingsChange(settings.copy(hiddenControls = next))
                                },
                            )
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showButtonsDialog = false }) { Text(tr("Готово", "Done")) }
            },
        )
    }

    if (areaDataDialog) {
        val center =
            currentGeo
                ?: settings.mapCenterLat?.let { lat -> GeoPoint(lat, settings.mapCenterLon ?: lat) }

        fun requestAreaData() {
            if (center == null) {
                message = noFixMessage
                return
            }
            val missing =
                ru.azimut.app.core.dem.DataNeeds
                    .missing(demStore, center.lat, center.lon, zoneFilesLoaded)
            if (missing.isEmpty()) {
                message = areaDataUpToDateMessage
            } else {
                dataOfferNeeds = missing
            }
        }
        AlertDialog(
            onDismissRequest = { areaDataDialog = false },
            title = { Text(tr("Данные района", "District data")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { requestAreaData() }) {
                        Text(tr("Загрузить рельеф (DEM) и зоны запретов", "Download terrain (DEM) and restriction zones"))
                    }
                    TextButton(onClick = { poiFetchTick++ }) {
                        Text(tr("POI этой области (OpenStreetMap)", "POI of this area (OpenStreetMap)"))
                    }
                    TextButton(enabled = !photoFetchBusy, onClick = { photoFetchTick++ }) {
                        Text(
                            if (photoFetchBusy) {
                                tr("Загрузка фото…", "Fetching photos…")
                            } else {
                                tr("Фото Wikimedia этой области", "Wikimedia photos of this area")
                            },
                        )
                    }
                    TextButton(enabled = !zonesFetchBusy, onClick = { zonesFetchTick++ }) {
                        Text(
                            if (zonesFetchBusy) {
                                tr("Загрузка зон ООПТ…", "Fetching protected zones…")
                            } else {
                                tr("Зоны ООПТ этой области (OSM)", "Protected zones here (OSM)")
                            },
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Рельеф (тени и уклоны)", "Terrain (hillshade and slopes)"), modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.hillshade || settings.slopeOverlay,
                            onCheckedChange = { on ->
                                onSettingsChange(settings.copy(hillshade = on, slopeOverlay = on))
                            },
                        )
                    }
                    Text(
                        tr("Видимость рельефа: ", "Terrain visibility: ") +
                            "${(settings.demOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = settings.demOpacity,
                        // Moving the slider implies "show me the relief" вЂ” otherwise it looks broken.
                        onValueChange = {
                            onSettingsChange(settings.copy(demOpacity = it, hillshade = true, slopeOverlay = true))
                        },
                        valueRange = 0.1f..1f,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Особые зоны (ООПТ)", "Special zones (protected)"), modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.showProtected,
                            onCheckedChange = { onSettingsChange(settings.copy(showProtected = it)) },
                        )
                    }
                    Text(
                        tr("Видимость зон: ", "Zone visibility: ") +
                            "${(settings.zoneOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = settings.zoneOpacity,
                        onValueChange = { onSettingsChange(settings.copy(zoneOpacity = it, showProtected = true)) },
                        valueRange = 0.1f..1f,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { areaDataDialog = false }) { Text(tr("Закрыть", "Close")) } },
        )
    }

    if (showTrackPicker) {
        TrackPickerSheet(
            tracks = trackSummaries,
            shownIds =
                buildSet {
                    shownTrack?.let { add(it.id) }
                    backgroundTracks.forEach { add(it.id) }
                },
            colors = settings.trackColors,
            onToggle = onToggleTrackId,
            onColor = onSetTrackColor,
            onClearAll = onClearShownTracks,
            onDismiss = { showTrackPicker = false },
        )
    }
}
