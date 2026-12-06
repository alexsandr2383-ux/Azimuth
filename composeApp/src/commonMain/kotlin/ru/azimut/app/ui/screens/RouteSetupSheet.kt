package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.TransportProfile
import ru.azimut.app.core.model.coord6
import ru.azimut.app.core.routing.RouteError
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.ui.components.PlatformBackHandler
import ru.azimut.app.ui.tr

/** Small question after the second tap on the map: is this the finish or just a via point? */
@Composable
internal fun PlanPointDialog(
    finishSet: Boolean,
    onHere: () -> Unit,
    onVia: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Эта точка —", "This point is")) },
        text = {
            Text(
                if (finishSet) {
                    tr("маршрут уже имеет финиш. Добавить точку по пути?", "the route already has a finish. Add a point on the way?")
                } else {
                    tr("куда едем или просто по пути?", "the destination, or just on the way?")
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onVia) { Text(tr("Через эту точку", "Via this point")) }
                if (finishSet) {
                    TextButton(onClick = onHere) { Text(tr("Новый финиш", "New finish")) }
                } else {
                    TextButton(onClick = onHere) { Text(tr("Сюда", "To here")) }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
        },
    )
}

/**
 * The other half of a half-built plan: the finish is already chosen but the start is not, so a map
 * tap needs one question instead of being ignored.
 */
@Composable
internal fun PlanStartDialog(
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Эта точка —", "This point is")) },
        text = {
            Text(
                tr("старт маршрута? Финиш уже выбран.", "the route start? The finish is already set."),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onStart) { Text(tr("Старт", "Start")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
        },
    )
}

/**
 * The single route entry: start/finish (current position or a map tap), transport, "no trails",
 * Explorer mode, via points and the build button.
 *
 * This sheet replaced both the old route dialog and the separate «Планирование маршрута» screen,
 * so every route is built the same way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RouteSetupSheet(
    profileId: String,
    onProfile: (String) -> Unit,
    avoidTrails: Boolean,
    onAvoidTrails: (Boolean) -> Unit,
    susanin: Boolean,
    onSusanin: (Boolean) -> Unit,
    vias: List<GeoPoint>,
    onRemoveVia: (Int) -> Unit,
    from: GeoPoint?,
    to: GeoPoint?,
    busy: Boolean,
    onBuild: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    canUseCurrent: Boolean = false,
    onFromCurrent: () -> Unit = {},
    onFromPick: () -> Unit = {},
    onToCurrent: () -> Unit = {},
    onToPick: () -> Unit = {},
    onSwap: () -> Unit = {},
    /** Result of the last build: shown here for errors (no routing data, no path). */
    result: RouteResult? = null,
    missingSegmentCount: Int = 0,
    segmentsProgress: Pair<Int, Int>? = null,
    onDownloadSegments: () -> Unit = {},
) {
    PlatformBackHandler(enabled = true) { onDismiss() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Маршрут", "Route"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onSwap) {
                    Icon(Icons.Filled.SwapVert, contentDescription = tr("Поменять старт и финиш", "Swap start and finish"))
                }
            }
            RouteEndpointRow(
                label = tr("Откуда", "From"),
                point = from,
                canUseCurrent = canUseCurrent,
                onCurrent = onFromCurrent,
                onPick = onFromPick,
            )
            RouteEndpointRow(
                label = tr("Куда", "To"),
                point = to,
                canUseCurrent = canUseCurrent,
                onCurrent = onToCurrent,
                onPick = onToPick,
            )
            HorizontalDivider()
            Text(tr("Транспорт", "Transport"), style = MaterialTheme.typography.labelLarge)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TransportProfile.entries.take(4).forEach { profile ->
                    FilterChip(
                        selected = profileId == profile.id,
                        onClick = { onProfile(profile.id) },
                        label = { Text(profile.titleRu) },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TransportProfile.entries.drop(4).forEach { profile ->
                    FilterChip(
                        selected = profileId == profile.id,
                        onClick = { onProfile(profile.id) },
                        label = { Text(profile.titleRu) },
                    )
                }
            }
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().clickable { onAvoidTrails(!avoidTrails) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Без троп", "No trails"), modifier = Modifier.weight(1f))
                Switch(checked = avoidTrails, onCheckedChange = onAvoidTrails)
            }
            Row(
                Modifier.fillMaxWidth().clickable { onSusanin(!susanin) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Режим Сусанина", "Explorer mode"), modifier = Modifier.weight(1f))
                Switch(checked = susanin, onCheckedChange = onSusanin)
            }
            if (vias.isNotEmpty()) {
                HorizontalDivider()
                Text(tr("Через точки", "Via points"), style = MaterialTheme.typography.labelLarge)
                vias.forEachIndexed { index, point ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}. ${coord6(point.lat) + ", " + coord6(point.lon)}",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(onClick = { onRemoveVia(index) }) { Text(tr("Убрать", "Remove")) }
                    }
                }
            }
            RouteBuildStatus(
                result = result,
                busy = busy,
                missingSegmentCount = missingSegmentCount,
                segmentsProgress = segmentsProgress,
                onDownloadSegments = onDownloadSegments,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = onClear) { Text(tr("Очистить", "Clear")) }
                TextButton(
                    enabled = !busy && from != null && to != null,
                    onClick = onBuild,
                ) {
                    Text(if (busy) tr("Строим…", "Building…") else tr("Построить", "Build"))
                }
            }
        }
    }
}

/** Why the last build failed, with the routing-data download right here when segments are missing. */
@Composable
private fun RouteBuildStatus(
    result: RouteResult?,
    busy: Boolean,
    missingSegmentCount: Int,
    segmentsProgress: Pair<Int, Int>?,
    onDownloadSegments: () -> Unit,
) {
    if (busy) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(tr("Строим маршрут…", "Building route…"))
        }
        return
    }
    val failed = result ?: return
    if (failed.ok) return
    Text(
        when (failed.error) {
            RouteError.NO_SEGMENTS ->
                tr(
                    "Нет данных для роутинга в этом районе.",
                    "No routing data for this area.",
                )
            RouteError.NO_ROUTE ->
                tr(
                    "Маршрут не найден: дороги между точками нет.",
                    "No route: there is no road between the points.",
                )
            RouteError.FAILED -> tr("Ошибка офлайн-роутера.", "Offline router error.")
            RouteError.NONE -> ""
        },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
    if (failed.error != RouteError.NO_SEGMENTS) return
    val progress = segmentsProgress
    if (progress != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                tr(
                    "Скачиваем данные: ${progress.first}/${progress.second}",
                    "Downloading data: ${progress.first}/${progress.second}",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    } else if (missingSegmentCount > 0) {
        TextButton(onClick = onDownloadSegments) {
            Text(
                tr(
                    "Скачать данные для роутинга ($missingSegmentCount)",
                    "Download routing data ($missingSegmentCount)",
                ),
            )
        }
    }
}

@Composable
private fun RouteEndpointRow(
    label: String,
    point: GeoPoint?,
    canUseCurrent: Boolean,
    onCurrent: () -> Unit,
    onPick: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
        Text(
            point?.let { coord6(it.lat) + ", " + coord6(it.lon) } ?: tr("не выбрано", "not set"),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
        )
        IconButton(onClick = onCurrent, enabled = canUseCurrent) {
            Icon(Icons.Filled.MyLocation, contentDescription = tr("Моя позиция", "My location"))
        }
        IconButton(onClick = onPick) {
            Icon(Icons.Filled.PinDrop, contentDescription = tr("На карте", "On map"))
        }
    }
}
