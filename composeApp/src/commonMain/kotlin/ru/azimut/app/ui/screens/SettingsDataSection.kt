package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.azimut.app.core.export.ExportCleanup
import ru.azimut.app.core.export.ExportScan
import ru.azimut.app.core.gpx.GpxImportOutcome
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.platform.PlatformInfo
import ru.azimut.app.core.routing.RouteData
import ru.azimut.app.core.storage.Backup
import ru.azimut.app.core.storage.BackupEntry
import ru.azimut.app.core.storage.pruneBackups
import ru.azimut.app.ui.components.AccordionSection
import ru.azimut.app.ui.components.ChoiceRow
import ru.azimut.app.ui.components.DropdownRow
import ru.azimut.app.ui.components.InfoRow
import ru.azimut.app.ui.components.PlatformBackHandler
import ru.azimut.app.ui.components.rememberFolderPicker
import ru.azimut.app.ui.components.rememberGpxFilePicker
import ru.azimut.app.ui.components.rememberRouteDataPicker
import ru.azimut.app.ui.tr

/**
 * The «Данные, хранилище и синхронизация» accordion, split out of `SettingsScreen.kt`.
 *
 * The block is large, so it is built from two private composables: [StorageBlock] (storage facts,
 * backups, imports) and [SyncBlock] (targets, secrets, sync run, conflict copies). The screen keeps
 * the state that outlives the accordion: the restore picker (`onRestoreChoices`), the shared
 * `importing`/`backupBusy` flags and the message dialog.
 */
@Composable
fun SettingsDataSection(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    expanded: Boolean,
    onToggle: () -> Unit,
    onMessage: (String) -> Unit,
    scope: CoroutineScope,
    recording: Boolean,
    importing: Boolean,
    onImportingChange: (Boolean) -> Unit,
    backupBusy: Boolean,
    onBackupBusyChange: (Boolean) -> Unit,
    onRestoreChoices: (List<BackupEntry>) -> Unit,
    onImportGpx: suspend (fileName: String, xml: String) -> GpxImportOutcome,
    onDataRestored: () -> Unit,
    /** Opens the in-app log viewer. */
    onOpenLog: () -> Unit = {},
    /** Exports every track of the journal into one GPX file. */
    onExportAllTracks: () -> Unit = {},
) {
    var routeSegments by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        routeSegments = withContext(Dispatchers.IO) { RouteData.segmentCount() }
    }
    val importReadErrorMessage = tr("Не удалось прочитать файл.", "Could not read the file.")
    val importFailedMessage = tr("Не удалось разобрать GPX-файл.", "Could not parse the GPX file.")
    val importEmptyMessage =
        tr(
            "В файле нет треков или точек.",
            "The file contains no tracks or waypoints.",
        )
    val routeImportFailedMessage =
        tr(
            "Не удалось импортировать сегменты BRouter.",
            "Could not import BRouter segments.",
        )
    val pickGpx =
        rememberGpxFilePicker(
            onPicked = { fileName, xml ->
                if (!importing) {
                    onImportingChange(true)
                    scope.launch {
                        try {
                            val outcome = onImportGpx(fileName, xml)
                            onMessage(
                                when {
                                    outcome.failed -> importFailedMessage
                                    outcome.empty -> importEmptyMessage
                                    settings.language == "en" ->
                                        "Imported tracks: ${outcome.tracks}, waypoints: ${outcome.waypoints}."
                                    else ->
                                        "Импортировано треков: ${outcome.tracks}, точек: ${outcome.waypoints}."
                                },
                            )
                        } finally {
                            onImportingChange(false)
                        }
                    }
                }
            },
            onError = { onMessage(importReadErrorMessage) },
        )
    val pickRouteData =
        rememberRouteDataPicker(
            onImported = { count ->
                routeSegments = RouteData.segmentCount()
                onMessage(
                    if (settings.language == "en") {
                        "Imported BRouter segments: $count."
                    } else {
                        "Импортировано сегментов BRouter: $count."
                    },
                )
            },
            onError = { onMessage(routeImportFailedMessage) },
        )
    val pickSyncFolder =
        rememberFolderPicker { location ->
            onSettingsChange(settings.copy(syncFolderPath = location))
        }

    AccordionSection(
        tr("Данные, хранилище и синхронизация", "Data, storage & sync"),
        expanded,
        onToggle,
        icon = Icons.Filled.Storage,
        iconTint = Color(0xFF546E7A),
        summary = if (settings.autoScan) tr("автоскан", "auto-scan") else tr("вручную", "manual"),
    ) {
        StorageBlock(
            settings = settings,
            onSettingsChange = onSettingsChange,
            scope = scope,
            onMessage = onMessage,
            routeSegments = routeSegments,
            recording = recording,
            backupBusy = backupBusy,
            onBackupBusyChange = onBackupBusyChange,
            onRestoreChoices = onRestoreChoices,
            pickGpx = pickGpx,
            pickRouteData = pickRouteData,
            importing = importing,
            onOpenLog = onOpenLog,
            onExportAllTracks = onExportAllTracks,
        )
        SyncBlock(
            settings = settings,
            onSettingsChange = onSettingsChange,
            scope = scope,
            onMessage = onMessage,
            onDataRestored = onDataRestored,
            pickSyncFolder = pickSyncFolder,
        )
    }
}

/** Storage facts, backup retention/restore entry point and the GPX/BRouter imports. */
@Composable
private fun StorageBlock(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    scope: CoroutineScope,
    onMessage: (String) -> Unit,
    routeSegments: Int,
    recording: Boolean,
    backupBusy: Boolean,
    onBackupBusyChange: (Boolean) -> Unit,
    onRestoreChoices: (List<BackupEntry>) -> Unit,
    pickGpx: () -> Unit,
    pickRouteData: () -> Unit,
    importing: Boolean,
    onOpenLog: () -> Unit,
    onExportAllTracks: () -> Unit,
) {
    val backupCreatedPrefix = tr("Резервная копия: ", "Backup: ")
    val backupFailedMessage = tr("Не удалось создать резервную копию.", "Could not create a backup.")
    val restoreBlockedMessage = tr("Сначала остановите запись.", "Stop recording first.")
    val restoreEmptyMessage = tr("Резервных копий пока нет.", "No backups yet.")
    val importButtonLabel = tr("Импорт GPX", "Import GPX")
    val importingLabel = tr("Импорт…", "Importing…")
    var exportBusy by remember { mutableStateOf(false) }
    var exportScan by remember { mutableStateOf<ExportScan?>(null) }
    var confirmExportDelete by remember { mutableStateOf(false) }
    val exportNoDuplicates = tr("Дублей экспорта нет — лишних копий карт не найдено.", "No export duplicates — no extra map copies found.")
    val exportChecking = tr("Проверяю…", "Checking…")
    val exportCheckLabel = tr("Проверить дубли экспорта", "Check export duplicates")
    val exportDeletedLabel = tr("Удалено дублей: ", "Deleted duplicates: ")
    val exportFreedLabel = tr(", освобождено ", ", freed ")
    val exportMbSuffix = tr(" МБ.", " MB.")
    val exportFailedLabel = tr("Удалено: ", "Deleted: ")
    val exportFailedMiddle = tr(", не удалось: ", ", failed: ")

    InfoRow(tr("Общее хранилище", "Shared storage"), PlatformFiles.navDataRoot())
    InfoRow(tr("Структура", "Structure"), "maps/ · tracks/ · dem/ · routing/")
    InfoRow(
        tr("Сегменты BRouter", "BRouter segments"),
        tr("$routeSegments файлов .rd5", "$routeSegments .rd5 files"),
    )
    OutlinedButton(
        onClick = {
            if (exportBusy) return@OutlinedButton
            exportBusy = true
            exportScan = null
            scope.launch {
                val scan = withContext(Dispatchers.IO) { ExportCleanup.scan() }
                exportBusy = false
                exportScan = scan
                if (scan.duplicates.isEmpty()) onMessage(exportNoDuplicates)
            }
        },
        enabled = !exportBusy && !backupBusy,
    ) {
        Text(if (exportBusy) exportChecking else exportCheckLabel)
    }
    exportScan?.let { scan ->
        if (scan.duplicates.isNotEmpty()) {
            val mb = (scan.totalBytes / (1024 * 1024)).coerceAtLeast(1)
            Text(
                tr(
                    "Найдено дублей: ${scan.duplicates.size}, на $mb МБ. Это точные копии файлов из maps/.",
                    "Found duplicates: ${scan.duplicates.size}, $mb MB. They are exact copies of files in maps/.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { confirmExportDelete = true }) {
                Text(tr("Удалить дубли", "Delete duplicates"))
            }
        }
    }
    if (confirmExportDelete) {
        val scan = exportScan
        AlertDialog(
            onDismissRequest = { confirmExportDelete = false },
            title = { Text(tr("Удалить дубликаты карт?", "Delete duplicate maps?")) },
            text = {
                Text(
                    tr(
                        "Будут удалены только .mbtiles из export, у которых SHA-256 совпадает с файлом " +
                            "в maps. GPX и уникальные файлы останутся. Карты в maps не затрагиваются.",
                        "Only .mbtiles in export whose SHA-256 matches a file in maps will be removed. " +
                            "GPX and unique files stay. Maps in maps are not touched.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = scan != null,
                    onClick = {
                        val current = scan ?: return@TextButton
                        confirmExportDelete = false
                        exportBusy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { ExportCleanup.delete(current) }
                            exportBusy = false
                            exportScan = null
                            val mb = if (result.bytes > 0) (result.bytes / (1024 * 1024)).coerceAtLeast(1) else 0
                            onMessage(
                                if (result.failed == 0) {
                                    "$exportDeletedLabel${result.deleted}$exportFreedLabel$mb$exportMbSuffix"
                                } else {
                                    "$exportFailedLabel${result.deleted}$exportFailedMiddle${result.failed}."
                                },
                            )
                        }
                    },
                ) { Text(tr("Удалить", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmExportDelete = false }) { Text(tr("Отмена", "Cancel")) }
            },
        )
    }
    DropdownRow(
        tr("Хранить копий", "Keep backups"),
        listOf("5" to "5", "10" to "10", "20" to "20", "50" to "50", "100" to "100"),
        settings.backupKeep.toString(),
    ) { value ->
        onSettingsChange(settings.copy(backupKeep = value.toIntOrNull() ?: 20))
    }
    OutlinedButton(
        onClick = {
            if (backupBusy) return@OutlinedButton
            onBackupBusyChange(true)
            scope.launch {
                val name =
                    withContext(Dispatchers.IO) {
                        val created = Backup.create()
                        // Retention: keep only the newest backupKeep snapshots.
                        if (created != null) pruneBackups(settings.backupKeep)
                        created
                    }
                onBackupBusyChange(false)
                onMessage(
                    if (name != null) {
                        backupCreatedPrefix + "backups/$name"
                    } else {
                        backupFailedMessage
                    },
                )
            }
        },
        enabled = !backupBusy,
    ) {
        Text(
            if (backupBusy) {
                tr("Копирование…", "Copying…")
            } else {
                tr("Создать резервную копию", "Create backup")
            },
        )
    }
    OutlinedButton(
        onClick = {
            if (backupBusy) return@OutlinedButton
            if (recording) {
                onMessage(restoreBlockedMessage)
                return@OutlinedButton
            }
            scope.launch {
                val entries = withContext(Dispatchers.IO) { Backup.list() }
                if (entries.isEmpty()) {
                    onMessage(restoreEmptyMessage)
                } else {
                    onRestoreChoices(entries)
                }
            }
        },
        enabled = !backupBusy,
    ) {
        Text(tr("Восстановить из копии", "Restore from backup"))
    }
    Spacer(Modifier.height(8.dp))
    InfoRow(tr("Синхронизация", "Sync"), "USB · Wi-Fi · облако")
    InfoRow(tr("Экспорт GPX", "GPX export"), "tracks/*.gpx")
    OutlinedButton(onClick = onExportAllTracks) {
        Text(tr("Экспорт всей библиотеки (GPX)", "Export the whole library (GPX)"))
    }
    OutlinedButton(onClick = onOpenLog) {
        Text(tr("Лог приложения", "App log"))
    }
    OutlinedButton(onClick = pickGpx, enabled = !importing) {
        Text(if (importing) importingLabel else importButtonLabel)
    }
    OutlinedButton(onClick = pickRouteData) {
        Text(tr("Импорт BRouter (.rd5)", "Import BRouter (.rd5)"))
    }
}

/** Sync target (folder/USB, WebDAV, LAN), its secrets, the run itself and the conflict copies. */
@Composable
private fun SyncBlock(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    scope: CoroutineScope,
    onMessage: (String) -> Unit,
    onDataRestored: () -> Unit,
    pickSyncFolder: () -> Unit,
) {
    val msgPasswordSaved = tr("Пароль сохранён.", "Password saved.")
    val msgNoSyncTarget = tr("Не выбран источник синхронизации.", "No sync target selected.")
    val msgSyncDone = tr("Синхронизация: ↑", "Sync: up ")
    val msgSyncConflicts = tr(" конфликтов: ", " conflicts: ")
    val msgSyncStopped = tr("Синхронизация остановлена.", "Sync stopped.")
    val savePasswordLabel = tr("Сохранить пароль", "Save password")
    val msgLanStopped = tr("Сервер остановлен.", "Server stopped.")
    val msgLanFailed = tr("Не удалось запустить сервер.", "Could not start the server.")
    val msgTokenSaved = tr("Токен сохранён для синхронизации.", "Token saved for sync.")
    val backupFailedMessage = tr("Не удалось создать резервную копию.", "Could not create a backup.")
    val conflictsShowLabel = tr("Показать", "Show")
    val conflictsTitle = tr("Конфликт-копии", "Conflict copies")
    val conflictsHint =
        tr(
            "Это копии проигравшей стороны при одновременной правке файла на двух устройствах. " +
                "Актуальная версия уже в исходном файле — копии можно безопасно удалить.",
            "These are the losing-side copies from a file edited on two devices at once. " +
                "The current version is already in the original file — the copies are safe to delete.",
        )
    val conflictsDeleteAll = tr("Удалить все", "Delete all")
    val conflictsClose = tr("Закрыть", "Close")
    val conflictsDeletedMsg = tr("Конфликт-копии удалены.", "Conflict copies deleted.")
    val msgSyncPhaseDownload = tr("Скачано: ", "Downloaded: ")
    val msgSyncPhaseUpload = tr("Отправлено: ", "Uploaded: ")
    val msgSyncPhaseConflicts = tr("Конфликты: ", "Conflicts: ")

    var lanTokenForSync by remember { mutableStateOf("") }
    Spacer(Modifier.height(8.dp))
    Spacer(Modifier.height(12.dp))
    HorizontalDivider()
    Text(tr("Синхронизация NavData", "NavData sync"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 8.dp))
    Text(
        tr(
            "Перед первой синхронизацией создаётся zip-бэкап. Файлы не удаляются молча: конфликтные копии получают суффикс.",
            "A zip backup is created before the first sync. Files are never silently deleted: conflicts get a copy suffix.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = settings.syncWebdavUrl,
        onValueChange = { onSettingsChange(settings.copy(syncWebdavUrl = it)) },
        label = { Text(tr("WebDAV URL", "WebDAV URL")) },
        singleLine = true,
    )
    OutlinedTextField(
        value = settings.syncWebdavUser,
        onValueChange = { onSettingsChange(settings.copy(syncWebdavUser = it)) },
        label = { Text(tr("Логин", "User name")) },
        singleLine = true,
    )
    var webdavPassword by remember { mutableStateOf("") }
    OutlinedTextField(
        value = webdavPassword,
        onValueChange = { webdavPassword = it },
        label = { Text(tr("Пароль (в защищённом хранилище)", "Password (in the secure store)")) },
        singleLine = true,
        visualTransformation =
            androidx.compose.ui.text.input
                .PasswordVisualTransformation(),
    )
    TextButton(onClick = {
        ru.azimut.app.core.sync.SecretStore
            .saveSecret("webdav", webdavPassword)
        webdavPassword = ""
        onMessage(msgPasswordSaved)
    }) { Text(savePasswordLabel) }
    ChoiceRow(
        tr("Тип синхронизации", "Sync kind"),
        listOf(
            "folder" to tr("Папка / USB", "Folder / USB"),
            "webdav" to "WebDAV",
            "lan" to tr("LAN (сервер на компьютере)", "LAN (server on the desktop)"),
        ),
        settings.syncKind,
    ) { onSettingsChange(settings.copy(syncKind = it)) }
    if (settings.syncKind == "lan") {
        if (PlatformInfo.isDesktop) {
            var lanInfo by remember { mutableStateOf<ru.azimut.app.core.sync.LanServerInfo?>(null) }
            if (lanInfo != null) {
                val info = lanInfo
                InfoRow(tr("Адрес для телефона", "Address for the phone"), info?.addressLine() ?: "—")
                InfoRow(tr("Токен", "Token"), info?.token ?: "—")
                OutlinedButton(onClick = {
                    ru.azimut.app.core.sync.LanSyncService
                        .stop()
                    lanInfo = null
                    onMessage(msgLanStopped)
                }) { Text(tr("Остановить сервер", "Stop server")) }
            } else {
                OutlinedButton(onClick = {
                    val info =
                        ru.azimut.app.core.sync.LanSyncService
                            .start()
                    lanInfo = info
                    if (info == null) onMessage(msgLanFailed)
                }) { Text(tr("Запустить сервер", "Start server")) }
                Text(
                    tr(
                        "Телефон и компьютер должны быть в одной сети. Телефон: тип LAN, адрес и токен выше.",
                        "The phone and the computer must share a network. Phone: LAN kind, the address and token above.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            OutlinedTextField(
                value = settings.syncFolderPath,
                onValueChange = { onSettingsChange(settings.copy(syncFolderPath = it)) },
                label = { Text(tr("Адрес сервера (http://IP:порт)", "Server address (http://IP:port)")) },
                singleLine = true,
            )
            var lanToken by remember { mutableStateOf("") }
            OutlinedTextField(
                value = lanToken,
                onValueChange = { lanToken = it },
                label = { Text(tr("Токен с экрана компьютера", "Token shown on the computer")) },
                singleLine = true,
            )
            TextButton(onClick = {
                lanTokenForSync = lanToken.trim()
                onMessage(msgTokenSaved)
            }) { Text(tr("Запомнить токен", "Remember token")) }
        }
    }
    if (settings.syncKind != "lan") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Папка: ", "Folder: ") +
                    (settings.syncFolderPath.ifBlank { tr("не выбрана", "not chosen") }),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = pickSyncFolder) { Text(tr("Выбрать", "Choose")) }
        }
    }
    var syncBusy by remember { mutableStateOf(false) }
    var syncProgress by remember { mutableStateOf<String?>(null) }
    syncProgress?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    // Conflict copies left by two-sided edits: visible, listable, removable.
    var conflictFiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var conflictsOpen by remember { mutableStateOf(false) }

    fun reloadConflicts() {
        scope.launch {
            conflictFiles =
                withContext(Dispatchers.IO) {
                    PlatformFiles.listAllFiles("").filter { it.contains("conflict-") }
                }
        }
    }
    LaunchedEffect(Unit) { reloadConflicts() }
    if (conflictFiles.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Конфликт-копии синка: ", "Sync conflict copies: ") + conflictFiles.size,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { conflictsOpen = true }) { Text(conflictsShowLabel) }
        }
    }
    OutlinedButton(
        enabled =
            !syncBusy &&
                when (settings.syncKind) {
                    "webdav" -> settings.syncWebdavUrl.isNotBlank()
                    "lan" -> settings.syncFolderPath.isNotBlank()
                    else -> settings.syncFolderPath.isNotBlank()
                },
        onClick = {
            syncBusy = true
            scope.launch {
                val name =
                    withContext(Dispatchers.IO) {
                        // A full zip includes maps (gigabytes). Reuse a recent snapshot instead of
                        // archiving the whole NavData on every sync.
                        val recent = Backup.list().maxByOrNull { it.modifiedAt }
                        if (recent != null && System.currentTimeMillis() - recent.modifiedAt < 15 * 60_000L) {
                            recent.name
                        } else {
                            Backup.create()
                        }
                    }
                if (name == null) {
                    syncBusy = false
                    onMessage(backupFailedMessage)
                    return@launch
                }
                val tokenForLan =
                    lanTokenForSync.ifBlank {
                        ru.azimut.app.core.sync.SecretStore
                            .loadSecret("lan")
                            .orEmpty()
                    }
                if (lanTokenForSync.isNotBlank()) {
                    ru.azimut.app.core.sync.SecretStore
                        .saveSecret("lan", lanTokenForSync)
                }
                val storage: ru.azimut.app.core.sync.RemoteStorage? =
                    when (settings.syncKind) {
                        "webdav" ->
                            if (settings.syncWebdavUrl.isNotBlank()) {
                                val password =
                                    ru.azimut.app.core.sync.SecretStore
                                        .loadSecret("webdav")
                                        .orEmpty()
                                ru.azimut.app.core.sync.WebDavStorage(
                                    settings.syncWebdavUrl,
                                    settings.syncWebdavUser,
                                    password,
                                )
                            } else {
                                null
                            }
                        "lan" ->
                            if (settings.syncFolderPath.isNotBlank() && tokenForLan.isNotBlank()) {
                                ru.azimut.app.core.sync
                                    .LanHttpStorage(settings.syncFolderPath, tokenForLan)
                            } else {
                                null
                            }
                        else ->
                            if (settings.syncFolderPath.isNotBlank()) {
                                ru.azimut.app.core.sync
                                    .LocalFolderStorage(settings.syncFolderPath)
                            } else {
                                null
                            }
                    }
                if (storage == null) {
                    syncBusy = false
                    onMessage(msgNoSyncTarget)
                    return@launch
                }
                val result =
                    withContext(Dispatchers.IO) {
                        ru.azimut.app.core.sync.SyncEngine.run(
                            storage,
                            isCancelled = { false },
                        ) { done, total, phase ->
                            syncProgress =
                                when (phase) {
                                    "download" -> msgSyncPhaseDownload + "$done/$total"
                                    "upload" -> msgSyncPhaseUpload + "$done/$total"
                                    else -> msgSyncPhaseConflicts + "$done/$total"
                                }
                        }
                    }
                syncBusy = false
                syncProgress = null
                onMessage(
                    when (result) {
                        is ru.azimut.app.core.sync.SyncEngine.Result.Done ->
                            msgSyncDone + result.uploaded +
                                " ↓" + result.downloaded +
                                msgSyncConflicts + result.conflictCopies
                        is ru.azimut.app.core.sync.SyncEngine.Result.Cancelled -> msgSyncStopped
                        is ru.azimut.app.core.sync.SyncEngine.Result.Failed -> result.message
                    },
                )
                if (result is ru.azimut.app.core.sync.SyncEngine.Result.Done) {
                    onDataRestored()
                    reloadConflicts()
                }
            }
        },
    ) {
        Text(if (syncBusy) tr("Синхронизация…", "Syncing…") else tr("Синхронизировать сейчас", "Sync now"))
    }
    if (conflictsOpen) {
        // «Back» closes the dialog instead of leaving Settings.
        PlatformBackHandler(enabled = true) { conflictsOpen = false }
        AlertDialog(
            onDismissRequest = { conflictsOpen = false },
            title = { Text(conflictsTitle) },
            text = {
                Column {
                    Text(conflictsHint, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    conflictFiles.take(20).forEach { path ->
                        Text(path, style = MaterialTheme.typography.bodySmall)
                    }
                    if (conflictFiles.size > 20) {
                        Text("… +" + (conflictFiles.size - 20), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            conflictFiles.forEach { PlatformFiles.delete(it) }
                        }
                        conflictFiles = emptyList()
                        conflictsOpen = false
                        onMessage(conflictsDeletedMsg)
                    }
                }) { Text(conflictsDeleteAll) }
            },
            dismissButton = {
                TextButton(onClick = { conflictsOpen = false }) { Text(conflictsClose) }
            },
        )
    }
    Text(
        tr(
            "Пароль шифруется ключом платформы; на Windows — локальным файлом ключа (DPAPI недоступен из JVM).",
            "The password is encrypted with a platform key; on Windows with a local key file (DPAPI is unreachable from a JVM).",
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
