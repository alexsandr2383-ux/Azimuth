package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.graphics.Color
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.ai.AiProvider
import ru.azimut.app.core.ai.AiProviders
import ru.azimut.app.core.gpx.GpxImportOutcome
import ru.azimut.app.core.location.TrackRecorder
import ru.azimut.app.core.map.MapImportResult
import ru.azimut.app.core.map.MapStyles
import ru.azimut.app.core.map.UserMaps
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.TransportProfile
import ru.azimut.app.core.sync.SecretStore
import ru.azimut.app.core.model.formatCoord
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.platform.PlatformLocation
import ru.azimut.app.core.platform.SIMULATOR_SOURCE
import ru.azimut.app.core.storage.Backup
import ru.azimut.app.core.storage.BackupEntry
import ru.azimut.app.ui.components.PlatformBackHandler
import ru.azimut.app.ui.components.AccordionSection
import ru.azimut.app.ui.components.BackHeader
import ru.azimut.app.ui.components.ChoiceRow
import ru.azimut.app.ui.components.DropdownRow
import ru.azimut.app.ui.components.InfoRow
import ru.azimut.app.ui.components.SwitchRow
import ru.azimut.app.ui.components.rememberMapFilePicker
import ru.azimut.app.ui.components.rememberFolderPicker
import ru.azimut.app.ui.components.rememberGpxSaver
import ru.azimut.app.ui.components.rememberTrackFilePicker
import ru.azimut.app.ui.tr

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onImportGpx: suspend (fileName: String, xml: String) -> GpxImportOutcome,
    onOpenAbout: () -> Unit,
    onOpenHelp: () -> Unit,
    onDataRestored: () -> Unit,
    onBack: () -> Unit,
) {
    var message by remember { mutableStateOf<String?>(null) }
    // Hoisted message strings: tr() is composable and cannot run inside onClick/launch lambdas.
    val msgMapConverted = tr("Карта конвертирована: ", "Map converted: ")
    val msgTileDbFailed =
        tr(
            "Не удалось конвертировать базу тайлов (нужен растровый .sqlitedb или .gpkg).",
            "Could not convert the tile database (a raster .sqlitedb or .gpkg is required).",
        )
    val msgZoneRemoved = tr("Слой удалён: ", "Layer removed: ")
    val msgOoptOk = tr("Слой ООПТ импортирован.", "Protected layer imported.")
    val msgOoptFailed = tr("Не удалось разобрать GeoJSON с полигонами.", "Could not parse the polygons GeoJSON.")
    val msgXyzAdded = tr("Источник добавлен. Он появится в «Слои».", "Source added. It appears in Layers.")
    val msgXyzInvalid = tr("Нужны название и URL с {z}/{x}/{y}.", "Provide a name and a URL with {z}/{x}/{y}.")
    val removeLabel = tr("Удалить", "Remove")
    val msgZonesDone = tr("Загружено зон из OSM: ", "Zones fetched from OSM: ")
    val msgZonesNone = tr("В этом районе OSM зон не найдено.", "No OSM zones in this area.")
    val msgZonesNoNet = tr("Нет сети.", "No network.")
    val msgZonesBusy = tr("Сервер Overpass перегружен, попробуйте позже.", "The Overpass server is busy, try later.")
    val msgZonesFail = tr("Не удалось загрузить зоны.", "Could not fetch the zones.")
    var importing by remember { mutableStateOf(false) }
    var backupBusy by remember { mutableStateOf(false) }
    var restoreChoices by remember { mutableStateOf<List<BackupEntry>?>(null) }
    // Reading the whole recorder state here made the entire (heavy) settings screen recompose on
    // every GPS fix, which on this class of phone stalled input for seconds. Only two coarse
    // values are taken, and they update only when they really change.
    var recording by remember { mutableStateOf(false) }
    var lastFixCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(Unit) {
        TrackRecorder.state
            .map { it.recording }
            .distinctUntilChanged()
            .collect { recording = it }
    }
    LaunchedEffect(Unit) {
        TrackRecorder.state
            .map { state ->
                // ~100 m buckets: GPS jitter while standing still must not recompose this screen.
                state.lastFix?.let { fix -> (fix.lat * 1000).toInt() to (fix.lon * 1000).toInt() }
            }.distinctUntilChanged()
            .collect { bucket ->
                lastFixCoords =
                    bucket?.let { (lat, lon) -> lat / 1000.0 to lon / 1000.0 }
            }
    }
    var showLog by remember { mutableStateOf(false) }
    var exportAllBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val exportedPrefix = tr("Экспортировано: ", "Exported: ")
    val saveFileFailed = tr("Не удалось сохранить файл.", "Could not save the file.")
    val noTracksToExport = tr("Нет треков для экспорта.", "No tracks to export.")
    val saveAllGpx =
        rememberGpxSaver(
            onSaved = { message = exportedPrefix + it },
            onError = { message = saveFileFailed },
        )

    val rallySavedMessage = tr("Rally point сохранён.", "Rally point saved.")
    val noFixMessage = tr("Нет GPS-фикса.", "No GPS fix.")
    val baseSavedMessage = tr("База сохранена.", "Base saved.")
    val restoreBlockedMessage = tr("Сначала остановите запись.", "Stop recording first.")
    val restoreFailedMessage = tr("Не удалось восстановить данные.", "Could not restore the data.")
    val restoreDoneMessage = tr("Данные восстановлены.", "Data restored.")
    val importReadErrorMessage = tr("Не удалось прочитать файл.", "Could not read the file.")
    val pickExportFolder =
        rememberFolderPicker { location ->
            onSettingsChange(settings.copy(autoExportFolder = location))
        }

    val mapImportFailedMessage = tr("Не удалось скопировать файл карты.", "Could not copy the map file.")
    val mapVectorMessage =
        tr(
            "векторные .mbtiles пока не поддерживаются",
            "vector .mbtiles are not supported yet",
        )
    val mapBrokenMessage = tr("не является файлом MBTiles", "is not an MBTiles file")
    val mapImportedLabel = tr("Импортировано карт", "Imported maps")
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
                message = (listOf("$mapImportedLabel: ${ok.size}.") + problems).joinToString("\n")
                ok.firstOrNull()?.let {
                    onSettingsChange(
                        settings.copy(mapLayer = "base", mapStyle = UserMaps.PREFIX + it, overlayEnabled = false),
                    )
                }
            },
            onError = { message = mapImportFailedMessage },
        )

    fun setExpanded(id: String) {
        val set = settings.expandedCategories.toMutableSet()
        if (!set.add(id)) set.remove(id)
        onSettingsChange(settings.copy(expandedCategories = set.toList()))
    }

    fun expanded(id: String) = settings.expandedCategories.contains(id)

    val timeZone = TimeZone.currentSystemDefault()
    val daylightCoords =
        lastFixCoords
            ?: settings.basePoint?.let { it.lat to it.lon }

    // Компактный вид: только часто нужные секции; «Подробно» показывает все.
    val compact = !settings.detailedSettings
    Column(Modifier.fillMaxSize()) {
        BackHeader(tr("Настройки", "Settings"), onBack)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = {
                onSettingsChange(settings.copy(detailedSettings = !settings.detailedSettings))
            }) {
                Text(
                    if (compact) {
                        tr("Подробные настройки", "Detailed settings")
                    } else {
                        tr("Компактный вид", "Compact view")
                    },
                )
            }
        }
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
        ) {
            SettingsGroupLabel(tr("Карта", "Map"))
            AccordionSection(
                tr("Карты и слои", "Maps & layers"),
                expanded("maps"),
                { setExpanded("maps") },
                icon = Icons.Filled.Layers,
                iconTint = Color(0xFF2E7D32),
                summary = if (settings.mapLayer == "satellite") tr("Спутник", "Satellite") else tr("Базовая", "Base"),
            ) {
                ChoiceRow(
                    tr("Слой карты", "Map layer"),
                    listOf("base" to tr("Базовая", "Base"), "satellite" to tr("Спутник", "Satellite")),
                    settings.mapLayer,
                ) { onSettingsChange(settings.copy(mapLayer = it)) }
                DropdownRow(
                    tr("Стиль базовой карты", "Base map style"),
                    MapStyles.all.map { it.id to it.title(settings.language) } +
                        ru.azimut.app.core.map.UserXyz
                            .asStyles()
                            .map { it.id to it.title(settings.language) },
                    settings.mapStyle,
                ) { onSettingsChange(settings.copy(mapLayer = "base", mapStyle = it)) }
                Text(tr("Прозрачность слоя", "Layer opacity"), style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = settings.mapOpacity,
                    onValueChange = { onSettingsChange(settings.copy(mapOpacity = it)) },
                    valueRange = 0.2f..1f,
                )
                Text(
                    tr("Прозрачность спутника поверх карты", "Satellite overlay opacity"),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Slider(
                    value = settings.overlayOpacity,
                    onValueChange = { onSettingsChange(settings.copy(overlayOpacity = it)) },
                    valueRange = 0f..1f,
                )
                SwitchRow(
                    tr("Только кэш (без сети)", "Cache only (no network)"),
                    settings.cacheOnly,
                    { onSettingsChange(settings.copy(cacheOnly = it)) },
                    tr(
                        "Карта не ходит в сеть за тайлами, показывает скачанное",
                        "The map never fetches tiles online and shows what is already cached",
                    ),
                )
                SwitchRow(
                    tr("Автосканирование файлов", "Auto-scan files"),
                    settings.autoScan,
                    { onSettingsChange(settings.copy(autoScan = it)) },
                    tr("Искать GPX и карты в доверенных папках", "Scan trusted folders for GPX and maps"),
                )
                SwitchRow(
                    tr("Искать в выбранных папках", "Scan picked folders"),
                    settings.phoneScan,
                    { onSettingsChange(settings.copy(phoneScan = it)) },
                    tr(
                        "GPX, карты и DEM в папках, которые вы отметили",
                        "GPX, maps and DEM in the folders you picked",
                    ),
                )
                if (settings.phoneScan) {
                    val folderCount = PlatformFiles.scanFolderCount()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { PlatformFiles.pickScanFolder() }) {
                            Text(
                                tr(
                                    "Добавить папку для поиска (выбрано: $folderCount)",
                                    "Add a folder to scan (picked: $folderCount)",
                                ),
                            )
                        }
                        if (folderCount > 0) {
                            TextButton(onClick = { PlatformFiles.clearScanFolders() }) {
                                Text(tr("Убрать папки", "Remove folders"))
                            }
                        }
                    }
                }
                SwitchRow(
                    tr("Отрисовка рельефа (хиллшейд)", "Hillshade overlay"),
                    settings.hillshade,
                    { onSettingsChange(settings.copy(hillshade = it)) },
                    tr(
                        "Затенение по импортированному DEM, от zoom 9",
                        "Shading from the imported DEM, from zoom 9",
                    ),
                )
                InfoRow(tr("DEM-подложка", "DEM basemap"), "Copernicus GLO-30 / GLO-90")
                InfoRow(
                    tr("Рельеф", "Terrain"),
                    tr("OpenTopoMap и Esri Topo — с горизонталями", "OpenTopoMap and Esri Topo include contours"),
                )
                InfoRow(
                    tr("Офлайн OSM", "OSM offline"),
                    tr("кэш просмотренных тайлов; массовая загрузка недоступна", "viewed tiles cache; bulk download unavailable"),
                )
                InfoRow(
                    tr("Офлайн-карты", "Offline maps"),
                    UserMaps.stylesFlow
                        .collectAsState()
                        .value.size
                        .let { n -> tr("$n шт. в NavData/maps", "$n in NavData/maps") },
                )
                OutlinedButton(onClick = pickMap) { Text(tr("Импорт карты (.mbtiles)", "Import map (.mbtiles)")) }
                val pickTileDb =
                    rememberTrackFilePicker(
                        onPicked = { fileName, _, bytes ->
                            if (bytes == null) {
                                message = importReadErrorMessage
                            } else {
                                importing = true
                                scope.launch {
                                    val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
                                    val ok =
                                        withContext(Dispatchers.IO) {
                                            runCatching {
                                                PlatformFiles.writeBytes("import/$safeName", bytes)
                                                ru.azimut.app.core.storage.AutoScan
                                                    .importTileDb(safeName)
                                            }.getOrDefault(false)
                                        }
                                    PlatformFiles.delete("import/$safeName")
                                    importing = false
                                    if (ok) {
                                        UserMaps.refresh()
                                        message = msgMapConverted + safeName.substringBeforeLast('.') + ".mbtiles"
                                    } else {
                                        message = msgTileDbFailed
                                    }
                                }
                            }
                        },
                        onError = { message = importReadErrorMessage },
                    )
                OutlinedButton(onClick = pickTileDb, enabled = !importing) {
                    Text(tr("Конвертировать .sqlitedb/.gpkg", "Convert .sqlitedb/.gpkg"))
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    tr("POI вместе с областью карт", "POI with map area download"),
                    settings.poiAutoLoad,
                    { onSettingsChange(settings.copy(poiAutoLoad = it)) },
                    tr(
                        "При скачивании области карт загружать точки интереса (нужна сеть)",
                        "When downloading a map area, fetch POI for it too (needs network)",
                    ),
                )
            }

            if (!compact) {
                AccordionSection(
                    tr("Ориентация карты", "Map orientation"),
                    expanded("orientation"),
                    { setExpanded("orientation") },
                    icon = Icons.Filled.Explore,
                    iconTint = Color(0xFF1565C0),
                    summary = if (settings.orientationMode == "course") tr("По ходу", "Course up") else tr("Север вверху", "North up"),
                ) {
                    ChoiceRow(
                        tr("Режим", "Mode"),
                        listOf(
                            "north" to tr("Север", "North"),
                            "course" to tr("Курс", "Course"),
                        ),
                        if (settings.orientationMode == "course") "course" else "north",
                    ) { onSettingsChange(settings.copy(orientationMode = it)) }
                }
            }

            AccordionSection(
                tr("XYZ-карты по ссылке", "XYZ map sources"),
                expanded("xyz"),
                { setExpanded("xyz") },
                icon = Icons.Filled.Public,
                iconTint = Color(0xFF00838F),
            ) {
                Text(
                    tr(
                        "XYZ — это онлайн-карта, заданная адресом-шаблоном вида " +
                            "https://сервер/{z}/{x}/{y}.png. Добавьте название и адрес — карта " +
                            "появится в меню «Слои» как базовая; просмотренные тайлы кэшируются " +
                            "для офлайна. Подходит для любых серверов с таким шаблоном.",
                        "XYZ means an online map defined by a template URL such as " +
                            "https://server/{z}/{x}/{y}.png. Add a name and the address — the map " +
                            "appears in Layers as a base map; viewed tiles are cached for offline use.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                ru.azimut.app.core.map.UserXyz.sourcesFlow.collectAsState().value.forEach { src ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(src.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${src.minZoom}–${src.maxZoom} · ${src.attribution.ifBlank { "—" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        TextButton(onClick = {
                            ru.azimut.app.core.map.UserXyz
                                .remove(src.id)
                            onSettingsChange(
                                if (settings.mapStyle == ru.azimut.app.core.map.UserXyz.PREFIX + src.id) {
                                    settings.copy(mapLayer = "base", mapStyle = ru.azimut.app.core.map.MapStyles.DEFAULT_ID)
                                } else {
                                    settings
                                },
                            )
                        }) { Text(tr("Удалить", "Remove")) }
                    }
                }
                var xyzName by remember { mutableStateOf("") }
                var xyzUrl by remember { mutableStateOf("") }
                var xyzMaxZoom by remember { mutableStateOf("18") }
                OutlinedTextField(
                    value = xyzName,
                    onValueChange = { xyzName = it },
                    label = { Text(tr("Название", "Name")) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = xyzUrl,
                    onValueChange = { xyzUrl = it },
                    label = { Text(tr("URL-шаблон {z}/{x}/{y}", "URL template {z}/{x}/{y}")) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = xyzMaxZoom,
                    onValueChange = { xyzMaxZoom = it },
                    label = { Text(tr("Максимальный zoom", "Max zoom")) },
                    singleLine = true,
                )
                OutlinedButton(onClick = {
                    val url = xyzUrl.trim()
                    val name = xyzName.trim()
                    val maxZoom = xyzMaxZoom.toIntOrNull() ?: 18
                    if (url.contains("{z}") && url.contains("{x}") && url.contains("{y}") && name.isNotBlank()) {
                        ru.azimut.app.core.map.UserXyz.save(
                            ru.azimut.app.core.map.XyzSource(
                                id = "u${System.currentTimeMillis()}",
                                name = name,
                                urlTemplate = url,
                                maxZoom = maxZoom,
                                addedAt = System.currentTimeMillis(),
                            ),
                        )
                        xyzName = ""
                        xyzUrl = ""
                        xyzMaxZoom = "18"
                        message = msgXyzAdded
                    } else {
                        message = msgXyzInvalid
                    }
                }) { Text(tr("Добавить источник", "Add source")) }
                Text(
                    tr(
                        "Лицензия источника — ваша ответственность: проверьте условия использования тайлов.",
                        "Source licensing is your responsibility: check the tile usage terms.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsGroupLabel(tr("Поездка", "Trip"))
            AccordionSection(
                tr("Запись и треки", "Recording & tracks"),
                expanded("tracking"),
                { setExpanded("tracking") },
                icon = Icons.Filled.Mic,
                iconTint = Color(0xFFE65100),
                summary = "${settings.recordingIntervalSec} с",
            ) {
                var gpsPorts by remember { mutableStateOf<List<String>?>(null) }
                LaunchedEffect(settings.expandedCategories) {
                    gpsPorts = withContext(Dispatchers.IO) { PlatformLocation.externalPorts() }
                }
                val ports = gpsPorts
                if (ports != null) {
                    val sources =
                        listOf(SIMULATOR_SOURCE to tr("Симулятор (тест без GPS)", "Simulator (no GPS)")) +
                            (ports + settings.gpsSource)
                                .filter { it != SIMULATOR_SOURCE }
                                .distinct()
                                .map { it to tr("$it (NMEA)", "$it (NMEA)") }
                    DropdownRow(
                        tr("GPS-приёмник", "GPS receiver"),
                        sources,
                        settings.gpsSource,
                    ) { onSettingsChange(settings.copy(gpsSource = it)) }
                    if (settings.gpsSource != SIMULATOR_SOURCE) {
                        ChoiceRow(
                            tr("Скорость порта", "Baud rate"),
                            listOf("4800", "9600", "38400", "115200").map { it to it },
                            settings.gpsBaud.toString(),
                        ) { onSettingsChange(settings.copy(gpsBaud = it.toIntOrNull() ?: 9600)) }
                    }
                }
                DropdownRow(
                    tr("Профиль транспорта", "Transport profile"),
                    TransportProfile.entries.map { it.id to it.title(settings.language) },
                    settings.transportProfile,
                ) { onSettingsChange(settings.copy(transportProfile = it)) }
                ChoiceRow(
                    tr("Интервал записи", "Recording interval"),
                    listOf("1" to "1 с", "3" to "3 с", "10" to "10 с"),
                    settings.recordingIntervalSec.toString(),
                ) { onSettingsChange(settings.copy(recordingIntervalSec = it.toIntOrNull() ?: 1)) }
                SwitchRow(
                    tr("Фоновая запись", "Background recording"),
                    settings.backgroundRecording,
                    { onSettingsChange(settings.copy(backgroundRecording = it)) },
                    tr("Продолжать запись при заблокированном экране", "Keep recording with screen off"),
                )
                SwitchRow(
                    tr("Экономия заряда", "Battery saver"),
                    settings.batterySaver,
                    { onSettingsChange(settings.copy(batterySaver = it)) },
                    tr("Реже GPS, тусклее экран", "Less frequent GPS, dimmer screen"),
                )
                SwitchRow(
                    tr("Не писать на остановках", "Skip stops"),
                    settings.skipStops,
                    { onSettingsChange(settings.copy(skipStops = it)) },
                    tr(
                        "Стоячие точки не добавляются в трек",
                        "Standing-still fixes are not added to the track",
                    ),
                )
                SwitchRow(
                    tr("Автоэкспорт трека", "Auto-export track"),
                    settings.autoExport,
                    { onSettingsChange(settings.copy(autoExport = it)) },
                    tr(
                        "GPX-копия записанного трека при сохранении",
                        "GPX copy of each recorded track once saved",
                    ),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr("Папка экспорта: ", "Export folder: ") +
                            (
                                settings.autoExportFolder.ifBlank {
                                    tr("NavData/export (папка приложения)", "NavData/export (app folder)")
                                }
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (settings.autoExportFolder.isNotBlank()) {
                        TextButton(onClick = {
                            onSettingsChange(settings.copy(autoExportFolder = ""))
                        }) { Text(tr("Сброс", "Reset")) }
                    }
                    TextButton(onClick = pickExportFolder) { Text(tr("Выбрать", "Choose")) }
                }
                SwitchRow(
                    tr("Режим Сусанина", "Explorer Mode"),
                    settings.susaninEnabled,
                    {
                        onSettingsChange(settings.copy(susaninEnabled = it))
                        TrackRecorder.setSusanin(it)
                    },
                    tr("Экспериментальные маршруты с предохранителем", "Experimental routes with a safety net"),
                )
                InfoRow(tr("Счётчик «был Сусанином»", "Explorer counter"), settings.susaninCount.toString())
                InfoRow(tr("Автосохранение", "Autosave"), tr("каждые 5 точек", "every 5 points"))
            }

            AccordionSection(
                tr("Топливо", "Fuel"),
                expanded("fuel"),
                { setExpanded("fuel") },
                icon = Icons.Filled.LocalGasStation,
                iconTint = Color(0xFF6A1B9A),
                summary = if (settings.fuelTankLiters > 0) "${"%.0f".format(settings.fuelTankLiters)} л" else tr("выкл", "off"),
            ) {
                FuelField(
                    tr("Бак, л", "Tank, l"),
                    settings.fuelTankLiters,
                ) { onSettingsChange(settings.copy(fuelTankLiters = it)) }
                FuelField(
                    tr("Расход, л/100 км", "Consumption, l/100 km"),
                    settings.fuelConsumptionL100,
                ) { onSettingsChange(settings.copy(fuelConsumptionL100 = it)) }
                FuelField(
                    tr("Резерв, л", "Reserve, l"),
                    settings.fuelReserveLiters,
                ) { onSettingsChange(settings.copy(fuelReserveLiters = it)) }
                Text(
                    tr(
                        "На полном баке: трамплины на маршруте — резерв и сухой бак. Пусто или 0 — расчёт выключен.",
                        "Full-tank basis: ramps on the route — reserve and dry tank. Empty or 0 — calculation off.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsWeatherSection(
                settings = settings,
                onSettingsChange = onSettingsChange,
                daylightCoords = daylightCoords,
                expanded = expanded("weather"),
                onToggle = { setExpanded("weather") },
                onMessage = { message = it },
                scope = scope,
            )

            SettingsGroupLabel(tr("Данные", "Data"))
            AccordionSection(
                tr("Точки и фото", "Waypoints & media"),
                expanded("points"),
                { setExpanded("points") },
                icon = Icons.Filled.PhotoCamera,
                iconTint = Color(0xFFEF6C00),
                summary = settings.photoQuality,
            ) {
                SwitchRow(
                    tr("Голосовые заметки", "Voice notes"),
                    settings.voiceNotes,
                    { onSettingsChange(settings.copy(voiceNotes = it)) },
                )
                SwitchRow(
                    tr("Предупреждать о точках", "Waypoint proximity alerts"),
                    settings.proximityAlerts,
                    { onSettingsChange(settings.copy(proximityAlerts = it)) },
                    tr("Сигнал при приближении к точке (200 м)", "Alert when approaching a waypoint (200 m)"),
                )
                ChoiceRow(
                    tr("Качество фото", "Photo quality"),
                    listOf("high" to tr("Высокое", "High"), "medium" to "Среднее", "low" to "Низкое"),
                    settings.photoQuality,
                ) { onSettingsChange(settings.copy(photoQuality = it)) }
                InfoRow(
                    tr("База", "Base"),
                    settings.basePoint?.let { formatCoord(it.lat, it.lon) } ?: tr("не задана", "not set"),
                )
                InfoRow(
                    tr("Точка сбора", "Rally point"),
                    settings.rallyPoint?.let { formatCoord(it.lat, it.lon) } ?: tr("не задана", "not set"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val fix = TrackRecorder.state.value.lastFix
                        if (fix != null) {
                            onSettingsChange(settings.copy(rallyLat = fix.lat, rallyLon = fix.lon))
                            message = rallySavedMessage
                        } else {
                            message = noFixMessage
                        }
                    }) { Text(tr("Rally здесь", "Rally here")) }
                    OutlinedButton(onClick = {
                        val fix = TrackRecorder.state.value.lastFix
                        if (fix != null) {
                            onSettingsChange(settings.copy(baseLat = fix.lat, baseLon = fix.lon))
                            message = baseSavedMessage
                        } else {
                            message = noFixMessage
                        }
                    }) { Text(tr("База здесь", "Base here")) }
                }
                Spacer(Modifier.height(8.dp))
            }

            SettingsTerrainSection(
                settings = settings,
                onSettingsChange = onSettingsChange,
                daylightCoords = daylightCoords,
                expanded = expanded("dem"),
                onToggle = { setExpanded("dem") },
                onMessage = { message = it },
                scope = scope,
                onDataRestored = onDataRestored,
            )

            AccordionSection(
                tr("ООПТ и запреты", "Protected areas"),
                expanded("protected"),
                { setExpanded("protected") },
                icon = Icons.Filled.GppGood,
                iconTint = Color(0xFFC62828),
                summary = if (settings.protectedWarnings) tr("предупреждения вкл", "warnings on") else tr("выкл", "off"),
            ) {
                var zoneFiles by remember { mutableStateOf<List<ru.azimut.app.core.protected.ProtectedAreaFile>>(emptyList()) }
                LaunchedEffect(settings.expandedCategories) {
                    zoneFiles =
                        withContext(Dispatchers.IO) {
                            ru.azimut.app.core.protected.ProtectedAreas
                                .list()
                        }
                }
                if (zoneFiles.isEmpty()) {
                    InfoRow(tr("Загружено зон", "Loaded zones"), tr("нет", "none"))
                } else {
                    zoneFiles.forEach { file ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(file.fileName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${file.polygons.size} полиг. · " +
                                        tr("источник: ", "source: ") + file.source.ifBlank { "?" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = {
                                ru.azimut.app.core.protected.ProtectedAreas
                                    .remove(file.fileName)
                                onDataRestored()
                                message = msgZoneRemoved + file.fileName
                            }) { Text(removeLabel) }
                        }
                    }
                }
                val pickOopt =
                    rememberTrackFilePicker(
                        onPicked = { fileName, content, _ ->
                            scope.launch {
                                val result =
                                    withContext(Dispatchers.IO) {
                                        ru.azimut.app.core.import.TrackImport
                                            .importOopt(fileName, content)
                                    }
                                message =
                                    when (result) {
                                        ru.azimut.app.core.protected.ProtectedImportResult.OK -> {
                                            onDataRestored()
                                            msgOoptOk
                                        }
                                        else -> msgOoptFailed
                                    }
                            }
                        },
                        onError = { message = importReadErrorMessage },
                    )
                OutlinedButton(onClick = pickOopt) {
                    Text(tr("Импорт GeoJSON (Polygon)", "Import GeoJSON (Polygon)"))
                }
                var overpassBusy by remember { mutableStateOf(false) }
                OutlinedButton(
                    enabled = !overpassBusy && daylightCoords != null,
                    onClick = {
                        val point = daylightCoords ?: return@OutlinedButton
                        overpassBusy = true
                        scope.launch {
                            val result =
                                withContext(Dispatchers.IO) {
                                    ru.azimut.app.core.protected.OverpassZones.fetchAround(
                                        point.first,
                                        point.second,
                                        0.5,
                                    )
                                }
                            overpassBusy = false
                            onDataRestored()
                            message =
                                when (result.outcome) {
                                    ru.azimut.app.core.protected.OverpassZones.Outcome.OK -> msgZonesDone + result.zones
                                    ru.azimut.app.core.protected.OverpassZones.Outcome.EMPTY -> msgZonesNone
                                    ru.azimut.app.core.protected.OverpassZones.Outcome.NO_NET -> msgZonesNoNet
                                    ru.azimut.app.core.protected.OverpassZones.Outcome.SERVER_BUSY -> msgZonesBusy
                                    else -> msgZonesFail
                                }
                        }
                    },
                ) {
                    Text(
                        if (overpassBusy) {
                            tr("Загрузка…", "Fetching…")
                        } else {
                            tr("Скачать зоны вокруг меня (OSM)", "Fetch zones around me (OSM)")
                        },
                    )
                }
                Text(
                    tr(
                        "Зоны берутся из OpenStreetMap (© OSM contributors, ODbL): " +
                            "полность определяется данными OSM, крупные зоны-отношения упрощаются до контуров.",
                        "Zones come from OpenStreetMap (© OSM contributors, ODbL): completeness equals " +
                            "OSM data; large relation zones are simplified to outlines.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    tr(
                        "Данные о зонах могут быть неполными: слой отражает только загруженные файлы, а не официальный статус земли.",
                        "Zone data may be incomplete: the layer reflects the loaded files only, not the official land status.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SwitchRow(
                    tr("Слой ООПТ на карте", "Protected layer on the map"),
                    settings.showProtected,
                    { onSettingsChange(settings.copy(showProtected = it)) },
                )
                SwitchRow(
                    tr("Предупреждать о въезде", "Warn on entering"),
                    settings.protectedWarnings,
                    { onSettingsChange(settings.copy(protectedWarnings = it)) },
                    tr("Один раз на зону за поездку", "Once per zone per trip"),
                )
            }

            SettingsDataSection(
                settings = settings,
                onSettingsChange = onSettingsChange,
                expanded = expanded("data"),
                onToggle = { setExpanded("data") },
                onMessage = { message = it },
                scope = scope,
                recording = recording,
                importing = importing,
                onImportingChange = { importing = it },
                backupBusy = backupBusy,
                onBackupBusyChange = { backupBusy = it },
                onRestoreChoices = { restoreChoices = it },
                onImportGpx = onImportGpx,
                onDataRestored = onDataRestored,
                onOpenLog = { showLog = true },
                onExportAllTracks = {
                    if (exportAllBusy) return@SettingsDataSection
                    exportAllBusy = true
                    scope.launch {
                        val content =
                            withContext(Dispatchers.IO) {
                                val store =
                                    ru.azimut.app.core.storage
                                        .TrackStore()
                                val tracks = store.list().mapNotNull { runCatching { store.load(it.id) }.getOrNull() }
                                runCatching {
                                    ru.azimut.app.core.gpx.Gpx
                                        .writeTracks(tracks)
                                }.getOrNull()
                            }
                        exportAllBusy = false
                        if (content == null) message = noTracksToExport else saveAllGpx("azimut-library.gpx", content)
                    }
                },
            )

            SettingsGroupLabel(tr("Приложение", "App"))
            AccordionSection(
                tr("ИИ / Советник", "AI advisor"),
                expanded("ai"),
                { setExpanded("ai") },
                icon = Icons.Filled.Mic,
                iconTint = Color(0xFF7C3AED),
                summary = if (settings.aiEnabled) tr("вкл", "on") else tr("выкл", "off"),
            ) {
                val provider = AiProviders.byId(settings.aiProvider)
                var keyDialogProvider by remember { mutableStateOf<AiProvider?>(null) }
                DropdownRow(
                    tr("Сервис", "Provider"),
                    AiProviders.all.map { it.id to it.title(settings.language) },
                    provider.id,
                ) { id ->
                    val next = AiProviders.byId(id)
                    onSettingsChange(
                        settings.copy(
                            aiProvider = id,
                            aiBaseUrl = next.baseUrl,
                            aiModel = next.model,
                            aiFolderId = if (next.needsFolder) settings.aiFolderId else "",
                        ),
                    )
                    // First connection: ask for the key right away instead of leaving the user
                    // to guess where it goes. Ollama needs no key.
                    if (next.id != AiProviders.ollama.id && SecretStore.loadSecret(next.secretSlot()).isNullOrBlank()) {
                        keyDialogProvider = next
                    }
                }
                SwitchRow(
                    tr("Облачный советник", "Cloud advisor"),
                    settings.aiEnabled,
                    { onSettingsChange(settings.copy(aiEnabled = it)) },
                    tr("облако по ключу; без ключа — офлайн-шаблон", "cloud via key; else offline template"),
                )
                Text(
                    provider.keyHint(settings.language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val uriHandler = LocalUriHandler.current
                if (provider.keyUrl.isNotBlank()) {
                    TextButton(onClick = { runCatching { uriHandler.openUri(provider.keyUrl) } }) {
                        Text(tr("Получить ключ →", "Get key →"))
                    }
                }
                var keyDraft by remember(provider.id) { mutableStateOf("") }
                var keyVersion by remember { mutableStateOf(0) }
                var keySetForProvider by remember(provider.id, keyVersion) {
                    mutableStateOf(!SecretStore.loadSecret(provider.secretSlot()).isNullOrBlank())
                }
                if (provider.id == AiProviders.ollama.id) {
                    Text(
                        tr("Локальной Ollama ключ не нужен — только адрес ПК.", "Local Ollama needs no key, only the PC address."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = { Text(tr("API-ключ (${provider.title(settings.language)})", "API key (${provider.title(settings.language)})")) },
                        placeholder = {
                            if (keySetForProvider) Text(tr("ключ уже задан", "a key is already set"))
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                SecretStore.saveSecret(provider.secretSlot(), keyDraft.trim())
                                keyDraft = ""
                                keySetForProvider = true
                                onSettingsChange(settings.copy(aiKeySet = true))
                            },
                            enabled = keyDraft.isNotBlank(),
                        ) { Text(tr("Сохранить ключ", "Save key")) }
                        if (keySetForProvider) {
                            TextButton(
                                onClick = {
                                    SecretStore.deleteSecret(provider.secretSlot())
                                    keySetForProvider = false
                                    onSettingsChange(settings.copy(aiKeySet = false))
                                },
                            ) { Text(tr("Удалить ключ", "Delete key")) }
                        }
                    }
                }
                OutlinedTextField(
                    value = settings.aiBaseUrl,
                    onValueChange = { onSettingsChange(settings.copy(aiBaseUrl = it)) },
                    label = { Text(tr("Base URL (OpenAI-совместимый)", "Base URL (OpenAI-compatible)")) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = settings.aiModel,
                    onValueChange = { onSettingsChange(settings.copy(aiModel = it)) },
                    label = { Text(tr("Модель", "Model")) },
                    singleLine = true,
                )
                if (provider.needsFolder) {
                    OutlinedTextField(
                        value = settings.aiFolderId,
                        onValueChange = { onSettingsChange(settings.copy(aiFolderId = it)) },
                        label = { Text(tr("Folder ID (Yandex Cloud)", "Folder ID (Yandex Cloud)")) },
                        singleLine = true,
                    )
                }
                Text(
                    tr(
                        "Бесплатные пресеты уже выбраны по умолчанию: Gemini, Groq, OpenRouter, GitHub Models. " +
                            "Ключ хранится отдельно для каждого сервиса, так что можно переключаться и пробовать. " +
                            "Без ключа советник работает офлайн-шаблоном.",
                        "Free presets are selected by default: Gemini, Groq, OpenRouter, GitHub Models. " +
                            "The key is stored per service, so you can switch and try. Without a key the " +
                            "advisor uses the offline template.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                keyDialogProvider?.let { pending ->
                    ProviderKeyDialog(
                        provider = pending,
                        language = settings.language,
                        onSave = { key ->
                            SecretStore.saveSecret(pending.secretSlot(), key)
                            keyVersion++
                            keyDialogProvider = null
                            onSettingsChange(settings.copy(aiKeySet = true, aiEnabled = true))
                        },
                        onDismiss = { keyDialogProvider = null },
                    )
                }
            }

            InterfaceSection(settings, onSettingsChange, { expanded(it) }, { setExpanded(it) })

            AboutSection({ expanded(it) }, { setExpanded(it) }, onOpenHelp, onOpenAbout)
        }
    }

    if (showLog) LogViewerDialog { showLog = false }

    PlatformBackHandler(enabled = restoreChoices != null) { restoreChoices = null }
    PlatformBackHandler(enabled = message != null) { message = null }

    restoreChoices?.let { entries ->
        AlertDialog(
            onDismissRequest = { restoreChoices = null },
            title = { Text(tr("Восстановить данные", "Restore data")) },
            text = {
                Column {
                    Text(
                        tr(
                            "Текущее состояние сначала сохранится в новую копию. Выберите копию:",
                            "The current state is saved as a new backup first. Choose a backup:",
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    entries.forEach { entry ->
                        TextButton(
                            onClick = {
                                if (recording) {
                                    restoreChoices = null
                                    message = restoreBlockedMessage
                                    return@TextButton
                                }
                                restoreChoices = null
                                backupBusy = true
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) { Backup.restore(entry.name) }
                                    backupBusy = false
                                    message = if (ok) restoreDoneMessage else restoreFailedMessage
                                    if (ok) onDataRestored()
                                }
                            },
                        ) {
                            Text(
                                entry.name + "\n" + formatStamp(entry.modifiedAt, timeZone) +
                                    " · " + (entry.size / 1024) + tr(" КБ", " KB"),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { restoreChoices = null }) { Text(tr("Отмена", "Cancel")) }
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

/** Fuel numeric field: blank = 0 (off); commits on every valid keystroke, comma accepted. */
@Composable
private fun FuelField(
    label: String,
    value: Double,
    onCommit: (Double) -> Unit,
) {
    var text by remember(value) { mutableStateOf(if (value > 0) value.toString() else "") }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input
            if (input.isBlank()) {
                onCommit(0.0)
            } else {
                input
                    .replace(',', '.')
                    .toDoubleOrNull()
                    ?.takeIf { it >= 0 }
                    ?.let(onCommit)
            }
        },
        label = { Text(label) },
        singleLine = true,
    )
}

/** `HH:mm`; shared with [SettingsWeatherSection], which formats the daylight window and stamps. */
internal fun formatClock(time: LocalTime): String = time.hour.toString().padStart(2, '0') + ":" + time.minute.toString().padStart(2, '0')

/** `HH:mm yyyy-MM-dd` in the given zone; used by the weather section and the restore dialog. */
internal fun formatStamp(
    epochMillis: Long,
    timeZone: TimeZone,
): String {
    val local = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone)
    return "${formatClock(local.time)} ${local.date}"
}

/** First-connection prompt: link to the provider's key page, key field and save in one place. */
@Composable
private fun ProviderKeyDialog(
    provider: AiProvider,
    language: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(provider.id) { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Ключ для ", "Key for ") + provider.title(language)) },
        text = {
            Column {
                Text(
                    provider.keyHint(language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (provider.keyUrl.isNotBlank()) {
                    TextButton(onClick = { runCatching { uriHandler.openUri(provider.keyUrl) } }) {
                        Text(tr("Открыть сайт с ключом →", "Open the key page →"))
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text(tr("API-ключ", "API key")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Text(
                    tr(
                        "Ключ сохранится только на этом устройстве.",
                        "The key is stored on this device only.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = draft.isNotBlank(), onClick = { onSave(draft.trim()) }) {
                Text(tr("Сохранить", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Позже", "Later")) }
        },
    )
}
