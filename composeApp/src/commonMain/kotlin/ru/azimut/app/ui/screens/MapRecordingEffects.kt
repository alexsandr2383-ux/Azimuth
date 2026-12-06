package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import ru.azimut.app.core.location.TrackRecorder
import ru.azimut.app.core.model.Track
import ru.azimut.app.ui.tr

/** Recorder feedback and the elapsed-time ticker, kept out of `MapScreen`. */
@Composable
internal fun MapRecordingEffects(
    recording: Boolean,
    startedAt: Long,
    onMessage: (String) -> Unit,
    onSaved: (Track) -> Unit,
    onElapsed: (Long) -> Unit,
) {
    val saveFailedMessage =
        tr(
            "Не удалось сохранить трек. Точки остались в файле автосохранения.",
            "Could not save the track. Points are kept in the autosave file.",
        )
    val trackSavedPrefix = tr("Трек сохранён: ", "Track saved: ")
    val emptyTrackMessage = tr("Трек пустой — сохранять нечего.", "Track is empty — nothing to save.")
    LaunchedEffect(Unit) { TrackRecorder.saveFailed.collect { onMessage(saveFailedMessage) } }
    LaunchedEffect(Unit) { TrackRecorder.emptyStop.collect { onMessage(emptyTrackMessage) } }
    LaunchedEffect(Unit) {
        TrackRecorder.saved.collect { track ->
            onMessage(trackSavedPrefix + track.name)
            onSaved(track)
        }
    }
    LaunchedEffect(recording, startedAt) {
        while (recording) {
            onElapsed(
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
                },
            )
            delay(1_000)
        }
    }
}
