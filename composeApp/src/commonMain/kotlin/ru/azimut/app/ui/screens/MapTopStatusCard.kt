package ru.azimut.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.location.LocationFix
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.model.formatCoord
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.model.formatSpeed
import ru.azimut.app.core.platform.PlatformLocation
import ru.azimut.app.ui.tr
import kotlin.math.roundToInt

/**
 * Top-left map overlay: speed, altitude, course, satellites used in the fix and the
 * expandable details (coordinates, distance travelled, points, distance to base/rally).
 * The REC status card and the «route maps» download progress sit in the same stack.
 *
 * State stays in `MapScreen`: [expanded] plus [onToggle] drive the details row.
 */
@Composable
internal fun BoxScope.MapTopStatusCard(
    current: LocationFix?,
    currentGeo: GeoPoint?,
    satellites: Int?,
    basePoint: GeoPoint?,
    rallyPoint: GeoPoint?,
    expanded: Boolean,
    onToggle: () -> Unit,
    recording: Boolean,
    elapsedSec: Long,
    pointCount: Int,
    traveledMeters: Double,
    rejectedAccuracy: Float?,
    corridorProgress: Pair<Long, Long>?,
    screenWidth: Dp,
    controlSize: Dp,
    controlSpacing: Dp,
    onRecPressed: () -> Unit,
) {
    // Top status: satellites used in the fix.
    val accuracy = current?.accuracy
    val badgeColor =
        if (accuracy == null || accuracy > 30f) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    Column(
        modifier =
            Modifier
                .align(Alignment.TopStart)
                .padding(top = 10.dp, start = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            modifier =
                Modifier
                    .gestureBarrier()
                    // Never reach the POI/Layers buttons in the top-right corner.
                    .widthIn(max = screenWidth - controlSize * 2 - controlSpacing - 30.dp)
                    .clickable { onToggle() },
            shape = MapButtonShape,
            color = MapPanelColor,
            contentColor = MapPanelContent,
            shadowElevation = 4.dp,
        ) {
            Column {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        formatSpeed(current?.speed),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    )
                    Text(
                        current?.altitude?.let { "▲ ${it.roundToInt()} " + tr("м", "m") } ?: "▲ —",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        current
                            ?.bearing
                            ?.takeIf { (current.speed ?: 0f) >= MIN_COURSE_SPEED_MPS }
                            ?.let { "⌖ ${it.roundToInt()}°" } ?: "⌖ —",
                        style = MaterialTheme.typography.titleSmall,
                        color = MapAccent,
                    )
                    Icon(
                        Icons.Filled.SatelliteAlt,
                        contentDescription = tr("Спутники", "Satellites"),
                        // MapPanelContent matches the plaque; onSurface is white in dark theme
                        // and disappears on the light plaque.
                        tint = if (badgeColor == MaterialTheme.colorScheme.error) badgeColor else MapPanelContent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        satellites?.toString() ?: "—",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (badgeColor == MaterialTheme.colorScheme.error) badgeColor else MapPanelContent,
                    )
                    if (PlatformLocation.isSimulated) {
                        Text(
                            tr("СИМ", "SIM"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                if (expanded) {
                    Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
                        Text(
                            (if (current != null) formatCoord(current.lat, current.lon) else "—") +
                                (if (accuracy != null) " · ±${accuracy.roundToInt()} " + tr("м", "m") else ""),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                        val distanceLabel = tr("Пробег", "Distance")
                        val pointsLabel = tr("Точек", "Points")
                        val baseLabel = tr("До базы", "To base")
                        val rallyLabel = tr("До сбора", "To rally")
                        val details = mutableListOf<Pair<String, String>>()
                        details.add(distanceLabel to formatDistance(traveledMeters))
                        details.add(pointsLabel to pointCount.toString())
                        basePoint?.let { base ->
                            currentGeo?.let { position ->
                                details.add(baseLabel to formatDistance(distanceMeters(position, base)))
                            }
                        }
                        rallyPoint?.let { rally ->
                            currentGeo?.let { position ->
                                details.add(rallyLabel to formatDistance(distanceMeters(position, rally)))
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            details.forEach { (label, value) ->
                                Text(
                                    "$label $value",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Idle needs no card: the REC button already says "not recording".
        if (recording) {
            RecordingStatusCard(
                recording = true,
                elapsedSec = elapsedSec,
                points = pointCount,
                distanceMeters = traveledMeters,
                rejectedAccuracy = rejectedAccuracy,
                onRecPressed = { onRecPressed() },
            )
        }

        corridorProgress?.let { (d, ttl) ->
            Surface(
                modifier = Modifier.gestureBarrier(),
                shape = MapButtonShape,
                color = MapPanelColor,
                contentColor = MapPanelContent,
                shadowElevation = 4.dp,
            ) {
                Text(
                    tr("Карты маршрута: ", "Route maps: ") + "$d/$ttl",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
