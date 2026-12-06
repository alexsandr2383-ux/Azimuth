package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.bearingDegrees
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.ui.tr
import kotlin.math.roundToInt

/** Self-hiding hint chip: gone on its own timer or on the next map interaction. */
@Composable
internal fun BoxScope.MapHintChip(text: String) {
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
            text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Banner while the route waits for a point: «Укажите точку «Откуда/Куда»». */
@Composable
internal fun BoxScope.MapPickPointHint(target: RouteTarget?) {
    if (target == null) return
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

/** Layout-edit banner: tap-and-drag hint plus Reset / Done. */
@Composable
internal fun BoxScope.MapLayoutBanner(
    onReset: () -> Unit,
    onDone: () -> Unit,
) {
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
            TextButton(onClick = onReset) { Text(tr("Сброс", "Reset")) }
            TextButton(onClick = onDone) { Text(tr("Готово", "Done")) }
        }
    }
}

/** Compass chip to the waypoint picked with «Вести к точке». */
@Composable
internal fun BoxScope.WaypointCompassChip(
    target: Waypoint?,
    currentGeo: GeoPoint?,
    heading: Float?,
    onClose: () -> Unit,
) {
    if (target == null) return
    val targetPos = GeoPoint(target.lat, target.lon)
    val bearing = currentGeo?.let { bearingDegrees(it, targetPos) }
    val distance = currentGeo?.let { distanceMeters(it, targetPos) }
    val rotation =
        if (heading != null && bearing != null) {
            (bearing - heading).toFloat()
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
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = tr("Закрыть", "Close"))
            }
        }
    }
}
