package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.gpx.Gpx
import ru.azimut.app.core.import.BatchImport
import ru.azimut.app.core.import.ObfReader
import ru.azimut.app.core.import.BatchOutcome
import ru.azimut.app.core.import.PointsIO
import ru.azimut.app.core.map.MapImportResult
import ru.azimut.app.core.map.UserMaps
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TrackSummary
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.storage.AutoScan
import ru.azimut.app.core.sync.LocalFolderStorage
import ru.azimut.app.ui.components.BackHeader
import ru.azimut.app.ui.components.gpxFileName
import ru.azimut.app.ui.components.rememberBytesSaver
import ru.azimut.app.ui.components.rememberFolderPicker
import ru.azimut.app.ui.components.rememberMapFilePicker
import ru.azimut.app.ui.components.rememberTrackFilePicker
import ru.azimut.app.ui.tr
import kotlin.coroutines.coroutineContext

private data class TrackExportResult(
    val saved: Int,
    val total: Int,
    val failed: List<String>,
)

/**
 * File name for one exported track: [gpxFileName] already replaces the characters
 * Windows rejects and appends ".gpx"; repeated names become "ride-2.gpx", "ride-3.gpx".
 */
internal fun trackFileName(
    name: String,
    attempt: Int = 1,
): String {
    val file = gpxFileName(name)
    if (attempt <= 1) return file
    return file.removeSuffix(".gpx") + "-$attempt.gpx"
}

private fun pointsMime(format: PointsIO.Format): String =
    when (format) {
        PointsIO.Format.GPX -> "application/gpx+xml"
        PointsIO.Format.KML -> "application/vnd.google-earth.kml+xml"
        PointsIO.Format.KMZ -> "application/vnd.google-earth.kmz"
        PointsIO.Format.CSV -> "text/csv"
        PointsIO.Format.GEOJSON -> "application/geo+json"
    }

/**
 * Desktop-only «Инструменты»: batch import of a folder, waypoint and track export,
 * and offline map import. The screen itself lives in commonMain like the rest of the
 * UI, but the navigation entry (≡ → Приложение → Инструменты) is added only when
 * [ru.azimut.app.core.platform.PlatformInfo.isDesktop], so Android never sees it.
 */
@Composable
fun ToolsScreen(
    points: List<Waypoint>,
    summaries: List<TrackSummary>,
    profile: String,
    /** Host persists the parsed tracks; the screen only reports what came out of the folder. */
    onImportTracks: (List<Track>) -> Unit,
    onImportPoints: (List<Waypoint>) -> Unit,
    /** Journal entry loader; must stay off the UI thread, so it is called inside Dispatchers.IO. */
    onLoadTrack: suspend (String) -> Track?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    var message by remember { mutableStateOf<String?>(null) }
    var obfRunning by remember { mutableStateOf(false) }
    var obfResult by remember { mutableStateOf<ObfReader.PoiResult?>(null) }
    var obfSource by remember { mutableStateOf("") }
    var importRunning by remember { mutableStateOf(false) }
    var importJob by remember { mutableStateOf<Job?>(null) }
    var importDone by remember { mutableIntStateOf(0) }
    var importTotal by remember { mutableIntStateOf(0) }
    var importFile by remember { mutableStateOf("") }
    var importFolder by remember { mutableStateOf<String?>(null) }
    var importOutcome by remember { mutableStateOf<BatchOutcome?>(null) }

    var trackRunning by remember { mutableStateOf(false) }
    var trackDone by remember { mutableIntStateOf(0) }
    var trackTotal by remember { mutableIntStateOf(0) }
    var trackResult by remember { mutableStateOf<TrackExportResult?>(null) }

    var convertRunning by remember { mutableStateOf(false) }

    // tr() is composable: hoist every string used from onClick/onPicked/launch lambdas.
    val importCancelledMessage = tr("Импорт отменён.", "Import cancelled.")
    val importFailedMessage = tr("Не удалось импортировать папку.", "Could not import the folder.")
    val readFailedMessage = tr("Не удалось прочитать файл.", "Could not read the file.")
    val saveFailedMessage = tr("Не удалось сохранить файл.", "Could not save the file.")
    val savedPrefix = tr("Сохранено: ", "Saved: ")
    val mapCopyFailedMessage = tr("Не удалось скопировать файл карты.", "Could not copy the map file.")
    val obfEmptyMessage = tr("В этом файле не нашлось точек POI.", "This file has no POI.")
    val mapConvertedPrefix = tr("Карта конвертирована: ", "Map converted: ")
    val mapConvertFailedMessage =
        tr(
            "Не удалось конвертировать базу тайлов (нужен растровый .sqlitedb или .gpkg).",
            "Could not convert the tile database (a raster .sqlitedb or .gpkg is required).",
        )
    val mapVectorMessage =
        tr(
            "векторные .mbtiles пока не поддерживаются",
            "vector .mbtiles are not supported yet",
        )
    val mapBrokenMessage = tr("не является файлом MBTiles", "is not an MBTiles file")
    val mapsImportedLabel = tr("Импортировано карт", "Imported maps")

    val saveBytes =
        rememberBytesSaver(
            onSaved = { saved -> message = savedPrefix + saved },
            onError = { message = saveFailedMessage },
        )
    val pointsExportTitle = tr("Точки Azimuth", "Azimuth waypoints")

    fun exportPoints(format: PointsIO.Format) {
        if (points.isEmpty()) return
        val title = pointsExportTitle
        scope.launch {
            // Serializing thousands of POIs belongs off the UI thread; the saver dialog opens on it.
            val (ext, bytes) = withContext(Dispatchers.IO) { PointsIO.export(format, points, title) }
            val date =
                Clock.System
                    .now()
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                    .date
            saveBytes("points-$date$ext", bytes, pointsMime(format))
        }
    }

    fun startImport(folder: String) {
        if (importRunning) return
        importFolder = folder
        importRunning = true
        importDone = 0
        importTotal = 0
        importFile = ""
        importJob =
            scope.launch {
                val context = coroutineContext
                try {
                    val outcome =
                        withContext(Dispatchers.IO) {
                            BatchImport.fromFolder(
                                location = folder,
                                profile = profile,
                                onProgress = { done, total, name ->
                                    // BatchImport is blocking once started: the cancel button only
                                    // takes effect when this checkpoint throws.
                                    context.ensureActive()
                                    importDone = done
                                    importTotal = total
                                    importFile = name
                                },
                            )
                        }
                    onImportTracks(outcome.tracks)
                    onImportPoints(outcome.waypoints)
                    importOutcome = outcome
                } catch (_: CancellationException) {
                    message = importCancelledMessage
                } catch (_: Throwable) {
                    message = importFailedMessage
                } finally {
                    importRunning = false
                    importJob = null
                }
            }
    }

    fun startTrackExport(folder: String) {
        if (trackRunning || summaries.isEmpty()) return
        val snapshot = summaries
        trackRunning = true
        trackDone = 0
        trackTotal = snapshot.size
        scope.launch {
            var saved = 0
            val failed = mutableListOf<String>()
            try {
                withContext(Dispatchers.IO) {
                    val storage = LocalFolderStorage(folder)
                    // Existing files count too: an export must never silently overwrite one.
                    val used =
                        storage
                            .listAll()
                            .map { entry ->
                                entry.path
                                    .substringAfterLast('/')
                                    .substringAfterLast('\\')
                                    .lowercase()
                            }.toMutableSet()
                    snapshot.forEachIndexed { index, summary ->
                        val track = runCatching { onLoadTrack(summary.id) }.getOrNull()
                        if (track == null) {
                            failed += summary.name
                        } else {
                            var attempt = 1
                            var fileName = trackFileName(track.name, attempt)
                            while (!used.add(fileName.lowercase())) {
                                attempt += 1
                                fileName = trackFileName(track.name, attempt)
                            }
                            val ok =
                                runCatching {
                                    storage.write(fileName, Gpx.writeTrack(track).toByteArray(Charsets.UTF_8))
                                }.getOrDefault(false)
                            if (ok) saved += 1 else failed += summary.name
                        }
                        trackDone = index + 1
                    }
                }
            } finally {
                trackRunning = false
            }
            trackResult = TrackExportResult(saved, snapshot.size, failed)
        }
    }

    val pickImportFolder = rememberFolderPicker { folder -> startImport(folder) }
    val pickTrackFolder = rememberFolderPicker { folder -> startTrackExport(folder) }

    // MBTiles: the desktop picker already copies the files into NavData/maps; we only validate them.
    val pickMap =
        rememberMapFilePicker(
            onImported = { names ->
                val results = names.map { it to UserMaps.checkImported(it) }
                UserMaps.refresh()
                val ok = results.filter { it.second == MapImportResult.OK }.map { it.first }
                val problems =
                    results.filter { it.second != MapImportResult.OK }.map { (name, result) ->
                        "$name: " + if (result == MapImportResult.VECTOR) mapVectorMessage else mapBrokenMessage
                    }
                message = (listOf("$mapsImportedLabel: ${ok.size}.") + problems).joinToString("\n")
            },
            onError = { message = mapCopyFailedMessage },
        )

    // .sqlitedb/.gpkg must be staged into NavData/import first, exactly like the settings screen does.
    val pickTileDb =
        rememberTrackFilePicker(
            onPicked = { fileName, _, bytes ->
                if (bytes == null) {
                    message = readFailedMessage
                } else if (!convertRunning) {
                    convertRunning = true
                    scope.launch {
                        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
                        val ok =
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    PlatformFiles.writeBytes("import/$safeName", bytes)
                                    AutoScan.importTileDb(safeName)
                                }.getOrDefault(false)
                            }
                        withContext(Dispatchers.IO) { PlatformFiles.delete("import/$safeName") }
                        convertRunning = false
                        if (ok) {
                            UserMaps.refresh()
                            message = mapConvertedPrefix + safeName.substringBeforeLast('.') + ".mbtiles"
                        } else {
                            message = mapConvertFailedMessage
                        }
                    }
                }
            },
            onError = { message = readFailedMessage },
        )

    // OsmAnd offline map: the same reader the Python tool used, now built in.
    val pickObf =
        rememberTrackFilePicker(
            onPicked = { fileName, _, bytes ->
                val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
                if (bytes == null) {
                    message = readFailedMessage
                } else if (!obfRunning) {
                    obfRunning = true
                    scope.launch {
                        val result =
                            withContext(Dispatchers.Default) {
                                runCatching { ObfReader.readPois(bytes, topPerCategory = 400) }.getOrNull()
                            }
                        obfRunning = false
                        if (result == null || result.waypoints.isEmpty()) {
                            message = obfEmptyMessage
                        } else {
                            obfSource = safeName
                            obfResult = result
                        }
                    }
                }
            },
            onError = { message = readFailedMessage },
        )
    Column(Modifier.fillMaxSize()) {
        BackHeader(tr("Инструменты", "Tools"), onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            SettingsGroupLabel(tr("Импорт из папки", "Folder import"))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    tr(
                        "Разберите целую папку: GPX, KML/KMZ, TCX, GeoJSON, WPT, OSF. " +
                            "Файлы читаются по одному, битые попадают в отчёт.",
                        "Import a whole folder: GPX, KML/KMZ, TCX, GeoJSON, WPT, OSF. " +
                            "Files are read one by one; broken ones are listed in the report.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = pickImportFolder, enabled = !importRunning) {
                        Text(tr("Выбрать папку…", "Choose folder…"))
                    }
                    if (importRunning) {
                        TextButton(onClick = { importJob?.cancel() }) { Text(tr("Отмена", "Cancel")) }
                    }
                }
                if (importRunning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = {
                            if (importTotal > 0) importDone.toFloat() / importTotal.toFloat() else 0f
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (importFile.isBlank()) {
                            "$importDone/$importTotal"
                        } else {
                            "$importDone/$importTotal · $importFile"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    importFolder?.let { folder ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            tr("Папка: ", "Folder: ") + folder,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            SettingsGroupLabel(tr("Экспорт точек", "Waypoint export"))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    tr("Точек: ${points.size}", "Waypoints: ${points.size}"),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportPoints(PointsIO.Format.GPX) }, enabled = points.isNotEmpty()) {
                        Text("GPX")
                    }
                    OutlinedButton(onClick = { exportPoints(PointsIO.Format.CSV) }, enabled = points.isNotEmpty()) {
                        Text("CSV")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { exportPoints(PointsIO.Format.GEOJSON) },
                        enabled = points.isNotEmpty(),
                    ) { Text("GeoJSON") }
                    OutlinedButton(onClick = { exportPoints(PointsIO.Format.KML) }, enabled = points.isNotEmpty()) {
                        Text("KML")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    tr(
                        "Имя файла: points-ГГГГ-ММ-ДД.<расширение>",
                        "File name: points-YYYY-MM-DD.<extension>",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsGroupLabel(tr("Экспорт треков", "Track export"))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    tr("Треков в журнале: ${summaries.size}", "Tracks in the journal: ${summaries.size}"),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = pickTrackFolder,
                    enabled = summaries.isNotEmpty() && !trackRunning,
                ) {
                    Text(tr("Все треки в папку…", "All tracks to a folder…"))
                }
                if (trackRunning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = {
                            if (trackTotal > 0) trackDone.toFloat() / trackTotal.toFloat() else 0f
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("$trackDone/$trackTotal", style = MaterialTheme.typography.bodySmall)
                }
            }

            SettingsGroupLabel(tr("Карты", "Maps"))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    tr(
                        "Растровые .mbtiles кладутся в NavData/maps; .sqlitedb и .gpkg " +
                            "конвертируются в .mbtiles.",
                        "Raster .mbtiles go to NavData/maps; .sqlitedb and .gpkg are converted to .mbtiles.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = pickMap) {
                    Text(tr("Импортировать .mbtiles…", "Import .mbtiles…"))
                }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = pickTileDb, enabled = !convertRunning) {
                    Text(tr("Конвертировать .sqlitedb/.gpkg…", "Convert .sqlitedb/.gpkg…"))
                }
            }
            SettingsGroupLabel(tr("POI из карты OsmAnd", "POI from an OsmAnd map"))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    tr(
                        "Файл .obf из папки OsmAnd (Android/data/net.osmand.plus/files). " +
                            "Берутся только именованные точки, до 400 самых заметных на категорию.",
                        "An .obf file from OsmAnd's files folder. Named points only, " +
                            "up to 400 top-ranked per category.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = pickObf, enabled = !obfRunning) {
                    Text(tr("Выбрать .obf…", "Choose .obf…"))
                }
            }
        }
    }

    obfResult?.let { result ->
        AlertDialog(
            onDismissRequest = { obfResult = null },
            title = { Text(tr("POI из .obf", "POI from .obf")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(obfSource, style = MaterialTheme.typography.labelMedium)
                    Text(
                        tr(
                            "Найдено ${result.waypoints.size} точек (всего в карте ${result.total}).",
                            "Found ${result.waypoints.size} points (${result.total} in the map).",
                        ),
                    )
                    result.categories.entries.sortedByDescending { it.value }.take(8).forEach { (type, count) ->
                        Text(
                            "$type: $count",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val points = result.waypoints.map { it.copy(source = obfSource) }
                    obfResult = null
                    onImportPoints(points)
                }) { Text(tr("Добавить в точки", "Add as waypoints")) }
            },
            dismissButton = {
                TextButton(onClick = { obfResult = null }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }

    importOutcome?.let { outcome ->
        AlertDialog(
            onDismissRequest = { importOutcome = null },
            title = { Text(tr("Импорт из папки", "Folder import")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        tr(
                            "Файлов ${outcome.totalFiles}, импортировано ${outcome.importedFiles}, " +
                                "треков ${outcome.tracks.size}, точек ${outcome.waypoints.size}, " +
                                "ошибок ${outcome.failed.size}",
                            "Files ${outcome.totalFiles}, imported ${outcome.importedFiles}, " +
                                "tracks ${outcome.tracks.size}, waypoints ${outcome.waypoints.size}, " +
                                "errors ${outcome.failed.size}",
                        ),
                    )
                    if (outcome.failed.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(tr("Ошибки:", "Failed:"), style = MaterialTheme.typography.labelLarge)
                        outcome.failed.take(10).forEach { path ->
                            Text(
                                path.substringAfterLast('/').substringAfterLast('\\'),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (outcome.failed.size > 10) {
                            Text(
                                "… +${outcome.failed.size - 10}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    importOutcome = null
                    importFolder?.let { folder -> startImport(folder) }
                }) { Text(tr("Повторить", "Retry")) }
            },
            dismissButton = {
                TextButton(onClick = { importOutcome = null }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }

    trackResult?.let { result ->
        AlertDialog(
            onDismissRequest = { trackResult = null },
            title = { Text(tr("Экспорт треков", "Track export")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        tr(
                            "Сохранено ${result.saved} из ${result.total}, ошибок ${result.failed.size}",
                            "Saved ${result.saved} of ${result.total}, errors ${result.failed.size}",
                        ),
                    )
                    result.failed.take(10).forEach { name ->
                        Text(
                            name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (result.failed.size > 10) {
                        Text("… +${result.failed.size - 10}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackResult = null }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
            text = { Text(text) },
        )
    }
}
