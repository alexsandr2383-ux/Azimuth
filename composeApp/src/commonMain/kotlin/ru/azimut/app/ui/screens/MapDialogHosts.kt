package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import ru.azimut.app.core.location.RecordingControl
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.Waypoint
import kotlin.time.Clock

/** Start / continue / stop recording dialogs. */
@Composable
internal fun MapRecordingDialogs(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    showStart: Boolean,
    continueCandidate: Track?,
    showStop: Boolean,
    onStart: () -> Unit,
    onContinue: (Track) -> Unit,
    onNew: () -> Unit,
    onDismissStart: () -> Unit,
    onDismissContinue: () -> Unit,
    onDismissStop: () -> Unit,
) {
    if (showStart) {
        StartRecordingDialog(
            settings = settings,
            onSettingsChange = onSettingsChange,
            onStart = onStart,
            onDismiss = onDismissStart,
        )
    }
    continueCandidate?.let { last ->
        ContinueOrNewDialog(
            lastTrackName = last.name,
            onContinue = { onContinue(last) },
            onNew = onNew,
            onDismiss = onDismissContinue,
        )
    }
    if (showStop) {
        StopRecordingDialog(
            onStop = {
                RecordingControl.stop()
                onDismissStop()
            },
            onDismiss = onDismissStop,
        )
    }
}

/** New point at the picked spot and the card of a tapped saved point. */
@Composable
internal fun MapPointDialogs(
    settings: AppSettings,
    picked: GeoPoint?,
    waypointName: String,
    selectedWaypoint: Waypoint?,
    onAddPoint: (Waypoint) -> Unit,
    onDismissPicked: () -> Unit,
    onSaved: () -> Unit,
    onDeletePoint: (Waypoint) -> Unit,
    onNavigate: (Waypoint) -> Unit,
    onDismissWaypoint: () -> Unit,
) {
    picked?.let { point ->
        AddPointDialog(
            point = point,
            photoQuality = settings.photoQuality,
            voiceEnabled = settings.voiceNotes,
            onDismiss = onDismissPicked,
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
                onDismissPicked()
                onSaved()
            },
        )
    }
    selectedWaypoint?.let { wp ->
        WaypointInfoDialog(
            waypoint = wp,
            onDismiss = onDismissWaypoint,
            onDelete = { onDeletePoint(wp) },
            onNavigate = { onNavigate(wp) },
        )
    }
}
