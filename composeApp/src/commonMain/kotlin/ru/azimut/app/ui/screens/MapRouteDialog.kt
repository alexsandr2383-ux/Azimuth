package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import ru.azimut.app.core.model.KIND_ROUTE
import ru.azimut.app.core.model.TrackSummary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.TransportProfile
import ru.azimut.app.core.model.formatCoord
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.routing.RouteError
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.core.routing.formatRouteDuration
import ru.azimut.app.ui.components.PlatformBackHandler
import ru.azimut.app.ui.tr

internal enum class RouteTarget { FROM, TO }

internal fun routeSummary(result: RouteResult): String =
    "${formatDistance(result.distanceMeters.toDouble())} · ${formatRouteDuration(result.timeSeconds)} · " +
        "↑${result.ascendMeters} м ↓${result.descentMeters} м · уклон до ${result.maxGradePercent}%"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RouteDialog(
    from: GeoPoint?,
    to: GeoPoint?,
    profileId: String,
    canUseCurrent: Boolean,
    busy: Boolean,
    result: RouteResult?,
    onFromCurrent: () -> Unit,
    onFromPick: () -> Unit,
    onToCurrent: () -> Unit,
    onToPick: () -> Unit,
    onSwap: () -> Unit,
    viaCount: Int,
    onClearVia: () -> Unit,
    onClearAll: () -> Unit,
    onProfileChange: (String) -> Unit,
    avoidTrails: Boolean = false,
    onAvoidTrailsChange: (Boolean) -> Unit = {},
    susanin: Boolean = false,
    onBuild: () -> Unit,
    segmentsProgress: Pair<Int, Int>? = null,
    missingSegmentCount: Int = 0,
    onDownloadSegments: () -> Unit = {},
    /** Fuel-range line built by the caller (null/empty = fuel settings off). */
    fuelText: String = "",
    /** Journal contents for the «Tracks & plans» tab. */
    summaries: List<TrackSummary> = emptyList(),
    onShowSaved: (TrackSummary, Boolean) -> Unit = { _, _ -> },
    onOpenJournal: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    // The sheet is modal: «Back» closes it, not the map behind it.
    PlatformBackHandler(enabled = true) { if (!busy) onDismiss() }
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(tr("Построить", "Build")) })
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(tr("Треки и планы", "Tracks & plans") + if (summaries.isNotEmpty()) " (${summaries.size})" else "") },
                )
            }
            if (tab == 0) {
                RouteBuilderTab(
                    from,
                    to,
                    profileId,
                    canUseCurrent,
                    busy,
                    result,
                    onFromCurrent,
                    onFromPick,
                    onToCurrent,
                    onToPick,
                    onSwap,
                    viaCount,
                    onClearVia,
                    onClearAll,
                    onProfileChange,
                    avoidTrails,
                    onAvoidTrailsChange,
                    susanin,
                    onBuild,
                    segmentsProgress,
                    missingSegmentCount,
                    onDownloadSegments,
                    fuelText,
                )
            } else {
                SavedTracksTab(summaries, onShowSaved, onOpenJournal)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteBuilderTab(
    from: GeoPoint?,
    to: GeoPoint?,
    profileId: String,
    canUseCurrent: Boolean,
    busy: Boolean,
    result: RouteResult?,
    onFromCurrent: () -> Unit,
    onFromPick: () -> Unit,
    onToCurrent: () -> Unit,
    onToPick: () -> Unit,
    onSwap: () -> Unit,
    viaCount: Int,
    onClearVia: () -> Unit,
    onClearAll: () -> Unit,
    onProfileChange: (String) -> Unit,
    avoidTrails: Boolean,
    onAvoidTrailsChange: (Boolean) -> Unit,
    susanin: Boolean,
    onBuild: () -> Unit,
    segmentsProgress: Pair<Int, Int>?,
    missingSegmentCount: Int,
    onDownloadSegments: () -> Unit,
    fuelText: String,
) {
    var showProfiles by remember { mutableStateOf(false) }
    val profile = TransportProfile.byId(profileId)
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RouteEndpointRow(tr("Откуда", "From"), from, onFromCurrent, onFromPick)
        RouteEndpointRow(tr("Куда", "To"), to, onToCurrent, onToPick)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box {
                AssistChip(
                    onClick = { showProfiles = true },
                    label = { Text(tr(profile.titleRu, profile.titleEn)) },
                )
                DropdownMenu(expanded = showProfiles, onDismissRequest = { showProfiles = false }) {
                    TransportProfile.entries.forEach { item ->
                        DropdownMenuItem(
                            text = { Text((if (item == profile) "✓ " else "") + tr(item.titleRu, item.titleEn)) },
                            onClick = {
                                onProfileChange(item.id)
                                showProfiles = false
                            },
                        )
                    }
                }
            }
            FilterChip(
                selected = avoidTrails,
                onClick = { onAvoidTrailsChange(!avoidTrails) },
                label = { Text(tr("Без троп", "No trails")) },
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onSwap) {
                Icon(Icons.Filled.SwapVert, contentDescription = tr("Поменять", "Swap"))
            }
        }
        if (susanin) {
            Text(
                tr(
                    "Сусанин: самый проходимый профиль, маршрут может пройти там, где проезд сомнителен.",
                    "Explorer mode: most permissive profile, the route may go where passage is doubtful.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
        if (viaCount > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr("Промежуточных точек: $viaCount", "Via points: $viaCount"),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClearVia) { Text(tr("Очистить", "Clear")) }
            }
        } else {
            Text(
                tr("Через точку: долгое нажатие по карте", "Via point: long-press on the map"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(tr("Строим маршрут…", "Building route…"))
            }
        }
        result?.let {
            if (it.ok) {
                Text(routeSummary(it), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                if (fuelText.isNotBlank()) {
                    Text(
                        fuelText,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Text(
                    routeErrorText(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (it.error == RouteError.NO_SEGMENTS) {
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
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 4.dp),
        ) {
            OutlinedButton(
                onClick = onClearAll,
                enabled = !busy && (from != null || to != null || viaCount > 0),
            ) { Text(tr("Очистить", "Clear")) }
            Button(
                onClick = onBuild,
                enabled = !busy && to != null && (from != null || canUseCurrent),
                modifier = Modifier.weight(1f),
            ) { Text(tr("Построить", "Build")) }
        }
    }
}

@Composable
private fun SavedTracksTab(
    summaries: List<TrackSummary>,
    onShowSaved: (TrackSummary, Boolean) -> Unit,
    onOpenJournal: () -> Unit,
) {
    val sorted = remember(summaries) { summaries.sortedByDescending { it.startedAt } }
    if (sorted.isEmpty()) {
        Text(
            tr("Журнал пуст: запишите трек или постройте маршрут.", "Journal is empty: record a track or build a route."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
        )
    } else {
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(sorted, key = { it.id }) { s ->
                Row(
                    Modifier.fillMaxWidth().clickable { onShowSaved(s, false) }.padding(start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (s.kind == KIND_ROUTE) Icons.Filled.Route else Icons.Filled.Timeline,
                        contentDescription = null,
                        tint = if (s.kind == KIND_ROUTE) Color(0xFF2563EB) else Color(0xFFEA580C),
                    )
                    Column(Modifier.weight(1f).padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
                        Text(s.name.ifBlank { tr("Без названия", "Unnamed") }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            formatDistance(s.distanceMeters) + " · " + shortDateTime(s.startedAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    IconButton(onClick = { onShowSaved(s, true) }) {
                        Icon(
                            Icons.Filled.Navigation,
                            contentDescription = tr("Вести", "Navigate"),
                            tint = mapSheetAccent(),
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    TextButton(onClick = onOpenJournal) { Text(tr("Открыть журнал", "Open journal") + " →") }
}

@Composable
private fun RouteEndpointRow(
    label: String,
    point: GeoPoint?,
    onCurrent: () -> Unit,
    onPick: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(64.dp))
        Text(
            point?.let { formatCoord(it.lat, it.lon) } ?: tr("не выбрано", "not set"),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
        )
        IconButton(onClick = onCurrent) {
            Icon(Icons.Filled.MyLocation, contentDescription = tr("Моя позиция", "My location"))
        }
        IconButton(onClick = onPick) {
            Icon(Icons.Filled.PinDrop, contentDescription = tr("На карте", "On map"))
        }
    }
}

@Composable
internal fun routeWarnings(result: RouteResult): List<String> =
    buildList {
        if (result.experimental) {
            add(
                tr(
                    "Экспериментальный прямой путь (Сусанин): дороги нет, проверьте проходимость",
                    "Experimental straight line (Explorer): no road under it, check passability",
                ),
            )
        }
        if (result.trailCount > 0) {
            add(
                tr(
                    "ТРОПА (не дорога): ${result.trailCount} уч., ${formatDistance(result.trailMeters.toDouble())}",
                    "TRAIL (not a road): ${result.trailCount} sections, ${formatDistance(result.trailMeters.toDouble())}",
                ),
            )
        }
        if (result.restrictedMeters > 0) {
            add(
                tr(
                    "Запрет для мото по OSM: ${formatDistance(result.restrictedMeters.toDouble())}",
                    "Motor vehicles banned per OSM: ${formatDistance(result.restrictedMeters.toDouble())}",
                ),
            )
        }
        if (result.fordCount > 0) add(tr("Броды: ${result.fordCount}", "Fords: ${result.fordCount}"))
    }

@Composable
private fun routeErrorText(result: RouteResult): String {
    val details =
        result.details
            ?.takeIf { it.isNotBlank() }
            ?.let { "\n$it" }
            .orEmpty()
    return when (result.error) {
        RouteError.NO_SEGMENTS ->
            tr(
                "Нет данных для роутинга в этом районе. Скачайте недостающие файлы прямо отсюда:",
                "No routing data for this area. Download the missing files right here:",
            ) + details
        RouteError.NO_ROUTE ->
            tr(
                "Маршрут не найден. Проверьте, что обе точки лежат в загруженных сегментах.",
                "Route not found. Check that both points are inside imported segments.",
            ) + details
        RouteError.FAILED ->
            tr(
                "Ошибка офлайн-роутера.",
                "Offline router error.",
            ) + details
        RouteError.NONE -> ""
    }
}
