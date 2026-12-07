package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.formatCoord
import ru.azimut.app.ui.components.PhotoEditor
import ru.azimut.app.ui.components.PhotoStrip
import ru.azimut.app.ui.components.PlatformBackHandler
import ru.azimut.app.ui.components.PoiTypePicker
import ru.azimut.app.ui.components.plainTextClipEntry
import ru.azimut.app.ui.components.rememberSpeechInput
import ru.azimut.app.ui.components.VoiceEditor
import ru.azimut.app.ui.components.deletePhoto
import ru.azimut.app.ui.components.deleteVoice
import ru.azimut.app.ui.components.poiTypeLabel
import ru.azimut.app.ui.tr

@Composable
internal fun AddPointDialog(
    point: GeoPoint,
    photoQuality: String,
    voiceEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, photos: List<String>, voiceNotes: List<String>, type: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var photos by remember { mutableStateOf(emptyList<String>()) }
    var voiceNotes by remember { mutableStateOf(emptyList<String>()) }
    var type by remember { mutableStateOf(PoiTypes.OWN) }
    var speechTarget by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var speechError by remember { mutableStateOf(false) }
    val speech =
        rememberSpeechInput(
            onResult = { spoken ->
                speechTarget?.invoke(spoken)
                speechTarget = null
            },
            onError = { speechError = true },
        )
    val appendSpeech: (String, String) -> String = { existing, spoken ->
        if (existing.isBlank()) spoken else existing.trimEnd() + " " + spoken
    }
    val cancel = {
        photos.forEach(::deletePhoto)
        voiceNotes.forEach(::deleteVoice)
        onDismiss()
    }
    // The dialog is only composed while open, so «Back» always means "close".
    PlatformBackHandler(enabled = true) { cancel() }
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(tr("Новая точка", "New waypoint")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // The old LocalClipboardManager is deprecated and will be removed: use the suspend API.
                val coordsClipboard = LocalClipboard.current
                val coordsScope = rememberCoroutineScope()
                val coordsText =
                    formatCoord(point.lat, point.lon, dms = true) + "\n" +
                        formatCoord(point.lat, point.lon)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(formatCoord(point.lat, point.lon, dms = true), style = MaterialTheme.typography.bodySmall)
                        Text(formatCoord(point.lat, point.lon), style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = {
                        coordsScope.launch { coordsClipboard.setClipEntry(plainTextClipEntry(coordsText)) }
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = tr("Копировать координаты", "Copy coordinates"))
                    }
                    IconButton(onClick = {
                        ru.azimut.app.ui.components.Share
                            .shareText(coordsText)
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = tr("Поделиться координатами", "Share coordinates"))
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Название", "Name")) },
                    singleLine = true,
                    trailingIcon = {
                        if (speech.available) {
                            IconButton(
                                onClick = {
                                    speechError = false
                                    speechTarget = { spoken -> name = appendSpeech(name, spoken) }
                                    speech.listen()
                                },
                            ) {
                                Icon(Icons.Filled.Mic, contentDescription = tr("Название голосом", "Name by voice"))
                            }
                        }
                    },
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(tr("Описание", "Description")) },
                    minLines = 2,
                    trailingIcon = {
                        if (speech.available) {
                            IconButton(
                                onClick = {
                                    speechError = false
                                    speechTarget = { spoken -> description = appendSpeech(description, spoken) }
                                    speech.listen()
                                },
                            ) {
                                Icon(Icons.Filled.Mic, contentDescription = tr("Описание голосом", "Description by voice"))
                            }
                        }
                    },
                )
                if (speechError) {
                    Text(
                        tr(
                            "Не удалось распознать речь. Проверь микрофон и сервис распознавания.",
                            "Could not recognize speech. Check the microphone and the speech service.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                PoiTypePicker(selected = type, onSelect = { type = it })
                PhotoEditor(
                    photos = photos,
                    quality = photoQuality,
                    onAdded = { fileName, _ -> photos = photos + fileName },
                    onRemoved = {
                        photos = photos - it
                        deletePhoto(it)
                    },
                )
                if (voiceEnabled) {
                    VoiceEditor(
                        notes = voiceNotes,
                        onAdded = { voiceNotes = voiceNotes + it },
                        onRemoved = {
                            voiceNotes = voiceNotes - it
                            deleteVoice(it)
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, description, photos, voiceNotes, type) }) {
                Text(tr("Сохранить", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = cancel) { Text(tr("Отмена", "Cancel")) }
        },
    )
}

@Composable
internal fun WaypointInfoDialog(
    waypoint: Waypoint,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onNavigate: () -> Unit,
) {
    PlatformBackHandler(enabled = true) { onDismiss() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(waypoint.name.ifBlank { poiTypeLabel(waypoint.poiType) }) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(poiTypeLabel(waypoint.poiType), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(formatCoord(waypoint.lat, waypoint.lon, dms = true), style = MaterialTheme.typography.bodySmall)
                Text(formatCoord(waypoint.lat, waypoint.lon), style = MaterialTheme.typography.bodySmall)
                if (waypoint.description.isNotBlank()) {
                    Text(waypoint.description, style = MaterialTheme.typography.bodyMedium)
                }
                PhotoStrip(waypoint.photos)
                if (waypoint.voiceNotes.isNotEmpty()) {
                    Text(tr("Голосовые заметки: ${waypoint.voiceNotes.size}", "Voice notes: ${waypoint.voiceNotes.size}"), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onNavigate) { Text(tr("К точке", "Navigate")) } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(tr("Удалить", "Delete")) }
                TextButton(onClick = onDismiss) { Text(tr("Закрыть", "Close")) }
            }
        },
    )
}

@Composable
internal fun PlanSaveDialog(
    defaultName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onExport: (String) -> Unit,
) {
    var name by remember { mutableStateOf(defaultName) }
    PlatformBackHandler(enabled = true) { onDismiss() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Сохранить маршрут", "Save route")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Название", "Name")) },
                    singleLine = true,
                )
                Text(
                    tr(
                        "Маршрут попадёт в «Журнал поездок». GPX-файл можно перенести на телефон " +
                            "и открыть: Настройки → Данные → «Импорт GPX», затем Журнал → «Вести». " +
                            "Подробные карты полосы вокруг маршрута — кнопка «Карты вдоль маршрута».",
                        "The route goes to the trip journal. Copy the GPX file to the phone and import it: " +
                            "Settings → Data → Import GPX, then Journal → Navigate.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onSave(name) }) { Text(tr("В журнал", "To journal")) }
                TextButton(onClick = { onExport(name) }) { Text(tr("В журнал + GPX", "Journal + GPX")) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) } },
    )
}
