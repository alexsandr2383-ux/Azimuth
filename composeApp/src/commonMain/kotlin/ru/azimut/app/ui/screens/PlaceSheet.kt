package ru.azimut.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.coord6
import ru.azimut.app.core.model.waypointShareText
import ru.azimut.app.ui.components.Share
import ru.azimut.app.ui.tr
import kotlin.math.round

private fun r6(v: Double): String = (round(v * 1e6) / 1e6).toString()

/** Guru-style place card: title and coordinates on top, grouped actions below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaceSheet(
    point: GeoPoint,
    hitPoint: Waypoint?,
    hitTrack: Track?,
    shownTrack: Track?,
    backgroundTracks: List<Track>,
    hasRoute: Boolean,
    onDismiss: () -> Unit,
    onRouteFrom: (GeoPoint) -> Unit,
    onRouteTo: (GeoPoint) -> Unit,
    onRouteHere: (GeoPoint) -> Unit,
    onVia: (GeoPoint) -> Unit,
    onClearRoute: () -> Unit,
    onToggleTrack: (Track) -> Unit,
    onRenameTrack: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onExportTrack: (Track) -> Unit,
    onNavigateTo: (Waypoint) -> Unit,
    onDeletePoint: (Waypoint) -> Unit,
    onAddPoint: (GeoPoint) -> Unit,
    /** Loads Wikimedia Commons photos of the point and stores them locally. */
    onFetchPhotos: (Waypoint) -> Unit = {},
) {
    fun act(block: () -> Unit): () -> Unit =
        {
            block()
            onDismiss()
        }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text(
                    hitPoint?.name?.ifBlank { null } ?: hitTrack?.name ?: tr("Точка на карте", "Map point"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${r6(point.lat)}, ${r6(point.lon)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Route actions as a 2×2 tile grid: the same four choices, half the height.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RouteTile(Icons.Filled.Route, Color(0xFF0F766E), tr("Сюда", "To here"), Modifier.weight(1f)) {
                        onRouteHere(point)
                        onDismiss()
                    }
                    RouteTile(Icons.Filled.Flag, Color(0xFF65A30D), tr("Отсюда", "From here"), Modifier.weight(1f)) {
                        onRouteFrom(point)
                        onDismiss()
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RouteTile(Icons.Filled.Navigation, Color(0xFFD97706), tr("Куда", "Destination"), Modifier.weight(1f)) {
                        onRouteTo(point)
                        onDismiss()
                    }
                    RouteTile(Icons.Filled.Place, Color(0xFF7C5C3B), tr("Через", "Via"), Modifier.weight(1f)) {
                        onVia(point)
                        onDismiss()
                    }
                }
                if (hasRoute) {
                    TextButton(onClick = act { onClearRoute() }) {
                        Text(tr("Очистить маршрут", "Clear route"), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            MenuGroup {
                MenuRow(Icons.Filled.AddLocationAlt, Color(0xFF0891B2), tr("Добавить точку/POI", "Add waypoint/POI"), act { onAddPoint(point) })
                MenuDivider()
                // One share entry for any tap: a saved point shares its name, description and
                // photos, a bare map spot shares just the coordinates.
                val shareText =
                    hitPoint?.let { waypointShareText(it, tr("Точка", "Point")) }
                        ?: (coord6(point.lat) + ", " + coord6(point.lon))
                MenuRow(
                    Icons.Filled.Share,
                    Color(0xFF3B82F6),
                    tr("Поделиться", "Share"),
                    act { Share.sharePoint(shareText, hitPoint?.photos.orEmpty()) },
                )
                if (hitPoint != null) {
                    MenuDivider()
                    MenuRow(Icons.Filled.Explore, Color(0xFF0F766E), tr("Компас: к этой точке", "Compass: navigate to it"), act { onNavigateTo(hitPoint) })
                    MenuDivider()
                    MenuRow(
                        Icons.Filled.PhotoCamera,
                        Color(0xFF0891B2),
                        tr("Фото из Wikimedia", "Photos from Wikimedia"),
                        act { onFetchPhotos(hitPoint) },
                    )
                    MenuDivider()
                    MenuRow(Icons.Filled.Delete, Color(0xFFFF3B30), tr("Удалить точку", "Delete point"), act { onDeletePoint(hitPoint) })
                }
            }
            if (hitTrack != null) {
                val trackShown = hitTrack.id == shownTrack?.id || backgroundTracks.any { it.id == hitTrack.id }
                MenuGroup {
                    MenuRow(
                        Icons.Filled.Visibility,
                        Color(0xFF65A30D),
                        if (trackShown) tr("Скрыть трек", "Hide track") else tr("Показать трек", "Show track"),
                        act { onToggleTrack(hitTrack) },
                    )
                    MenuDivider()
                    MenuRow(Icons.Filled.SaveAlt, Color(0xFF0F766E), tr("Сохранить трек GPX", "Save track GPX"), act { onExportTrack(hitTrack) })
                    MenuDivider()
                    MenuRow(Icons.Filled.Edit, Color(0xFFD97706), tr("Переименовать трек", "Rename track"), act { onRenameTrack(hitTrack) })
                    MenuDivider()
                    MenuRow(Icons.Filled.Delete, Color(0xFFFF3B30), tr("Удалить трек", "Delete track"), act { onDeleteTrack(hitTrack) })
                }
            }
        }
    }
}

/** Compact route tile: coloured icon and label in one line, used by the 2×2 route grid. */
@Composable
private fun RouteTile(
    icon: ImageVector,
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.12f),
        contentColor = color,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
