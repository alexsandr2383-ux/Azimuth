package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.ui.components.AccordionSection
import ru.azimut.app.ui.components.DropdownRow
import ru.azimut.app.ui.components.InfoRow
import ru.azimut.app.ui.components.rememberTrackFilePicker
import ru.azimut.app.ui.tr

/**
 * The «Рельеф (DEM)» accordion, split out of `SettingsScreen.kt`.
 *
 * The DEM file list and the busy/progress flags are only read here, so they are local state; the
 * calculation point (`daylightCoords`) and the restore callback come from the screen.
 */
@Composable
fun SettingsTerrainSection(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    daylightCoords: Pair<Double, Double>?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onMessage: (String) -> Unit,
    scope: CoroutineScope,
    onDataRestored: () -> Unit,
) {
    val langEn = settings.language == "en"
    val importReadErrorMessage = tr("Не удалось прочитать файл.", "Could not read the file.")
    val msgDemOk = tr("DEM импортирован.", "DEM imported.")
    val msgDemDuplicate = tr("Такой DEM уже есть.", "This DEM is already imported.")
    val msgDemNoSpace = tr("Недостаточно места.", "Not enough free space.")
    val msgDemBad =
        tr(
            "Файл не является поддерживаемым DEM (.hgt/.tif).",
            "The file is not a supported DEM (.hgt/.tif).",
        )
    val msgDownloadCancelled = tr("Загрузка отменена.", "Download cancelled.")
    val msgNoNetwork = tr("Нет сети.", "No network.")
    val msgTilesDone = tr("Загружено тайлов: ", "Tiles downloaded: ")
    val msgErrors = tr("Ошибки: ", "Failed: ")
    val msgDemRemoved = tr("Удалено файлов DEM: ", "DEM files removed: ")

    AccordionSection(
        tr("Рельеф (DEM)", "Terrain (DEM)"),
        expanded,
        onToggle,
        icon = Icons.Filled.Terrain,
        iconTint = Color(0xFF33691E),
        summary = tr("NavData/dem", "NavData/dem"),
    ) {
        var demFiles by remember { mutableStateOf<List<ru.azimut.app.core.dem.DemImport.DemEntry>>(emptyList()) }
        LaunchedEffect(settings.expandedCategories) {
            demFiles =
                withContext(Dispatchers.IO) {
                    ru.azimut.app.core.dem.DemImport
                        .list()
                }
        }
        InfoRow(
            tr("Файлов DEM", "DEM files"),
            "${demFiles.size} · ${PlatformFiles.navDataRoot()}/dem",
        )
        Text(tr("Интенсивность рельефа", "Hillshade intensity"), style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = settings.hillshadeOpacity,
            onValueChange = { onSettingsChange(settings.copy(hillshadeOpacity = it)) },
            valueRange = 0.1f..0.8f,
        )
        var demBusy by remember { mutableStateOf(false) }
        var demProgress by remember { mutableStateOf<String?>(null) }
        val pickDem =
            rememberTrackFilePicker(
                onPicked = { fileName, _, bytes ->
                    if (bytes == null) {
                        onMessage(importReadErrorMessage)
                    } else {
                        demBusy = true
                        scope.launch {
                            val result =
                                withContext(Dispatchers.IO) {
                                    ru.azimut.app.core.dem.DemImport
                                        .importFromBytes(fileName, bytes)
                                }
                            demBusy = false
                            onMessage(
                                when (result) {
                                    ru.azimut.app.core.dem.DemImportResult.OK -> {
                                        onDataRestored()
                                        msgDemOk
                                    }
                                    ru.azimut.app.core.dem.DemImportResult.DUPLICATE -> msgDemDuplicate
                                    ru.azimut.app.core.dem.DemImportResult.NO_SPACE -> msgDemNoSpace
                                    else -> msgDemBad
                                },
                            )
                        }
                    }
                },
                onError = { onMessage(importReadErrorMessage) },
            )
        OutlinedButton(onClick = pickDem, enabled = !demBusy) {
            Text(tr("Импорт DEM (.hgt/.tif)", "Import DEM (.hgt/.tif)"))
        }
        Spacer(Modifier.height(8.dp))
        DropdownRow(
            tr("Источник загрузки", "Download source"),
            ru.azimut.app.core.dem.DemSources.builtIn
                .map { it.id to it.title(settings.language) } +
                listOf("custom" to tr("Свой URL", "Custom URL")),
            settings.demSource,
        ) { onSettingsChange(settings.copy(demSource = it)) }
        if (settings.demSource == "custom") {
            OutlinedTextField(
                value = settings.demUrlTemplate,
                onValueChange = { onSettingsChange(settings.copy(demUrlTemplate = it)) },
                label = { Text(tr("Шаблон URL ({tile})", "URL template ({tile})")) },
                singleLine = true,
            )
        }
        demProgress?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(
            enabled = !demBusy && daylightCoords != null,
            onClick = {
                val point = daylightCoords ?: return@OutlinedButton
                val def =
                    if (settings.demSource == "custom") {
                        ru.azimut.app.core.dem.DemSourceDef(
                            "custom",
                            "URL",
                            "URL",
                            settings.demUrlTemplate,
                        )
                    } else {
                        ru.azimut.app.core.dem.DemSources
                            .byId(settings.demSource)
                            ?: ru.azimut.app.core.dem.DemSources.builtIn
                                .first()
                    }
                demBusy = true
                scope.launch {
                    val plans =
                        withContext(Dispatchers.Default) {
                            ru.azimut.app.core.dem.DemImport.planTiles(
                                def,
                                settings.demUrlTemplate,
                                point.first - 1,
                                point.first + 1,
                                point.second - 1,
                                point.second + 1,
                            )
                        }
                    val demProgressPrefix = if (langEn) "DEM download: " else "Загрузка DEM: "
                    val outcome =
                        ru.azimut.app.core.dem.DemImport.downloadTiles(
                            plans,
                            onProgress = { done, total ->
                                demProgress = demProgressPrefix + "$done/$total"
                            },
                        )
                    demBusy = false
                    demProgress = null
                    onMessage(
                        when {
                            outcome.cancelled -> msgDownloadCancelled
                            outcome.offline && outcome.imported == 0 -> msgNoNetwork
                            else -> {
                                val errPart =
                                    if (outcome.errors.isEmpty()) {
                                        ""
                                    } else {
                                        "\n" + msgErrors + outcome.errors.joinToString("; ")
                                    }
                                val failedPart =
                                    if (outcome.failed.isEmpty() || outcome.errors.isNotEmpty()) {
                                        ""
                                    } else {
                                        "\n" + msgErrors + outcome.failed.joinToString(", ")
                                    }
                                msgTilesDone + "${outcome.imported}$errPart$failedPart"
                            }
                        },
                    )
                }
            },
        ) {
            Text(if (demBusy) tr("Загрузка…", "Downloading…") else tr("Скачать DEM вокруг меня (3×3 тайла)", "Download DEM around me (3×3 tiles)"))
        }
        if (demFiles.isNotEmpty()) {
            OutlinedButton(onClick = {
                demBusy = true
                scope.launch {
                    val removed =
                        withContext(Dispatchers.IO) {
                            demFiles.count {
                                ru.azimut.app.core.dem.DemImport
                                    .remove(it.name)
                            }
                        }
                    demBusy = false
                    onMessage(msgDemRemoved + removed)
                }
            }, enabled = !demBusy) {
                Text(tr("Удалить все DEM", "Remove all DEM"))
            }
        }
    }
}
