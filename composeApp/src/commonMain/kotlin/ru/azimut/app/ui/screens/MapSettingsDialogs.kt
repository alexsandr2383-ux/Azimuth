package ru.azimut.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.ui.tr
import kotlin.math.roundToInt

/** Which map buttons are visible (POI, tracks, layers, search, rail, recenter). */
@Composable
internal fun MapButtonsDialog(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val items =
        listOf(
            "poi" to tr("Точки POI", "POI points"),
            "tracks" to tr("Треки на карте", "Tracks on the map"),
            "layers" to tr("Слои", "Layers"),
            "search" to tr("Поиск", "Search"),
            "rail" to tr("Запись и маршрут", "Recording and route"),
            "recenter" to tr("К текущему месту", "Back to location"),
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Кнопки на экране", "Buttons on screen")) },
        text = {
            Column {
                items.forEach { (id, label) ->
                    val visible = id !in settings.hiddenControls
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next =
                                    if (visible) {
                                        settings.hiddenControls + id
                                    } else {
                                        settings.hiddenControls - id
                                    }
                                onSettingsChange(settings.copy(hiddenControls = next))
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = visible,
                            onCheckedChange = {
                                val next =
                                    if (it) settings.hiddenControls - id else settings.hiddenControls + id
                                onSettingsChange(settings.copy(hiddenControls = next))
                            },
                        )
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Готово", "Done")) }
        },
    )
}

/** «Данные района»: terrain/POI/photos/zones download plus relief and zone visibility sliders. */
@Composable
internal fun MapAreaDataDialog(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onRequestData: () -> Unit,
    onPoiFetch: () -> Unit,
    onPhotoFetch: () -> Unit,
    onZonesFetch: () -> Unit,
    photoFetchBusy: Boolean,
    zonesFetchBusy: Boolean,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Данные района", "District data")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = onRequestData) {
                    Text(tr("Загрузить рельеф (DEM) и зоны запретов", "Download terrain (DEM) and restriction zones"))
                }
                TextButton(onClick = onPoiFetch) {
                    Text(tr("POI этой области (OpenStreetMap)", "POI of this area (OpenStreetMap)"))
                }
                TextButton(enabled = !photoFetchBusy, onClick = onPhotoFetch) {
                    Text(
                        if (photoFetchBusy) {
                            tr("Загрузка фото…", "Fetching photos…")
                        } else {
                            tr("Фото Wikimedia этой области", "Wikimedia photos of this area")
                        },
                    )
                }
                TextButton(enabled = !zonesFetchBusy, onClick = onZonesFetch) {
                    Text(
                        if (zonesFetchBusy) {
                            tr("Загрузка зон ООПТ…", "Fetching protected zones…")
                        } else {
                            tr("Зоны ООПТ этой области (OSM)", "Protected zones here (OSM)")
                        },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Рельеф (тени и уклоны)", "Terrain (hillshade and slopes)"), modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.hillshade || settings.slopeOverlay,
                        onCheckedChange = { on ->
                            onSettingsChange(settings.copy(hillshade = on, slopeOverlay = on))
                        },
                    )
                }
                Text(
                    tr("Видимость рельефа: ", "Terrain visibility: ") +
                        "${(settings.demOpacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.demOpacity,
                    // Moving the slider implies "show me the relief", otherwise it looks broken.
                    onValueChange = {
                        onSettingsChange(settings.copy(demOpacity = it, hillshade = true, slopeOverlay = true))
                    },
                    valueRange = 0.1f..1f,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Особые зоны (ООПТ)", "Special zones (protected)"), modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.showProtected,
                        onCheckedChange = { onSettingsChange(settings.copy(showProtected = it)) },
                    )
                }
                Text(
                    tr("Видимость зон: ", "Zone visibility: ") +
                        "${(settings.zoneOpacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.zoneOpacity,
                    onValueChange = { onSettingsChange(settings.copy(zoneOpacity = it, showProtected = true)) },
                    valueRange = 0.1f..1f,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Закрыть", "Close")) } },
    )
}
