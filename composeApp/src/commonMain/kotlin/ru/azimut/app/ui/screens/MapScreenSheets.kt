package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackSummary
import ru.azimut.app.core.routing.RouteData
import ru.azimut.app.core.routing.RouteError
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.ui.tr

/** Route settings sheet: mirrors [RoutePlanState] edits back into the holder. */
@Composable
internal fun MapRouteSheetHost(
    route: RoutePlanState,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    currentGeo: GeoPoint?,
    missingSegmentCount: Int,
    onBuild: (GeoPoint, GeoPoint) -> Unit,
    onClear: () -> Unit,
    onDownloadSegments: () -> Unit,
) {
    if (!route.sheetOpen) return
    RouteSetupSheet(
        profileId = route.profile,
        onProfile = {
            route.profile = it
            route.result = null
        },
        avoidTrails = route.avoidTrails,
        onAvoidTrails = {
            route.avoidTrails = it
            route.result = null
        },
        susanin = settings.susaninEnabled,
        onSusanin = { onSettingsChange(settings.copy(susaninEnabled = it)) },
        vias = route.via,
        onRemoveVia = { index ->
            route.via = route.via.filterIndexed { i, _ -> i != index }
            route.result = null
        },
        from = route.from ?: currentGeo,
        to = route.to,
        canUseCurrent = currentGeo != null,
        onFromCurrent = { currentGeo?.let { route.from = it } },
        onFromPick = {
            route.pickTarget = RouteTarget.FROM
            route.sheetOpen = false
        },
        onToCurrent = { currentGeo?.let { route.to = it } },
        onToPick = {
            route.pickTarget = RouteTarget.TO
            route.sheetOpen = false
        },
        onSwap = {
            val from = route.from
            route.from = route.to
            route.to = from
            route.via = route.via.reversed()
        },
        busy = route.busy,
        result = route.result,
        missingSegmentCount = missingSegmentCount,
        segmentsProgress = route.segmentsProgress,
        onDownloadSegments = onDownloadSegments,
        onBuild = {
            val start = route.from ?: currentGeo
            val finish = route.to
            if (start != null && finish != null) onBuild(start, finish)
        },
        onClear = {
            onClear()
            route.sheetOpen = false
        },
        onDismiss = {
            route.sheetOpen = false
            route.pickTarget = null
        },
    )
}

/** Missing BRouter segments for the current draft, if the last build failed on data. */
internal fun missingSegmentsFor(
    route: RoutePlanState,
    currentGeo: GeoPoint?,
): Int {
    val start = route.from ?: currentGeo
    val finish = route.to
    if (route.result?.error != RouteError.NO_SEGMENTS || start == null || finish == null) return 0
    return RouteData.missingSegments(listOf(start) + route.via + listOf(finish)).size
}

/** «Выйти отсюда»: base, rally point and the last recorded point with distances. */
@Composable
internal fun MapExitHereHost(
    visible: Boolean,
    settings: AppSettings,
    currentGeo: GeoPoint?,
    lastTrackPoint: GeoPoint?,
    roadSearchBusy: Boolean,
    onPick: (GeoPoint) -> Unit,
    onFindRoad: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    fun distanceText(point: GeoPoint): String? =
        currentGeo
            ?.let {
                ru.azimut.app.core.model
                    .distanceMeters(it, point)
            }?.let {
                ru.azimut.app.core.model
                    .formatDistance(it)
            }
    val targets =
        buildList {
            settings.basePoint?.let { point ->
                add(Triple(tr("База", "Base"), point, distanceText(point)))
            }
            settings.rallyPoint?.let { point ->
                add(Triple(tr("Точка сбора", "Rally point"), point, distanceText(point)))
            }
            lastTrackPoint?.let { point ->
                add(Triple(tr("Последняя точка трека", "Last track point"), point, distanceText(point)))
            }
        }
    ExitHereDialog(
        targets = targets,
        onPick = onPick,
        onFindRoad = if (roadSearchBusy) null else onFindRoad,
        onDismiss = onDismiss,
    )
}

/** POI type filter dialog. */
@Composable
internal fun MapPoiTypesHost(
    visible: Boolean,
    settings: AppSettings,
    counts: Map<String, Int>,
    onSettingsChange: (AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    PoiTypesDialog(
        selected = settings.poiTypes,
        counts = counts,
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
        onDismiss = onDismiss,
    )
}

/** Journal tracks picker: which tracks are drawn and in which colour. */
@Composable
internal fun MapTrackPickerHost(
    visible: Boolean,
    summaries: List<TrackSummary>,
    shownTrack: Track?,
    backgroundTracks: List<Track>,
    colors: Map<String, String>,
    onToggle: (String, Boolean) -> Unit,
    onColor: (String, String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    TrackPickerSheet(
        tracks = summaries,
        shownIds =
            buildSet {
                shownTrack?.let { add(it.id) }
                backgroundTracks.forEach { add(it.id) }
            },
        colors = colors,
        onToggle = onToggle,
        onColor = onColor,
        onClearAll = onClearAll,
        onDismiss = onDismiss,
    )
}

/** Delay for the save dialog to compute the default name once per result. */
@Composable
internal fun MapPlanSaveHost(
    result: RouteResult?,
    defaultName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onExport: (String) -> Unit,
) {
    result ?: return
    PlanSaveDialog(
        defaultName = androidx.compose.runtime.remember(result) { defaultName },
        onDismiss = onDismiss,
        onSave = onSave,
        onExport = onExport,
    )
}
