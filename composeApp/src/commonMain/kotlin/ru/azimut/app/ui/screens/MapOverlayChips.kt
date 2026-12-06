package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
