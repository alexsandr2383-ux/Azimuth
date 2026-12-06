package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.location.TrackRecorder
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.platform.PlatformInfo
import ru.azimut.app.ui.components.HoverTooltip
import ru.azimut.app.ui.map.MapCamera
import ru.azimut.app.ui.tr

/**
 * Right-hand map overlays: the REC/pause/route/orientation rail in the middle-right
 * corner and the «back to location»/«Меню» pair in the bottom-right corner, including
 * the menu sheet. Both strips swallow taps so misses hit nothing.
 *
 * All state lives in `MapScreen`; the callbacks only report what the user pressed.
 */
@Composable
internal fun BoxScope.MapControlStack(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    recording: Boolean,
    paused: Boolean,
    pointCount: Int,
    routeActive: Boolean,
    tracksShown: Boolean,
    orientation: String,
    mapBearing: Float,
    cameraBearing: Float?,
    currentGeo: GeoPoint?,
    camera: MapCamera?,
    showMenu: Boolean,
    routeLabel: String,
    controlSize: Dp,
    controlSpacing: Dp,
    recordSize: Dp,
    compact: Boolean,
    screenHeight: Dp,
    onRecPressed: () -> Unit,
    onOpenRoute: () -> Unit,
    onOrientationReset: () -> Unit,
    onRecenter: () -> Unit,
    onShowMenuChange: (Boolean) -> Unit,
    onOpenJournal: () -> Unit,
    onOpenPlanner: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenTools: (() -> Unit)?,
    onDownloadPoi: () -> Unit,
    onDownloadArea: () -> Unit,
    onSaveBase: () -> Unit,
    onToggleTracks: () -> Unit,
    onFetchAreaData: (() -> Unit)? = null,
    onButtonsLayout: () -> Unit = {},
    /** Buttons the user hid in «Кнопки на экране». */
    hiddenControls: Set<String> = emptySet(),
    /** Long press on Menu turns on free placement of the buttons. */
    editLayout: Boolean = false,
    controlOffsets: Map<String, String> = emptyMap(),
    onControlOffset: (String, Float, Float) -> Unit = { _, _, _ -> },
    onToggleLayoutEdit: () -> Unit = {},
    onVoiceNote: (() -> Unit)? = null,
    onCorridor: (() -> Unit)? = null,
    onExitHere: () -> Unit,
) {
    val startRecordingTooltip = tr("Начать запись трека (Ctrl+R)", "Start track recording (Ctrl+R)")
    val stopRecordingTooltip = tr("Остановить запись трека (Ctrl+R)", "Stop track recording (Ctrl+R)")

    // Right side controls; the strip swallows taps so misses hit nothing.
    // In landscape (~390 dp high) the centred strip used to run into «Поиск» above and
    // the menu button below. Keep it between those corners and scroll when it does not
    // fit, so the buttons never overlap whatever the screen height is.
    val railReserve = controlSize * 2 + controlSpacing + 16.dp
    val railMaxHeight = (screenHeight - railReserve * 2).coerceAtLeast(controlSize * 2 + controlSpacing)
    if ("rail" !in hiddenControls) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .heightIn(max = railMaxHeight)
                    .padding(top = 10.dp, end = 10.dp, bottom = 10.dp)
                    .then(if (editLayout) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    .gestureBarrier(),
            verticalArrangement = Arrangement.spacedBy(controlSpacing),
            horizontalAlignment = Alignment.End,
        ) {
            HoverTooltip(if (recording) stopRecordingTooltip else startRecordingTooltip) {
                FilledIconButton(
                    onClick = { onRecPressed() },
                    modifier =
                        controlDragModifier("rec", editLayout, controlOffsets, onControlOffset)
                            .size(recordSize)
                            .shadow(4.dp, MapButtonShape),
                    shape = MapButtonShape,
                    colors =
                        IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (recording) MapRecordRed.copy(alpha = 0.88f) else MapPanelColor.copy(alpha = 0.82f),
                            contentColor = if (recording) Color.White else MapPanelContent,
                        ),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (recording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                            contentDescription = if (recording) tr("Остановить", "Stop") else tr("Записать", "Record"),
                            tint = if (recording) Color.White else MapRecordRed,
                            modifier = Modifier.size(if (compact) 20.dp else 24.dp),
                        )
                        Text(
                            if (recording) "STOP" else "REC",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (recording) {
                MapControl(
                    Icons.Filled.Pause,
                    if (paused) {
                        tr("Продолжить запись", "Resume recording")
                    } else {
                        tr("Пауза записи", "Pause recording")
                    },
                    paused,
                    size = controlSize,
                    dragMode = editLayout,
                    modifier = controlDragModifier("pause", editLayout, controlOffsets, onControlOffset),
                ) { TrackRecorder.setPaused(!paused) }
            }

            MapControl(
                Icons.Filled.Route,
                routeLabel,
                routeActive,
                size = controlSize,
                dragMode = editLayout,
                modifier = controlDragModifier("route", editLayout, controlOffsets, onControlOffset),
            ) { onOpenRoute() }

            MapControl(
                Icons.Filled.Explore,
                orientationLabel(orientation),
                orientation == "course",
                iconRotation = -mapBearing,
                size = controlSize,
                dragMode = editLayout,
                modifier = controlDragModifier("orientation", editLayout, controlOffsets, onControlOffset),
            ) {
                // A manual rotation is corrected first; the next tap switches the mode.
                val actual = cameraBearing
                val manualRotation =
                    actual != null &&
                        ((actual - mapBearing + 540f) % 360f - 180f).let { it > 3f || it < -3f }
                if (manualRotation) {
                    onOrientationReset()
                } else {
                    onSettingsChange(
                        settings.copy(orientationMode = if (orientation == "course") "north" else "course"),
                    )
                }
            }
        }
    }

    // Bottom-right: back to my location, Menu right under it.
    Column(
        modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 10.dp, bottom = 10.dp)
                .gestureBarrier(),
        verticalArrangement = Arrangement.spacedBy(controlSpacing),
        horizontalAlignment = Alignment.End,
    ) {
        if ("recenter" !in hiddenControls && currentGeo != null && camera != null) {
            MapControl(
                Icons.Filled.MyLocation,
                tr("К текущему местоположению", "Back to location"),
                size = controlSize,
                dragMode = editLayout,
                modifier = controlDragModifier("recenter", editLayout, controlOffsets, onControlOffset),
            ) { onRecenter() }
        }
        MapControl(
            Icons.Filled.Menu,
            tr("Меню", "Menu"),
            size = controlSize,
            dragMode = editLayout,
            modifier = controlDragModifier("menu", editLayout, controlOffsets, onControlOffset),
            onLongPress = onToggleLayoutEdit,
        ) { onShowMenuChange(true) }
        if (showMenu) {
            MapMenuSheet(
                onDismiss = { onShowMenuChange(false) },
                onJournal = {
                    onShowMenuChange(false)
                    onOpenJournal()
                },
                onPlanRoute = {
                    onShowMenuChange(false)
                    onOpenPlanner()
                },
                onSettings = {
                    onShowMenuChange(false)
                    onOpenSettings()
                },
                onHelp = {
                    onShowMenuChange(false)
                    onOpenHelp()
                },
                menuOffsetX = settings.menuOffsetX,
                menuOffsetY = settings.menuOffsetY,
                onMenuOffsetChange = { x, y ->
                    onSettingsChange(settings.copy(menuOffsetX = x, menuOffsetY = y))
                },
                onTools =
                    onOpenTools?.let { open ->
                        (
                            {
                                onShowMenuChange(false)
                                open()
                            }
                        )
                    },
                onDownloadPoi = {
                    onShowMenuChange(false)
                    onDownloadPoi()
                },
                onDownloadArea =
                    if (PlatformInfo.isDesktop) {
                        null
                    } else {
                        (
                            {
                                onShowMenuChange(false)
                                onDownloadArea()
                            }
                        )
                    },
                baseSet = settings.basePoint != null,
                baseDistanceText =
                    currentGeo?.let { here ->
                        settings.basePoint?.let { base -> formatDistance(distanceMeters(here, base)) }
                    },
                onSaveBase = {
                    onShowMenuChange(false)
                    onSaveBase()
                },
                susaninOn = settings.susaninEnabled,
                onToggleSusanin = {
                    val next = !settings.susaninEnabled
                    onSettingsChange(settings.copy(susaninEnabled = next))
                    TrackRecorder.setSusanin(next)
                },
                onExitHere =
                    if (settings.susaninEnabled) {
                        (
                            {
                                onShowMenuChange(false)
                                onExitHere()
                            }
                        )
                    } else {
                        null
                    },
                recording = recording,
                pointCount = pointCount,
                poisShown = settings.showPois,
                onTogglePois = { onSettingsChange(settings.copy(showPois = !settings.showPois)) },
                // A track followed from the journal also counts as "tracks shown":
                // without it the menu claimed "hidden" and the tap turned everything on.
                tracksShown = tracksShown,
                onToggleTracks = onToggleTracks,
                slopeOn = settings.slopeOverlay,
                onToggleSlope = { onSettingsChange(settings.copy(slopeOverlay = !settings.slopeOverlay)) },
                onFetchAreaData = onFetchAreaData,
                onButtonsLayout = onButtonsLayout,
                onVoiceNote = onVoiceNote,
                onCorridor = onCorridor,
            )
        }
    }
}
