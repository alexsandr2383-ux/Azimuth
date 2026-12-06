package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackPoint

/**
 * Grade colours for the recorded track and for the track opened from the journal.
 * DEM sampling is O(N) per fix, so it runs on Default keyed by the point count.
 */
@Composable
internal fun MapTrackGradesEffects(
    recordedPoints: List<TrackPoint>,
    shownTrack: Track?,
    demStore: DemStore,
    onRecordedGrades: (List<Float>?) -> Unit,
    onShownGrades: (List<Float>?) -> Unit,
) {
    LaunchedEffect(recordedPoints.size, demStore) {
        if (recordedPoints.size < 2) {
            onRecordedGrades(null)
            return@LaunchedEffect
        }
        onRecordedGrades(
            withContext(Dispatchers.Default) {
                runCatching { computeGrades(recordedPoints, demStore) }.getOrNull()
            },
        )
    }
    LaunchedEffect(shownTrack?.id, demStore) {
        onShownGrades(
            if (shownTrack == null || shownTrack.points.size < 2) {
                null
            } else {
                withContext(Dispatchers.Default) {
                    runCatching { computeGrades(shownTrack.points, demStore) }.getOrNull()
                }
            },
        )
    }
}
