package ru.azimut.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import ru.azimut.app.core.platform.PlatformInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.azimut.app.ui.tr

/**
 * Guru-style grouped menu: rounded cards, coloured icon tiles.
 * Three row kinds, deliberately different so a tap is predictable:
 *  - navigation: chevron, opens a screen;
 *  - instant action: no chevron (set base, download an area);
 *  - toggle: a switch (Explorer Mode).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapMenuSheet(
    onDismiss: () -> Unit,
    onJournal: () -> Unit,
    onSettings: () -> Unit,
    onHelp: () -> Unit,
    onDownloadPoi: () -> Unit,
    onDownloadArea: (() -> Unit)?,
    baseSet: Boolean,
    baseDistanceText: String?,
    onSaveBase: () -> Unit,
    susaninOn: Boolean,
    onToggleSusanin: () -> Unit,
    onExitHere: (() -> Unit)?,
    recording: Boolean = false,
    pointCount: Int = 0,
    poisShown: Boolean = true,
    onTogglePois: () -> Unit = {},
    tracksShown: Boolean = false,
    onToggleTracks: () -> Unit = {},
    slopeOn: Boolean = false,
    onToggleSlope: () -> Unit = {},
    /** Fetch DEM + OSM restriction zones for the current district; null hides the row. */
    onFetchAreaData: (() -> Unit)? = null,
    /** Desktop-only «Инструменты»; null hides the row, so Android keeps the old menu. */
    onTools: (() -> Unit)? = null,
    /** Desktop: the sheet can be dragged away from the bottom edge; position is persisted. */
    menuOffsetX: Float = 0f,
    menuOffsetY: Float = 0f,
    onMenuOffsetChange: (Float, Float) -> Unit = { _, _ -> },
    /** Opens the dialog that picks which map buttons are visible. */
    onButtonsLayout: () -> Unit = {},
    /** Opens the voice-command training dialog; null hides the row. */
    onVoiceTraining: (() -> Unit)? = null,
    /** Opens the developer tools dialog; null hides the row. */
    onDeveloper: (() -> Unit)? = null,
    /** Records a voice note as a new point at the current position; null hides the row. */
    onVoiceNote: (() -> Unit)? = null,
    /** Downloads map tiles along the shown track/route; null hides the row. */
    onCorridor: (() -> Unit)? = null,
) {
    MenuFrame(
        onDismiss = onDismiss,
        menuOffsetX = menuOffsetX,
        menuOffsetY = menuOffsetY,
        onMenuOffsetChange = onMenuOffsetChange,
    ) {
        MenuSectionLabel(tr("Мои данные", "My data"))
        MenuGroup {
            // Tracks, routes and waypoints are one screen with a tab strip, so one row is enough.
            MenuRow(
                Icons.Filled.Timeline,
                Color(0xFFEA580C),
                tr("Журнал", "Journal"),
                onJournal,
                subtitle =
                    if (recording) {
                        tr("идёт запись · $pointCount точ.", "recording · $pointCount pts")
                    } else {
                        tr("треки · маршруты · точки", "tracks · routes · waypoints")
                    },
                badge = if (recording) "REC" else null,
            )
        }
        MenuSectionLabel(tr("Навигация", "Navigation"))
        MenuGroup {
            if (onVoiceNote != null) {
                MenuRow(
                    Icons.Filled.Mic,
                    Color(0xFF0D9488),
                    tr("Голосовая заметка", "Voice note"),
                    onVoiceNote,
                    subtitle = tr("точка со звуком здесь", "a point with audio right here"),
                    showChevron = false,
                )
                MenuDivider()
            }
            MenuRow(
                Icons.Filled.Home,
                Color(0xFF2E7D32),
                tr("База", "Base"),
                onSaveBase,
                subtitle =
                    when {
                        !baseSet -> tr("нажмите, чтобы поставить здесь", "tap to set it here")
                        baseDistanceText != null -> tr("здесь · $baseDistanceText", "set · $baseDistanceText")
                        else -> tr("задана", "set")
                    },
                showChevron = false,
            )
            MenuDivider()
            MenuRow(
                Icons.Filled.Warning,
                Color(0xFFF59E0B),
                tr("Режим Сусанина", "Explorer Mode"),
                onToggleSusanin,
                subtitle =
                    if (susaninOn) {
                        tr("включён: эксперименты разрешены", "on: experimental paths allowed")
                    } else {
                        tr("выключен", "off")
                    },
                checked = susaninOn,
            )
            if (onExitHere != null) {
                MenuDivider()
                MenuRow(
                    Icons.AutoMirrored.Filled.ExitToApp,
                    Color(0xFFDC2626),
                    tr("Выйти отсюда", "Get me out"),
                    onExitHere,
                    subtitle = tr("кратчайший путь к дороге или базе", "shortest way back to a road"),
                )
            }
        }
        MenuSectionLabel(tr("Офлайн", "Offline"))
        MenuGroup {
            if (onCorridor != null) {
                MenuRow(
                    Icons.Filled.Download,
                    Color(0xFF0EA5E9),
                    tr("Карты вдоль трека", "Maps along the track"),
                    onCorridor,
                    subtitle = tr("тайлы полосой по маршруту", "a corridor of tiles along the route"),
                    showChevron = false,
                )
                MenuDivider()
            }
            if (onFetchAreaData != null) {
                MenuRow(
                    Icons.Filled.Terrain,
                    Color(0xFF16A34A),
                    tr("Данные района", "District data"),
                    onFetchAreaData,
                    subtitle = tr("DEM-рельеф и зоны запретов", "DEM terrain and restriction zones"),
                )
            }
            if (onDownloadArea != null) {
                MenuRow(
                    Icons.Filled.CloudDownload,
                    Color(0xFF7C3AED),
                    tr("Карта этой области", "Map of this area"),
                    onDownloadArea,
                    subtitle = tr("тайлы на выбранный зум", "tiles for a chosen zoom"),
                    showChevron = false,
                )
                MenuDivider()
            }
        }
        MenuSectionLabel(tr("Приложение", "Application"))
        MenuGroup {
            MenuRow(
                Icons.Filled.Tune,
                Color(0xFF0F766E),
                tr("Кнопки на экране", "Buttons on screen"),
                onButtonsLayout,
                subtitle = tr("что показывать поверх карты", "what to show over the map"),
            )
            MenuDivider()
            if (onDeveloper != null) {
                MenuRow(
                    Icons.Filled.BugReport,
                    Color(0xFFB91C1C),
                    tr("Для разработчиков", "Developer tools"),
                    onDeveloper,
                    subtitle = tr("зум и экспериментальные инструменты", "zoom and experimental tools"),
                )
                MenuDivider()
            }
            if (onVoiceTraining != null) {
                MenuRow(
                    Icons.Filled.RecordVoiceOver,
                    Color(0xFF7C3AED),
                    tr("Обучение голосовых команд", "Teach voice commands"),
                    onVoiceTraining,
                    subtitle = tr("своя фраза — своё действие", "your phrase, your action"),
                )
                MenuDivider()
            }
            MenuRow(Icons.Filled.Settings, Color(0xFF8E8E93), tr("Настройки", "Settings"), onSettings)
            if (onTools != null) {
                MenuDivider()
                MenuRow(
                    Icons.Filled.Build,
                    Color(0xFF6366F1),
                    tr("Инструменты", "Tools"),
                    onTools,
                    subtitle = tr("импорт и экспорт файлов", "import and export files"),
                )
            }
            MenuDivider()
            MenuRow(Icons.AutoMirrored.Filled.Help, Color(0xFF0891B2), tr("Справка", "Help"), onHelp)
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
internal fun MenuSectionLabel(text: String) {
    Text(
        text.uppercase(),
        Modifier.padding(start = 16.dp, top = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall,
    )
}

@Composable
internal fun MenuGroup(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) { content() }
}

@Composable
internal fun MenuDivider() {
    HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun MenuRow(
    icon: ImageVector,
    tile: Color,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    value: String? = null,
    badge: String? = null,
    /** null = not a toggle; otherwise the switch state. */
    checked: Boolean? = null,
    showChevron: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(tile),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badge != null) {
            Text(
                badge,
                color = Color.White,
                fontSize = 11.sp,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFDC2626))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (value != null) {
            Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 6.dp))
        }
        when {
            checked != null -> Switch(checked = checked, onCheckedChange = { onClick() })
            showChevron ->
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                )
        }
    }
}

/**
 * Container for the menu. Android keeps the familiar bottom sheet; on a desktop the menu is a
 * floating panel that the user can drag anywhere — a bottom sheet there covers the map and,
 * more importantly, cannot be moved as a whole.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuFrame(
    onDismiss: () -> Unit,
    menuOffsetX: Float,
    menuOffsetY: Float,
    onMenuOffsetChange: (Float, Float) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!PlatformInfo.isDesktop) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
        return
    }
    var dragX by remember { mutableStateOf(0f) }
    var dragY by remember { mutableStateOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 14.dp,
            modifier =
                Modifier
                    .width(430.dp)
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            (menuOffsetX + dragX).roundToInt(),
                            (menuOffsetY + dragY).roundToInt(),
                        )
                    },
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .pointerInput(menuOffsetX, menuOffsetY) {
                            detectDragGestures(
                                onDragEnd = {
                                    onMenuOffsetChange(
                                        (menuOffsetX + dragX).coerceIn(-900f, 900f),
                                        (menuOffsetY + dragY).coerceIn(-900f, 400f),
                                    )
                                    dragX = 0f
                                    dragY = 0f
                                },
                            ) { change, delta ->
                                change.consume()
                                dragX += delta.x
                                dragY += delta.y
                            }
                        }.pointerInput(menuOffsetX, menuOffsetY) {
                            detectTapGestures(onDoubleTap = {
                                onMenuOffsetChange(0f, 0f)
                                dragX = 0f
                                dragY = 0f
                            })
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tr("⠿ перетащите · двойной клик — сброс", "⠿ drag · double click to reset"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }
    }
}
