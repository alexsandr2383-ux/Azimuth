package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import ru.azimut.app.core.location.RecordingControl
import ru.azimut.app.core.location.TrackRecorder
import ru.azimut.app.core.map.MapStyles
import ru.azimut.app.core.map.UserMaps
import ru.azimut.app.core.platform.AppCommands
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.TransportProfile
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.platform.PlatformFeedback
import ru.azimut.app.core.platform.PlatformInfo
import ru.azimut.app.core.platform.PlatformNetwork
import ru.azimut.app.core.platform.PlatformSpeech
import ru.azimut.app.core.ai.NamedPlace
import ru.azimut.app.core.ai.PlaceMatcher
import ru.azimut.app.core.ai.VoiceCommand
import ru.azimut.app.core.ai.VoiceCommands
import ru.azimut.app.core.ai.VoiceIntent
import ru.azimut.app.core.ai.AI_API_KEY_SECRET
import ru.azimut.app.core.ai.AiConfig
import ru.azimut.app.core.ai.AiProviders
import ru.azimut.app.core.ai.AdvisorSource
import ru.azimut.app.core.ai.RouteAdvisor
import ru.azimut.app.core.sync.SecretStore
import ru.azimut.app.core.geocode.Geocoder
import ru.azimut.app.core.log.AppLog
import ru.azimut.app.core.platform.PlatformLocation
import ru.azimut.app.core.fuel.FuelRangeResult
import ru.azimut.app.core.fuel.fuelRange
import ru.azimut.app.core.gpx.Gpx
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.platform.PlatformAlert
import ru.azimut.app.core.routing.FollowProgress
import ru.azimut.app.core.routing.RouteEngine
import ru.azimut.app.core.routing.RouteFollower
import ru.azimut.app.core.routing.trackSections
import ru.azimut.app.core.dem.DataNeed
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
    LaunchedEffect(current) { if (moving) lastCourse = current.bearing }
    val course = if (moving) current.bearing else null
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
    MapRecordingEffects(
        recording = recorder.recording,
        startedAt = recorder.startedAt,
        onMessage = { message = it },
        onSaved = { track ->
            onShowTrack(
                track,
                false,
                ru.azimut.app.core.routing
                    .FollowSetup(),
            )
        },
        onElapsed = { recElapsedSec = it },
    )
    var showStopRecording by remember { mutableStateOf(false) }
    var gotoTarget by remember { mutableStateOf<GeoPoint?>(null) }
    var gotoKey by remember { mutableStateOf(0) }
    val route = remember { RoutePlanState(settings.transportProfile, settings.avoidTrails) }
    var corridorRequest by remember { mutableStateOf<Pair<String, List<GeoPoint>>?>(null) }
    var fuelResult by remember { mutableStateOf<FuelRangeResult?>(null) }
    val segmentsSavedMessage = tr("Данные для роутинга загружены.", "Routing data downloaded.")
    val segmentsFailedPrefix = tr("Не удалось скачать: ", "Could not download: ")
    var showTrackPicker by remember { mutableStateOf(false) }
    var showRouteTracks by remember { mutableStateOf(false) }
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
    var voiceListening by remember { mutableStateOf(false) }
    var voiceHint by remember { mutableStateOf<String?>(null) }
    var showVoiceText by remember { mutableStateOf(false) }
    var showVoiceTraining by remember { mutableStateOf(false) }
    var showDeveloper by remember { mutableStateOf(false) }
    var debugBadgeText by remember { mutableStateOf<String?>(null) }
    // Leaving the map (journal/menu) must close the microphone session: a late recognition
    // result would otherwise execute a command on a screen the user already left.
    DisposableEffect(Unit) {
        onDispose { PlatformSpeech.cancel() }
    }
    var voiceAliases by remember {
        mutableStateOf(
            ru.azimut.app.core.ai.VoiceAliases
                .load(),
        )
    }
    var showAdvisor by remember { mutableStateOf(false) }
    var advisorText by remember { mutableStateOf<String?>(null) }
    var advisorSource by remember { mutableStateOf<AdvisorSource?>(null) }
    var advisorFailure by remember { mutableStateOf<ru.azimut.app.core.ai.CloudFailure?>(null) }
    var advisorLoading by remember { mutableStateOf(false) }

    // Fuel ramps: recomputed when the route result or the fuel settings change (off = tank/consumption 0).
    val fuelEnabled = settings.fuelTankLiters > 0 && settings.fuelConsumptionL100 > 0
    LaunchedEffect(
        route.result,
        fuelEnabled,
        settings.fuelTankLiters,
        settings.fuelConsumptionL100,
        settings.fuelReserveLiters,
    ) {
        val res = route.result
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
    HeadingEffect(settings.headingSmoothing)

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

    MapDataOfferFunnel(
        currentGeo = currentGeo,
        recording = recorder.recording,
        hillshade = settings.hillshade,
        shownTrackStart = shownTrack?.points?.firstOrNull()?.let { GeoPoint(it.lat, it.lon) },
        demStore = demStore,
        zoneFilesLoaded = zoneFilesLoaded,
        offerShown = dataOfferShown,
        onOfferShown = { dataOfferShown = true },
        onOffer = { dataOfferNeeds = it },
    )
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

    // --- A4 grade colors for the recorded track (DEM first, GPS altitude fallback) ---
    var trackGrades by remember { mutableStateOf<List<Float>?>(null) }
    // Grade colors for the track opened from the journal (same palette as the chart).
    var shownTrackGrades by remember { mutableStateOf<List<Float>?>(null) }
    MapTrackGradesEffects(
        recordedPoints = recorder.points,
        shownTrack = shownTrack,
        demStore = demStore,
        onRecordedGrades = { trackGrades = it },
        onShownGrades = { shownTrackGrades = it },
    )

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
    MapTripWarningsEffects(
        current = current,
        recording = recorder.recording,
        susaninEnabled = settings.susaninEnabled,
        protectedWarnings = settings.protectedWarnings,
        susaninWatch = susaninWatch,
        protectedWatch = protectedWatch,
        protectedZonesLoaded = protectedPolygons.isNotEmpty(),
        langEn = langEn,
        onMessage = { message = it },
    )

    LaunchedEffect(current, settings.proximityAlerts) {
        val fixNow = current ?: return@LaunchedEffect
        if (!settings.proximityAlerts) return@LaunchedEffect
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

    LaunchedEffect(transientHint) {
        if (transientHint != null) {
            delay(2_500)
            transientHint = null
        }
    }
    LaunchedEffect(voiceHint) {
        if (voiceHint != null) {
            delay(8_000)
            voiceHint = null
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
        val profile = TransportProfile.byId(route.profile)
        route.busy = true
        route.result = null
        routeCollapsed = false
        val generation = ++route.generation
        routeScope.launch {
            val result =
                RouteEngine.route(
                    RouteRequest(
                        from,
                        to,
                        profile,
                        route.via,
                        avoidTrails = route.avoidTrails,
                        susanin = settings.susaninEnabled,
                    ),
                )
            if (generation != route.generation) return@launch
            route.result = result
            route.busy = false
            if (result.ok) {
                route.sheetOpen = false
                route.pickTarget = null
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
                        .build(listOf(from) + route.via + listOf(to), demStore)
                val explorerRoute = explorer.route
                if (explorerRoute != null) {
                    // The corridor is a route, not a background track: the route card offers
                    // «Очистить» and «Сохранить», and nothing is persisted in shownTrackIds.
                    route.result = explorerRoute
                    route.pickTarget = null
                    route.sheetOpen = false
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
            if (result.ok && (result.trailCount > 0 || result.restrictedMeters > 0)) route.trailWarning = result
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

    fun defaultPlanName(): String = planDefaultName(planNamePrefix, Clock.System.now().toEpochMilliseconds(), ::shortDateTime)

    fun planOf(
        result: RouteResult,
        name: String,
    ): Track =
        planTrackOf(
            result = result,
            name = name,
            profileId = route.profile,
            prefix = planNamePrefix,
            now = Clock.System.now().toEpochMilliseconds(),
        )

    fun clearRoute() {
        route.clear()
    }
    val hasRoute = route.hasDraft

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
    // --- Voice commands: fixed actions plus "route to X" / "distance to X". ---
    val voiceUnknownMessage =
        tr("Команду не понял.", "Didn't get the command.")
    val voicePlaceNotFound = tr("Не нашёл точку «", "Didn't find the place \"")
    val voiceQuoteEnd = tr("»", "\"")
    val voiceNoNetwork =
        tr("Нет сети — ищу только по сохранённым точкам.", "No network — searching saved points only.")
    val voiceSearchFailed =
        tr("Сервис поиска недоступен.", "Search service is unavailable.")
    val voiceNoDestination = tr("Цель не задана.", "No destination set.")
    val voiceToPrefix = tr("До ", "To ")
    val voiceFoundPrefix = tr("Найдено: ", "Found: ")

    fun findPlaceByName(query: String): NamedPlace? {
        val places =
            buildList {
                points.forEach { p ->
                    p.name.takeIf { it.isNotBlank() }?.let { add(NamedPlace(it, p.lat, p.lon)) }
                }
                ru.azimut.app.core.poi.PoiCache.asWaypoints().forEach { p ->
                    p.name.takeIf { it.isNotBlank() }?.let { add(NamedPlace(it, p.lat, p.lon)) }
                }
            }
        return PlaceMatcher.find(query, places)
    }

    val voiceSearchingPrefix = tr("Ищу: ", "Searching: ")

    /** Local saved-point match first, then an online Nominatim search. */
    fun geoResolve(
        query: String,
        onFound: (NamedPlace) -> Unit,
    ) {
        val local = findPlaceByName(query)
        if (local != null) {
            onFound(local)
            return
        }
        voiceHint = voiceSearchingPrefix + query
        routeScope.launch {
            // Prefer results near the current fix, then near the visible map centre.
            val near = currentGeo ?: settings.mapCenterLat?.let { GeoPoint(it, settings.mapCenterLon ?: it) }
            val result =
                Geocoder.searchDetailed(
                    query,
                    lang = if (settings.language == "en") "en" else "ru",
                    limit = 5,
                    nearLat = near?.lat,
                    nearLon = near?.lon,
                )
            when {
                result.hits.isNotEmpty() -> {
                    val hit = result.hits.first()
                    onFound(NamedPlace(hit.name, hit.lat, hit.lon))
                }
                result.failure == ru.azimut.app.core.geocode.GeocodeFailure.NO_NETWORK ->
                    voiceHint = voiceNoNetwork
                result.failure == ru.azimut.app.core.geocode.GeocodeFailure.SERVER ->
                    voiceHint = voiceSearchFailed
                else -> voiceHint = voicePlaceNotFound + query + voiceQuoteEnd
            }
        }
    }

    fun executeVoiceCommand(text: String) {
        var intent = VoiceCommands.parseIntent(text)
        if (intent == null) {
            // A phrase taught by the user overrides the built-in grammar.
            val taught = voiceAliases[VoiceCommands.normalize(text)]
            if (taught != null) {
                intent =
                    runCatching { VoiceIntent.Simple(VoiceCommand.valueOf(taught)) }.getOrNull()
            }
        }
        AppLog.debug("VOICE", "recognized=\"" + text + "\" intent=" + intent)
        when (intent) {
            null -> voiceHint = voiceUnknownMessage + " «" + text + "»"
            is VoiceIntent.Simple ->
                when (intent.command) {
                    VoiceCommand.START_RECORDING -> onRecPressed()
                    VoiceCommand.STOP_RECORDING -> if (recorder.recording) showStopRecording = true
                    VoiceCommand.PAUSE_RECORDING -> TrackRecorder.setPaused(true)
                    VoiceCommand.RESUME_RECORDING -> TrackRecorder.setPaused(false)
                    VoiceCommand.ADD_POINT -> currentGeo?.let { picked = it } ?: run { voiceHint = noFixMessage }
                    VoiceCommand.GO_TO_BASE,
                    VoiceCommand.GO_TO_RALLY,
                    -> {
                        val target =
                            if (intent.command == VoiceCommand.GO_TO_BASE) settings.basePoint else settings.rallyPoint
                        val from = currentGeo
                        if (from == null) {
                            voiceHint = noFixMessage
                        } else if (target == null) {
                            voiceHint = voiceNoDestination
                        } else {
                            route.from = from
                            route.to = target
                            route.via = emptyList()
                            buildRoute(from, target)
                        }
                    }
                    VoiceCommand.SHOW_JOURNAL -> onOpenJournal()
                    VoiceCommand.SHOW_MAP -> Unit
                    VoiceCommand.OPEN_MENU -> showMenu = true
                    VoiceCommand.CANCEL -> Unit
                }
            is VoiceIntent.RouteTo -> {
                val from = currentGeo
                if (from == null) {
                    voiceHint = noFixMessage
                } else {
                    geoResolve(intent.place) { place ->
                        val target = GeoPoint(place.lat, place.lon)
                        route.from = from
                        route.to = target
                        route.via = emptyList()
                        buildRoute(from, target)
                    }
                }
            }
            is VoiceIntent.DistanceTo -> {
                val from = currentGeo
                if (from == null) {
                    voiceHint = noFixMessage
                } else {
                    geoResolve(intent.place) { place ->
                        voiceHint =
                            voiceToPrefix + place.name + ": " +
                            formatDistance(distanceMeters(from, GeoPoint(place.lat, place.lon)))
                    }
                }
            }
            is VoiceIntent.ShowPlace -> {
                geoResolve(intent.place) { place ->
                    gotoTarget = GeoPoint(place.lat, place.lon)
                    gotoKey++
                    voiceHint = voiceFoundPrefix + place.name
                }
            }
            VoiceIntent.OpenRoute -> {
                route.pickTarget = null
                route.sheetOpen = true
            }
        }
    }

    fun openAdvisor(
        result: ru.azimut.app.core.routing.RouteResult,
        profileLabel: String,
    ) {
        showAdvisor = true
        // The offline brief is instant; the cloud answer (if any) replaces it when it arrives.
        // Previously the dialog sat on "Думаю…" for the whole HTTP timeout with nothing to read.
        advisorText = RouteAdvisor.offlineBrief(result, profileLabel)
        advisorSource = AdvisorSource.OFFLINE
        advisorFailure = null
        advisorLoading = true
        routeScope.launch {
            val config =
                if (settings.aiEnabled) {
                    val provider = AiProviders.byId(settings.aiProvider)
                    val slotKey = SecretStore.loadSecret(provider.secretSlot())
                    val legacyKey = SecretStore.loadSecret(AI_API_KEY_SECRET)
                    val stored = slotKey ?: legacyKey
                    val key = AiProviders.keyFor(provider, stored)
                    if (key.isBlank()) {
                        null
                    } else {
                        AiConfig(true, key, settings.aiBaseUrl, settings.aiModel, settings.aiFolderId)
                    }
                } else {
                    null
                }
            val answer =
                config?.let {
                    withTimeoutOrNull(20_000) { RouteAdvisor.advise(result, profileLabel, it) }
                }
            if (config == null && settings.aiEnabled) {
                advisorFailure = ru.azimut.app.core.ai.CloudFailure.DISABLED
            }
            if (answer != null) {
                advisorFailure = answer.failure
                if (answer.source == AdvisorSource.CLOUD) {
                    advisorText = answer.text
                    advisorSource = answer.source
                }
            } else {
                advisorFailure = ru.azimut.app.core.ai.CloudFailure.TIMEOUT
            }
            advisorLoading = false
        }
    }

    val nextPointHint = tr("Выберите следующую точку", "Pick the next point")
    val viaWaitingHint = tr("Точка добавлена. Укажите финиш — «Сюда».", "Point added. Pick the finish — «To here».")
    val baseSavedMessage = tr("Точка «база» сохранена.", "Base point saved.")
    val waypointName = tr("Точка", "Waypoint")
    val waypointSavedMessage = tr("Точка сохранена.", "Waypoint saved.")

    // Offered right in the route dialog when the router has no segment data for the area.
    fun downloadRoutingData() {
        val from = route.from ?: currentGeo
        val to = route.to
        if (from == null || to == null) {
            message = noFixMessage
            return
        }
        val missing = RouteData.missingSegments(listOf(from) + route.via + listOf(to))
        if (missing.isEmpty() || route.segmentsProgress != null) return
        route.segmentsProgress = 0 to missing.size
        routeScope.launch {
            val failed =
                SegmentDownloader.download(missing) { done, total ->
                    route.segmentsProgress = done to total
                }
            route.segmentsProgress = null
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
            route.pickTarget != null -> route.pickTarget = null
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
    PlatformBackHandler(enabled = route.trailWarning != null) { route.trailWarning = null }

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

        // If a satellite layer is selected and the network disappears, fall back once to an imported
        // offline satellite map covering the current centre. Never switch back automatically: the user
        // may have moved on, and a surprise base-map change is worse than one tap.
        val online by produceState(initialValue = PlatformNetwork.isOnline()) {
            while (true) {
                value = PlatformNetwork.isOnline()
                delay(5_000)
            }
        }
        var offlineSatelliteApplied by remember { mutableStateOf(false) }
        val offlineSatellitePrefix = tr("Нет сети: включена офлайн-карта ", "No network: switched to offline map ")
        val offlineSatelliteMissing = tr("Нет сети, офлайн-карты для этого места нет.", "No network and no offline map for this place.")
        LaunchedEffect(online, camera, settings.mapLayer, settings.overlayEnabled, settings.overlayLayer) {
            if (online) {
                offlineSatelliteApplied = false
                return@LaunchedEffect
            }
            if (offlineSatelliteApplied || camera == null) return@LaunchedEffect
            val satelliteActive =
                settings.mapLayer == "satellite" ||
                    (settings.overlayEnabled && MapStyles.satelliteByLayer(settings.overlayLayer) != null)
            if (!satelliteActive) return@LaunchedEffect
            val here = camera ?: return@LaunchedEffect
            val local =
                UserMaps.styles.firstOrNull { style ->
                    val b = style.bounds ?: return@firstOrNull false
                    style.id.contains("satellite", ignoreCase = true) &&
                        here.lat in b[1]..b[3] &&
                        here.lon in b[0]..b[2] &&
                        here.zoom >= style.minZoom
                }
            if (local == null) {
                offlineSatelliteApplied = true
                message = offlineSatelliteMissing
                return@LaunchedEffect
            }
            offlineSatelliteApplied = true
            onSettingsChange(settings.copy(mapLayer = "base", mapStyle = local.id, overlayEnabled = false))
            message = offlineSatellitePrefix + local.titleRu
        }
        var recenter by remember { mutableStateOf(0) }
        var handledLocate by remember { mutableStateOf(0L) }
        // Debug zoom badge: appears when the zoom changes (or the centre moves, if enabled),
        // then hides itself 3 s after the last change.
        val badgeKey: Any? = if (settings.debugCenterBadge) camera else camera?.zoom
        LaunchedEffect(badgeKey, settings.debugZoomBadge, settings.debugCenterBadge) {
            val c = camera
            if (c == null || !settings.debugZoomBadge) {
                debugBadgeText = null
                return@LaunchedEffect
            }
            debugBadgeText =
                buildString {
                    append(formatZoom(c.zoom))
                    if (settings.debugCenterBadge) {
                        append(" · ")
                        append(formatCenter(c.lat, c.lon))
                    }
                }
            delay(3000)
            if (camera == c) debugBadgeText = null
        }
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
        var sunsetAzimuthDeg by remember { mutableStateOf<Double?>(null) }
        var hillshadeTiles by remember { mutableStateOf(emptyList<HillshadeTile>()) }
        var slopeTiles by remember { mutableStateOf(emptyList<HillshadeTile>()) }
        MapTerrainEffects(
            currentGeo = currentGeo,
            hillshadeKey = hillshadeKey,
            demStore = demStore,
            hillshadeOpacity = settings.hillshadeOpacity,
            slopeOverlay = settings.slopeOverlay,
            showSunsetAzimuth = settings.showSunsetAzimuth,
            onSunsetAzimuth = { sunsetAzimuthDeg = it },
            onHillshadeTiles = { hillshadeTiles = it },
            onSlopeTiles = { slopeTiles = it },
        )
        val areaDownloadProgressPrefix = tr("Загрузка карт: ", "Downloading maps: ")
        val areaDownloadDoneMessage = tr("Область сохранена для офлайн-просмотра.", "Area saved for offline viewing.")
        val areaDownloadFailedMessage = tr("Не удалось загрузить область.", "Could not download the area.")
        val locationVisible =
            currentGeo != null &&
                camera != null &&
                run {
                    val c = camera ?: return@run false
                    val metersPerPx = 156543.03392 * cos(c.lat * PI / 180.0) / 2.0.pow(c.zoom)
                    val radiusPx = with(density) { minOf(maxWidth, maxHeight).toPx() } / 2.0
                    distanceMeters(currentGeo, GeoPoint(c.lat, c.lon)) < metersPerPx * radiusPx * 0.85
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

        val downloadPoiHere =
            rememberPoiDownload(
                scope = routeScope,
                camera = camera,
                currentGeo = currentGeo,
                busyNow = { poiBusy },
                onBusy = { poiBusy = it },
                onVersion = { poiVersion++ },
                onMessage = { message = it },
            )
        MapDataEffects(
            currentGeo = currentGeo,
            camera = camera,
            recorderLastPoint = recorder.points.lastOrNull()?.let { GeoPoint(it.lat, it.lon) },
            areaDownload = areaDownload,
            poiAutoLoad = latestSettings.poiAutoLoad,
            poiFetchTick = poiFetchTick,
            photoFetchTick = photoFetchTick,
            zonesFetchTick = zonesFetchTick,
            roadSearchTick = roadSearchTick,
            onPoiDownload = { downloadPoiHere() },
            onAddPoint = onAddPoint,
            onPhotoBusy = { photoFetchBusy = it },
            onZonesBusy = { zonesFetchBusy = it },
            onRoadBusy = { roadSearchBusy = it },
            onZonesReload = { localZonesReload++ },
            onMessage = { message = it },
            onRouteToRoad = { from, road ->
                route.from = from
                route.to = road
                buildRoute(from, road)
            },
        )
        CameraPersistenceEffect(camera) { c ->
            changeSettings(latestSettings.copy(mapCenterLat = c.lat, mapCenterLon = c.lon, mapZoom = c.zoom))
        }
        PlatformMap(
            modifier = Modifier.fillMaxSize(),
            currentLocation = currentGeo,
            trackPoints = recorder.points,
            waypoints = visiblePoints,
            routePoints = route.result?.takeIf { it.ok }?.points ?: emptyList(),
            routeSections = route.result?.takeIf { it.ok }?.sections ?: emptyList(),
            shownTrackPoints = if (shownTrack != null) shownRoutePoints else emptyList(),
            shownTrackGaps = if (shownTrack != null) shownTrackGaps else emptyList(),
            shownTrackGrades = shownTrackGrades,
            routeStops =
                if (route.result != null || route.sheetOpen || route.pickTarget != null) {
                    listOfNotNull(route.from) + route.via + listOfNotNull(route.to)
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
            showPeaks = settings.debugShowPeaks,
            peaksMinZoom = settings.debugPeaksMinZoom,
            peaksRefreshKey = settings.peaksRefreshKey,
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
            planFrom = route.from,
            planTo = route.to,
            planVia = route.via + listOfNotNull(route.pendingPoint),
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
                val target = route.pickTarget
                if (target != null) {
                    val point = GeoPoint(wp.lat, wp.lon, wp.altitude)
                    when (target) {
                        RouteTarget.FROM -> route.from = point
                        RouteTarget.TO -> route.to = point
                    }
                    route.pickTarget = null
                    route.sheetOpen = true
                } else {
                    selectedWaypoint = wp
                }
            },
            onTap = { point ->
                transientHint = null
                val target = route.pickTarget
                if (target == null) {
                    selectedWaypoint = null
                    if (route.from != null) {
                        // A route is being planned: ask whether the tap is the finish or a via.
                        route.pendingPoint = point
                    } else if (route.to != null || route.via.isNotEmpty()) {
                        // A half-built plan (finish without start): the tap is probably the start.
                        route.pendingStart = point
                    } else if (!PlatformInfo.isDesktop) {
                        // A plain tap opens the place card instead of instantly creating a
                        // point: with thousands of imported points a tap next to a marker
                        // used to add a stray waypoint. Creation lives in the card.
                        secondaryMenu = SecondaryMenu(point, androidx.compose.ui.geometry.Offset.Zero)
                    }
                } else {
                    when (target) {
                        RouteTarget.FROM -> route.from = point
                        RouteTarget.TO -> route.to = point
                    }
                    route.pickTarget = null
                    route.sheetOpen = true
                }
            },
            onSecondaryTap = { point, offset ->
                selectedWaypoint = null
                secondaryMenu = SecondaryMenu(point, offset)
            },
        )

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            // Small self-hiding hint (no dialog): disappears on its own or on the next interaction.
            transientHint?.let { MapHintChip(it) }
            voiceHint?.let { MapHintChip(it) }
            debugBadgeText?.let {
                ZoomDebugChip(
                    it,
                    Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                )
            }
            if (showDeveloper) {
                DeveloperDialog(
                    settings = settings,
                    onSettingsChange = onSettingsChange,
                    zoom = camera?.zoom,
                    center = camera,
                    onDismiss = { showDeveloper = false },
                )
            }
            WaypointCompassChip(
                target = navTarget.value,
                currentGeo = currentGeo,
                heading = heading,
                onClose = { navTarget.value = null },
            )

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
                    route.from = it
                    route.result = null
                    route.trailWarning = null
                    transientHint = nextPointHint
                },
                onRouteTo = {
                    route.to = it
                    route.result = null
                    route.trailWarning = null
                    route.pickTarget = null
                    route.sheetOpen = true
                },
                onRouteHere = { point ->
                    val from = route.from ?: currentGeo
                    if (from == null) {
                        message = noFixMessage
                    } else {
                        route.from = from
                        route.to = point
                        route.result = null
                        route.trailWarning = null
                        route.pickTarget = null
                        route.sheetOpen = true
                    }
                },
                onVia = { point ->
                    route.via = route.via + point
                    route.result = null
                    route.trailWarning = null
                    val from = route.from ?: currentGeo
                    val to = route.to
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

            MapPickPointHint(route.pickTarget)
            if (layoutEdit) {
                MapLayoutBanner(
                    onReset = {
                        liveGroupOffsets.clear()
                        onSettingsChange(settings.copy(controlOffsets = emptyMap()))
                    },
                    onDone = {
                        layoutEdit = false
                        liveGroupOffsets.clear()
                    },
                )
            }

            MapTopCluster(
                settings = settings,
                onSettingsChange = onSettingsChange,
                layoutEdit = layoutEdit,
                liveGroupOffsets = liveGroupOffsets,
                onControlMoved = ::onControlMoved,
                controlSize = controlSize,
                controlSpacing = controlSpacing,
                compact = compact,
                points = points,
                poiVersion = poiVersion,
                onShowPoiTypes = { showPoiTypes = true },
                showLayers = showLayers,
                onShowLayers = { showLayers = it },
                showSearch = showSearch,
                onShowSearch = { showSearch = it },
                onGo = {
                    gotoTarget = it
                    gotoKey++
                },
            )

            // Shared caption: the В«РњР°СЂС€СЂСѓС‚В» control and the route card below.
            val routeLabel = tr("Маршрут", "Route")
            MapControlStack(
                settings = settings,
                onSettingsChange = onSettingsChange,
                recording = recorder.recording,
                paused = recorder.paused,
                pointCount = recorder.points.size,
                routeActive = route.result?.ok == true,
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
                onOpenRouteTracks = { showRouteTracks = true },
                onOrientationReset = { orientationReset++ },
                onRecenter = { recenter++ },
                onShowMenuChange = { open ->
                    showMenu = open
                    // The menu is a new intent: drop any half-finished "pick a point" mode.
                    if (open) route.pickTarget = null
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
                onVoicePress = {
                    if (PlatformInfo.isDesktop) {
                        showVoiceText = true
                    } else if (!voiceListening) {
                        voiceListening = true
                        PlatformFeedback.beepStart()
                        PlatformSpeech.start(
                            language = if (settings.language == "en") "en-US" else "ru-RU",
                            onResult = { text ->
                                voiceListening = false
                                PlatformFeedback.beepEnd()
                                executeVoiceCommand(text)
                            },
                            onError = { error ->
                                voiceListening = false
                                PlatformFeedback.beepEnd()
                                voiceHint = error
                            },
                        )
                    }
                },
                onVoiceRelease = {
                    if (!PlatformInfo.isDesktop && voiceListening) PlatformSpeech.stop()
                },
                onVoiceTraining = { showVoiceTraining = true },
                onDeveloper = { showDeveloper = true },
            )

            // Bottom info
            val advisorProfileLabel =
                TransportProfile.byId(route.profile).let { tr(it.titleRu, it.titleEn) }
            MapBottomInfoColumn(
                settings = settings,
                current = current,
                traveledMeters = recorder.distanceMeters,
                wide = wide,
                panelMaxHeight = panelMaxHeight,
                routeLabel = routeLabel,
                routeResult = route.result,
                routeProfileId = route.profile,
                routeCollapsed = routeCollapsed,
                onRouteCollapsedChange = { routeCollapsed = it },
                fuelText = fuelText,
                onClearRoute = { clearRoute() },
                onRouteSettings = {
                    route.pickTarget = null
                    route.sheetOpen = true
                },
                onSaveRoute = { route.nameFor = it },
                onAdvisor = { result -> openAdvisor(result, advisorProfileLabel) },
                onFollowRoute = { result ->
                    onShowTrack(
                        planOf(result, defaultPlanName()),
                        true,
                        ru.azimut.app.core.routing
                            .FollowSetup(),
                    )
                    route.result = null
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

    MapRecordingDialogs(
        settings = settings,
        onSettingsChange = onSettingsChange,
        showStart = showStartRecording,
        continueCandidate = continueCandidate,
        showStop = showStopRecording,
        onStart = {
            showStartRecording = false
            startRecordingOrExplain()
        },
        onContinue = { last ->
            continueCandidate = null
            startRecordingOrExplain(last)
        },
        onNew = {
            continueCandidate = null
            showStartRecording = true
        },
        onDismissStart = { showStartRecording = false },
        onDismissContinue = { continueCandidate = null },
        onDismissStop = { showStopRecording = false },
    )

    MapPointDialogs(
        settings = settings,
        picked = picked,
        waypointName = waypointName,
        selectedWaypoint = selectedWaypoint,
        onAddPoint = onAddPoint,
        onDismissPicked = { picked = null },
        onSaved = { message = waypointSavedMessage },
        onDeletePoint = { wp ->
            onDeletePoint(wp)
            selectedWaypoint = null
        },
        onNavigate = { wp ->
            navTarget.value = wp
            selectedWaypoint = null
        },
        onDismissWaypoint = { selectedWaypoint = null },
    )

    if (showVoiceTraining) {
        VoiceTrainingDialog(
            onDismiss = { showVoiceTraining = false },
            onSave = { phrase, command ->
                val next = voiceAliases + (VoiceCommands.normalize(phrase) to command.name)
                voiceAliases = next
                ru.azimut.app.core.ai.VoiceAliases
                    .save(next)
            },
        )
    }

    if (showVoiceText) {
        VoiceCommandTextDialog(
            onDismiss = { showVoiceText = false },
            onSubmit = { executeVoiceCommand(it) },
        )
    }

    if (showAdvisor) {
        AdvisorDialog(
            text = advisorText,
            source = advisorSource,
            failure = advisorFailure,
            loading = advisorLoading,
            onDismiss = { showAdvisor = false },
        )
    }

    if (exitArmed) ExitHintOverlay(exitHint)
    message?.let { text ->
        if (!(exitArmed && text == exitHint)) MessageDialog(text) { message = null }
    }

    MapPlanSaveHost(
        result = route.nameFor,
        defaultName = defaultPlanName(),
        onDismiss = { route.nameFor = null },
        onSave = { name ->
            val result = route.nameFor ?: return@MapPlanSaveHost
            routeScope.launch {
                val saveResult = onSavePlan(planOf(result, name))
                route.nameFor = null
                message =
                    saveResult.fold(
                        onSuccess = { planSavedMessage },
                        onFailure = { planSaveErrorMessage + (it.message ?: it.toString()) },
                    )
            }
        },
        onExport = { name ->
            val result = route.nameFor ?: return@MapPlanSaveHost
            val plan = planOf(result, name)
            route.nameFor = null
            routeScope.launch {
                onSavePlan(plan).onFailure { message = planSaveErrorMessage + (it.message ?: it.toString()) }
                val content = withContext(Dispatchers.Default) { Gpx.writeTrack(plan) }
                saveGpx(gpxFileName(name), content)
            }
        },
    )

    MapPoiTypesHost(
        visible = showPoiTypes,
        settings = settings,
        counts = poiTypeCounts,
        onSettingsChange = onSettingsChange,
        onDismiss = { showPoiTypes = false },
    )

    MapExitHereHost(
        visible = showExit,
        settings = settings,
        currentGeo = currentGeo,
        lastTrackPoint = recorder.points.lastOrNull()?.let { GeoPoint(it.lat, it.lon) },
        roadSearchBusy = roadSearchBusy,
        onPick = { target ->
            val from = currentGeo
            if (from == null) {
                message = noFixMessage
            } else {
                route.from = from
                route.to = target
                buildRoute(from, target)
            }
        },
        onFindRoad = { roadSearchTick++ },
        onDismiss = { showExit = false },
    )

    MapRouteDialogs(
        pendingPoint = route.pendingPoint,
        finishSet = route.to != null,
        pendingStart = route.pendingStart,
        trailWarning = route.trailWarning,
        onHere = { point ->
            route.to = point
            route.pendingPoint = null
            route.sheetOpen = true
        },
        onVia = { point ->
            route.via = route.via + point
            route.pendingPoint = null
            val start = route.from ?: currentGeo
            val finish = route.to
            if (start != null && finish != null) {
                buildRoute(start, finish)
            } else {
                transientHint = viaWaitingHint
            }
        },
        onStart = { point ->
            route.from = point
            route.pendingStart = null
            route.sheetOpen = true
        },
        onDismissPoint = { route.pendingPoint = null },
        onDismissStart = { route.pendingStart = null },
        onDismissTrailWarning = { route.trailWarning = null },
        onAvoidTrails = {
            route.trailWarning = null
            val from = route.from
            val to = route.to
            if (from != null && to != null) {
                // Same endpoints, but the router is told to stay on roads: an instant
                // alternative for a track that looks impassable.
                message = avoidTrailsMessage
                route.avoidTrails = true
                buildRoute(from, to)
            }
        },
    )

    MapRouteSheetHost(
        route = route,
        settings = settings,
        onSettingsChange = onSettingsChange,
        currentGeo = currentGeo,
        missingSegmentCount = missingSegmentsFor(route, currentGeo),
        onBuild = { start, finish -> buildRoute(start, finish) },
        onClear = { clearRoute() },
        onDownloadSegments = { downloadRoutingData() },
    )

    if (showButtonsDialog) {
        MapButtonsDialog(
            settings = settings,
            onSettingsChange = onSettingsChange,
            onDismiss = { showButtonsDialog = false },
        )
    }

    fun requestAreaData() {
        val center =
            currentGeo
                ?: settings.mapCenterLat?.let { lat -> GeoPoint(lat, settings.mapCenterLon ?: lat) }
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

    if (areaDataDialog) {
        MapAreaDataDialog(
            settings = settings,
            onSettingsChange = onSettingsChange,
            onRequestData = ::requestAreaData,
            onPoiFetch = { poiFetchTick++ },
            onPhotoFetch = { photoFetchTick++ },
            onZonesFetch = { zonesFetchTick++ },
            photoFetchBusy = photoFetchBusy,
            zonesFetchBusy = zonesFetchBusy,
            onDismiss = { areaDataDialog = false },
        )
    }

    RouteTracksSheet(
        visible = showRouteTracks,
        routeActive = route.result?.ok == true,
        tracksShown = backgroundTracks.isNotEmpty() || shownTrack != null,
        onRoute = {
            showRouteTracks = false
            // The route sheet is the only route entry: no separate dialog or screen.
            route.sheetOpen = true
            // A stale "pick a point" mode must not survive entering the scenario.
            route.pickTarget = null
            secondaryMenu = null
        },
        onTracks = {
            showRouteTracks = false
            showTrackPicker = true
        },
        onDismiss = { showRouteTracks = false },
    )

    MapTrackPickerHost(
        visible = showTrackPicker,
        summaries = trackSummaries,
        shownTrack = shownTrack,
        backgroundTracks = backgroundTracks,
        colors = settings.trackColors,
        onToggle = onToggleTrackId,
        onColor = onSetTrackColor,
        onClearAll = onClearShownTracks,
        onDismiss = { showTrackPicker = false },
    )
}
