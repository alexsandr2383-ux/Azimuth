package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import ru.azimut.app.core.model.coord6
import ru.azimut.app.core.model.TransportProfile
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
 * Route settings that appear once the finish is chosen: transport, "no trails", Explorer mode and
 * the list of via points. Everything can be changed and the route rebuilt from here.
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
            Text(tr("Маршрут", "Route"), style = MaterialTheme.typography.titleLarge)
            Text(
                tr("Откуда: ", "From: ") + (from?.let { coord6(it.lat) + ", " + coord6(it.lon) } ?: tr("не выбрано", "not set")),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                tr("Куда: ", "To: ") + (to?.let { coord6(it.lat) + ", " + coord6(it.lon) } ?: tr("не выбрано", "not set")),
                style = MaterialTheme.typography.bodySmall,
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
