package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.model.KIND_ROUTE
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.routing.FollowProgress
import ru.azimut.app.core.routing.trackSections
import ru.azimut.app.ui.tr
import kotlin.math.roundToInt

@Composable
internal fun ShownTrackCard(
    track: Track,
    following: Boolean,
    progress: FollowProgress?,
    offRoute: Boolean,
    onFollow: (Boolean) -> Unit,
    onHide: () -> Unit,
    onDownloadMaps: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = (if (offRoute) Color(0xFFC62828) else Color(0xFF4527A0)).copy(alpha = 0.94f),
        contentColor = Color.White,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            val trailMeters =
                remember(track) {
                    trackSections(track.points)
                        .filter { it.kind == ru.azimut.app.core.routing.RouteSectionKind.TRAIL }
                        .sumOf { section -> section.points.zipWithNext { a, b -> distanceMeters(a, b) }.sum() }
                }
            // The name takes the whole card width: on a phone the inline buttons used to
            // squeeze it down to «Тр…», so the actions live on their own compact row.
            Text(
                (if (track.kind == KIND_ROUTE) tr("План: ", "Plan: ") else tr("Трек: ", "Track: ")) +
                    track.name + " · " + formatDistance(track.distanceMeters) +
                    if (trailMeters > 0) {
                        tr(" · тропы ", " · trails ") + formatDistance(trailMeters)
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                onDownloadMaps?.let { download ->
                    TextButton(
                        onClick = download,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Text(
                            tr("Карты вдоль", "Maps along"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                TextButton(
                    onClick = { onFollow(!following) },
                    contentPadding = PaddingValues(horizontal = 6.dp),
                ) {
                    Text(
                        if (following) tr("Стоп", "Stop") else tr("Вести", "Navigate"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                TextButton(
                    onClick = onHide,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                ) {
                    Text(
                        tr("Скрыть", "Hide"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            if (following) {
                Text(
                    when {
                        progress == null -> tr("Ждём GPS…", "Waiting for GPS…")
                        offRoute ->
                            tr(
                                "⚠ СХОД С МАРШРУТА: ${progress.offRouteMeters.roundToInt()} м от линии",
                                "⚠ OFF ROUTE: ${progress.offRouteMeters.roundToInt()} m from the line",
                            )
                        else ->
                            tr(
                                "Осталось ${formatDistance(progress.remainingMeters)} · " +
                                    "отклонение ${progress.offRouteMeters.roundToInt()} м",
                                "Remaining ${formatDistance(progress.remainingMeters)} · " +
                                    "off line ${progress.offRouteMeters.roundToInt()} m",
                            )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
