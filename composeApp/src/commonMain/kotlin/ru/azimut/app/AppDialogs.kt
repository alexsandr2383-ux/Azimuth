package ru.azimut.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.ui.components.PlatformBackHandler
import ru.azimut.app.ui.tr

/**
 * App-level dialogs that can pop up over any screen: a failed points write, the auto-import
 * summary and an unfinished recording found at start. Declared after the global back handler, so
 * "back" closes them first.
 */
@Composable
internal fun AppStateDialogs(
    pointsSaveError: String?,
    trackDeleteError: String? = null,
    onDismissTrackDeleteError: () -> Unit = {},
    startupScanMessage: String?,
    pointsRecoveryMessage: String?,
    pendingRecovery: Track?,
    onDismissPointsError: () -> Unit,
    onDismissStartupScan: () -> Unit,
    onDismissPointsRecovery: () -> Unit,
    onDismissRecovery: () -> Unit,
    onResumeRecovery: (Track) -> Unit,
    onSaveRecovery: (Track) -> Unit,
    onDeleteRecovery: () -> Unit,
) {
    PlatformBackHandler(enabled = startupScanMessage != null) { onDismissStartupScan() }
    PlatformBackHandler(enabled = pointsRecoveryMessage != null) { onDismissPointsRecovery() }
    PlatformBackHandler(enabled = pendingRecovery != null) { onDismissRecovery() }

    trackDeleteError?.let { text ->
        AlertDialog(
            onDismissRequest = onDismissTrackDeleteError,
            title = { Text(tr("Удаление трека", "Deleting the track")) },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = onDismissTrackDeleteError) { Text("OK") }
            },
        )
    }

    pointsSaveError?.let { text ->
        AlertDialog(
            onDismissRequest = onDismissPointsError,
            title = { Text(tr("Сохранение точек", "Saving points")) },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = onDismissPointsError) { Text("OK") }
            },
        )
    }

    pointsRecoveryMessage?.let { text ->
        AlertDialog(
            onDismissRequest = onDismissPointsRecovery,
            title = { Text(tr("Восстановление точек", "Points recovery")) },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = onDismissPointsRecovery) { Text("OK") }
            },
        )
    }

    startupScanMessage?.let { text ->
        AlertDialog(
            onDismissRequest = onDismissStartupScan,
            title = { Text(tr("Автоимпорт", "Auto-import")) },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = onDismissStartupScan) { Text("OK") }
            },
        )
    }

    pendingRecovery?.let { track ->
        AlertDialog(
            onDismissRequest = onDismissRecovery,
            title = { Text(tr("Незавершённая запись", "Unfinished recording")) },
            text = {
                Text(
                    tr(
                        "Найден автосейв «${track.name}»: ${track.points.size} точек, " +
                            "${formatDistance(track.distanceMeters)}.",
                        "Found autosave \"${track.name}\": ${track.points.size} points, " +
                            "${formatDistance(track.distanceMeters)}.",
                    ),
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onResumeRecovery(track) }) {
                        Text(tr("Продолжить", "Resume"))
                    }
                    TextButton(onClick = { onSaveRecovery(track) }) {
                        Text(tr("Сохранить", "Save"))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDeleteRecovery) {
                    Text(tr("Удалить", "Delete"))
                }
            },
        )
    }
}
