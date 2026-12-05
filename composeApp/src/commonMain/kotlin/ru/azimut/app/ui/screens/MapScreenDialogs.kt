package ru.azimut.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.ui.components.poiTypeLabel
import ru.azimut.app.ui.tr

/**
 * Dialogs that were inlined in [MapScreen] (`MapScreen.kt`): each one owns no state, so it can be
 * moved out without touching behaviour. [MapScreen] keeps the state and passes callbacks in.
 */

@Composable
internal fun RenameTrackDialog(
    text: String,
    onTextChange: (String) -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Переименовать трек", "Rename track")) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                singleLine = true,
                label = { Text(tr("Название", "Name")) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val name = text.trim()
                    if (name.isNotEmpty()) onSave(name)
                    onDismiss()
                },
            ) { Text(tr("Сохранить", "Save")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
        },
    )
}

@Composable
internal fun PoiTypesDialog(
    selected: Set<String>,
    counts: Map<String, Int>,
    onToggle: (String) -> Unit,
    onAll: () -> Unit,
    onNone: () -> Unit,
    /** Quick presets: only geocaches or only competition points. */
    onOnly: (Set<String>) -> Unit = {},
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Типы POI", "POI types")) },
        text = {
            Column(
                modifier =
                    Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onOnly(setOf(PoiTypes.CACHE)) }) {
                        Text(tr("Только тайники", "Caches only"))
                    }
                    TextButton(onClick = { onOnly(setOf(PoiTypes.COMPETITION)) }) {
                        Text(tr("Только КП", "CP only"))
                    }
                }
                PoiTypes.ALL.forEach { type ->
                    val checked = type in selected
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(type) }
                                .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text(
                            poiTypeLabel(type),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            (counts[type] ?: 0).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Готово", "Done"))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onAll) { Text(tr("Все", "All")) }
                TextButton(onClick = onNone) { Text(tr("Ничего", "None")) }
            }
        },
    )
}

@Composable
internal fun TrailWarningDialog(
    result: RouteResult,
    onDismiss: () -> Unit,
    onAvoidTrails: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("На маршруте есть тропы", "The route uses trails")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                routeWarnings(result).forEach { Text("⚠ $it") }
                Text(
                    tr(
                        "Участки-тропы показаны оранжевым пунктиром. Это не дорога: возможны " +
                            "узкие и сложные места, а также запрет проезда на мототехнике.",
                        "Trail sections are drawn as an orange dashed line. They are not roads: " +
                            "expect narrow, technical spots and possible bans on motor vehicles.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onAvoidTrails != null) {
                    TextButton(onClick = onAvoidTrails) {
                        Text(tr("Без троп", "Avoid trails"))
                    }
                }
                TextButton(onClick = onDismiss) { Text(tr("Понятно", "Got it")) }
            }
        },
    )
}

/**
 * "Get me out" targets: the caller decides what to offer and formats the distance, so the dialog
 * stays free of recorder and settings state.
 */
@Composable
internal fun ExitHereDialog(
    targets: List<Triple<String, GeoPoint, String?>>,
    onPick: (GeoPoint) -> Unit,
    /** Searches OSM for the nearest road and routes there instead of a saved target. */
    onFindRoad: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Выйти отсюда", "Get me out")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    tr(
                        "Куда строим безопасный маршрут? Будет построен офлайн-маршрут по данным BRouter.",
                        "Where should we route to? An offline BRouter route will be built.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (targets.isEmpty()) {
                    Text(tr("Нет сохранённых целей.", "No saved targets."))
                }
                if (onFindRoad != null) {
                    TextButton(onClick = {
                        onFindRoad()
                        onDismiss()
                    }) {
                        Text(
                            tr("Ближайшая дорога (поиск по OSM)", "Nearest road (search OSM)"),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start,
                        )
                    }
                }
                targets.forEach { (title, target, distance) ->
                    TextButton(
                        onClick = {
                            onPick(target)
                            onDismiss()
                        },
                    ) {
                        Text(
                            buildString {
                                append(title)
                                if (distance != null) append(" · " + distance)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
        },
    )
}
