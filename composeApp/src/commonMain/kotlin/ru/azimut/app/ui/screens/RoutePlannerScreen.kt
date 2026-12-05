package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.KIND_ROUTE
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TransportProfile
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.formatCoord
import ru.azimut.app.core.text.UiLanguage
import ru.azimut.app.core.routing.RouteEngine
import ru.azimut.app.core.routing.RouteRequest
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.core.routing.toPlannedTrack
import ru.azimut.app.ui.components.BackHeader
import ru.azimut.app.ui.tr

/** Which end of the route the next map tap fills. */
internal enum class PlanTarget { START, FINISH, VIA }

/**
 * Planning draft lives outside the composition: picking a point on the map means leaving this
 * screen, and a plain `remember` would silently drop everything typed or picked before.
 */
internal object RoutePlanDraft {
    var from by mutableStateOf<GeoPoint?>(null)
    var to by mutableStateOf<GeoPoint?>(null)
    var via by mutableStateOf<List<GeoPoint>>(emptyList())
    var profileId by mutableStateOf(TransportProfile.ENDURO.id)
    var avoidTrails by mutableStateOf(false)
    var result by mutableStateOf<RouteResult?>(null)
    var busy by mutableStateOf(false)
    var pick by mutableStateOf<PlanTarget?>(null)

    fun set(
        target: PlanTarget,
        point: GeoPoint,
    ) {
        when (target) {
            PlanTarget.START -> from = point
            PlanTarget.FINISH -> to = point
            PlanTarget.VIA -> via = via + point
        }
        result = null
    }

    fun removeVia(index: Int) {
        via = via.filterIndexed { i, _ -> i != index }
        result = null
    }

    fun clear() {
        from = null
        to = null
        via = emptyList()
        result = null
    }
}

/** Full-screen planner: pick the ends (map or saved point), add via points, build and save a plan. */
@Composable
internal fun RoutePlannerScreen(
    points: List<Waypoint>,
    susanin: Boolean,
    onPickOnMap: (PlanTarget) -> Unit,
    onShowOnMap: (Track) -> Unit,
    onSave: (Track) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var picker by remember { mutableStateOf<PlanTarget?>(null) }
    val from = RoutePlanDraft.from
    val to = RoutePlanDraft.to
    val via = RoutePlanDraft.via
    val result = RoutePlanDraft.result
    val busy = RoutePlanDraft.busy
    val profileId = RoutePlanDraft.profileId
    val avoidTrails = RoutePlanDraft.avoidTrails
    val routeWord = tr("Маршрут", "Route")
    val kmSuffix = tr(" км", " km")

    fun planOf(result: RouteResult): Track {
        val now = Clock.System.now().toEpochMilliseconds()
        val dt =
            Instant
                .fromEpochMilliseconds(now)
                .toLocalDateTime(TimeZone.currentSystemDefault())
        val two: (Int) -> String = { it.toString().padStart(2, '0') }
        val track = result.toPlannedTrack("plan-$now", "", profileId, now)
        return track.copy(
            name =
                "$routeWord ${two(dt.day)}.${two(dt.monthNumber)} · " +
                    "%.1f".format(track.distanceMeters / 1000) + kmSuffix,
            kind = KIND_ROUTE,
        )
    }

    fun build() {
        val start = from ?: return
        val finish = to ?: return
        RoutePlanDraft.busy = true
        RoutePlanDraft.result = null
        scope.launch {
            val built =
                RouteEngine.route(
                    RouteRequest(
                        start,
                        finish,
                        TransportProfile.byId(profileId),
                        via,
                        avoidTrails = avoidTrails,
                        susanin = susanin,
                    ),
                )
            RoutePlanDraft.result = built
            RoutePlanDraft.busy = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackHeader(tr("Планирование маршрута", "Route planning"), onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PlanPointCard(
                label = tr("Старт", "Start"),
                point = from,
                onMap = { onPickOnMap(PlanTarget.START) },
                onChoose = { picker = PlanTarget.START },
                onClear = {
                    RoutePlanDraft.from = null
                    RoutePlanDraft.result = null
                },
            )
            PlanPointCard(
                label = tr("Финиш", "Finish"),
                point = to,
                onMap = { onPickOnMap(PlanTarget.FINISH) },
                onChoose = { picker = PlanTarget.FINISH },
                onClear = {
                    RoutePlanDraft.to = null
                    RoutePlanDraft.result = null
                },
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Через точки (${via.size})", "Via points (${via.size})"), style = MaterialTheme.typography.labelLarge)
                    via.forEachIndexed { index, point ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${index + 1}. ${formatCoord(point.lat, point.lon)}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { RoutePlanDraft.removeVia(index) }) {
                                Text(tr("Убрать", "Remove"))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = { onPickOnMap(PlanTarget.VIA) },
                            label = { Text(tr("На карте", "On map")) },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(2.dp)) },
                        )
                        AssistChip(
                            onClick = { picker = PlanTarget.VIA },
                            label = { Text(tr("Из точек", "From points")) },
                        )
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Способ передвижения", "Transport"), style = MaterialTheme.typography.labelLarge)
                    // Eight profiles do not fit on a phone row: three per line, wrapping down.
                    TransportProfile.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { profile ->
                                FilterChip(
                                    selected = profile.id == profileId,
                                    onClick = {
                                        RoutePlanDraft.profileId = profile.id
                                        RoutePlanDraft.result = null
                                    },
                                    label = { Text(profile.title(UiLanguage.code)) },
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Избегать троп", "Avoid trails"), modifier = Modifier.weight(1f))
                        Switch(
                            checked = avoidTrails,
                            onCheckedChange = {
                                RoutePlanDraft.avoidTrails = it
                                RoutePlanDraft.result = null
                            },
                        )
                    }
                }
            }
            Button(
                onClick = { build() },
                enabled = from != null && to != null && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (busy) tr("Строю…", "Building…") else tr("Построить", "Build"))
            }
            if (result != null) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (result.ok) routeSummary(result) else (result.details ?: tr("Маршрут не построен.", "No route found.")),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (result.ok) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onShowOnMap(planOf(result)) }) {
                                    Text(tr("На карте", "On map"))
                                }
                                Button(onClick = { onSave(planOf(result)) }) {
                                    Text(tr("Сохранить", "Save"))
                                }
                            }
                        }
                    }
                }
            }
            if (from != null || to != null || via.isNotEmpty()) {
                TextButton(onClick = { RoutePlanDraft.clear() }) {
                    Text(tr("Сбросить всё", "Reset all"))
                }
            }
        }
    }

    // Choose a saved waypoint instead of tapping the map: handy when the point already exists.
    picker?.let { target ->
        AlertDialog(
            onDismissRequest = { picker = null },
            title = { Text(tr("Выбрать точку", "Choose a point")) },
            text = {
                if (points.isEmpty()) {
                    Text(tr("Точек пока нет.", "No waypoints yet."))
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(points, key = { it.id }) { waypoint ->
                            TextButton(onClick = {
                                RoutePlanDraft.set(target, GeoPoint(waypoint.lat, waypoint.lon, waypoint.altitude))
                                picker = null
                            }) {
                                Text(waypoint.name.ifBlank { formatCoord(waypoint.lat, waypoint.lon) })
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picker = null }) { Text(tr("Закрыть", "Close")) } },
        )
    }
}

/** One end of the route: the coordinates, plus the two ways to set them. */
@Composable
private fun PlanPointCard(
    label: String,
    point: GeoPoint?,
    onMap: () -> Unit,
    onChoose: () -> Unit,
    onClear: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                if (point != null) {
                    TextButton(onClick = onClear) { Text(tr("Сбросить", "Clear")) }
                }
            }
            Text(
                point?.let { formatCoord(it.lat, it.lon) } ?: tr("не задано", "not set"),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = onMap, label = { Text(tr("На карте", "On map")) })
                AssistChip(onClick = onChoose, label = { Text(tr("Из точек", "From points")) })
            }
        }
    }
}

/** Non-blocking hint shown while the app waits for a map tap that fills [pick]. */
@Composable
internal fun PlanPickHint(
    pick: PlanTarget?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pick == null) return
    val label =
        when (pick) {
            PlanTarget.START -> tr("старт маршрута", "the route start")
            PlanTarget.FINISH -> tr("финиш маршрута", "the route finish")
            PlanTarget.VIA -> tr("промежуточную точку", "a via point")
        }
    // Deliberately not a dialog: a modal window would swallow the very tap it asks for.
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        tonalElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr("Тапните по карте: $label", "Tap the map: $label"),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onCancel) { Text(tr("Отмена", "Cancel")) }
        }
    }
}
