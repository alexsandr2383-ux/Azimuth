package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Mic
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
    /** Voice command button, placed left of the menu; null hides it. Press and release (PTT). */
    onVoicePress: (() -> Unit)? = null,
    onVoiceRelease: (() -> Unit)? = null,
    /** Menu row that opens the voice-command training dialog. */
    onVoiceTraining: (() -> Unit)? = null,
    /** Menu row that opens the developer tools dialog. */
    onDeveloper: (() -> Unit)? = null,
    onOpenJournal: () -> Unit,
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
    // No height cap and no scrolling: a cap made the Column measure the last buttons with zero
    // space (they vanished in landscape), while scrolling clipped a button the user had moved
    // outside the rail. The strip is short enough to fit any phone in portrait or landscape.
    if ("rail" !in hiddenControls) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 10.dp, end = 10.dp, bottom = 10.dp)
                    .gestureBarrier(),
            verticalArrangement = Arrangement.spacedBy(controlSpacing),
            horizontalAlignment = Alignment.End,
        ) {
            HoverTooltip(if (recording) stopRecordingTooltip else startRecordingTooltip) {
                FilledIconButton(
                    // In layout-edit mode the button must not swallow the drag.
                    onClick = { if (!editLayout) onRecPressed() },
                    modifier =
                        controlDragModifier("rec", editLayout, controlOffsets, onControlOffset)
                            .size(recordSize)
                            .shadow(4.dp, MapButtonShape),
                    shape = MapButtonShape,
                    colors =
                        IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (recording) MapRecordRed.copy(alpha = 0.75f) else MapPanelColor.copy(alpha = 0.6f),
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
                    modifier = controlDragModifier("pause", editLayout, controlOffsets, onControlOffset),
                    dragMode = editLayout,
                ) { TrackRecorder.setPaused(!paused) }
            }

            MapControl(
                Icons.Filled.Route,
                routeLabel,
                routeActive,
                size = controlSize,
                modifier = controlDragModifier("route", editLayout, controlOffsets, onControlOffset),
                dragMode = editLayout,
            ) { onOpenRoute() }

            MapControl(
                Icons.Filled.Explore,
                orientationLabel(orientation),
                orientation == "course",
                iconRotation = -mapBearing,
                size = controlSize,
                modifier = controlDragModifier("orientation", editLayout, controlOffsets, onControlOffset),
                dragMode = editLayout,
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
                // Windows: keep clear of the taskbar when the window is maximised; Android needs
                // only a small margin because navigationBarsPadding already covers the gesture bar.
                .padding(end = 10.dp, bottom = if (PlatformInfo.isDesktop) 40.dp else 10.dp)
                .gestureBarrier(),
        verticalArrangement = Arrangement.spacedBy(controlSpacing),
        horizontalAlignment = Alignment.End,
    ) {
        if ("recenter" !in hiddenControls && currentGeo != null && camera != null) {
            MapControl(
                Icons.Filled.MyLocation,
                tr("К текущему местоположению", "Back to location"),
                size = controlSize,
                modifier = controlDragModifier("recenter", editLayout, controlOffsets, onControlOffset),
                dragMode = editLayout,
            ) { onRecenter() }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(controlSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onVoicePress != null && "voice" !in hiddenControls) {
                MapControl(
                    Icons.Filled.Mic,
                    tr("Голосовая команда (удерживать)", "Voice command (hold)"),
                    size = controlSize,
                    modifier = controlDragModifier("voice", editLayout, controlOffsets, onControlOffset),
                    dragMode = editLayout,
                    onPress = onVoicePress,
                    onRelease = onVoiceRelease,
                ) {}
            }
            MapControl(
                Icons.Filled.Menu,
                tr("Меню", "Menu"),
                size = controlSize,
                modifier = controlDragModifier("menu", editLayout, controlOffsets, onControlOffset),
                dragMode = editLayout,
                onLongPress = onToggleLayoutEdit,
            ) { onShowMenuChange(true) }
        }
        if (showMenu) {
            MapMenuSheet(
                onDismiss = { onShowMenuChange(false) },
                onJournal = {
                    onShowMenuChange(false)
                    onOpenJournal()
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
                onVoiceTraining =
                    onVoiceTraining?.let { open ->
                        {
                            onShowMenuChange(false)
                            open()
                        }
                    },
                onDeveloper =
                    onDeveloper?.let { open ->
                        {
                            onShowMenuChange(false)
                            open()
                        }
                    },
                onVoiceNote = onVoiceNote,
                onCorridor = onCorridor,
            )
        }
    }
}
