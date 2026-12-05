package ru.azimut.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.model.TrackSummary
import ru.azimut.app.ui.components.BG_TRACK_HEX_COLORS
import ru.azimut.app.ui.components.GRADE_COLORS
import ru.azimut.app.ui.components.LIVE_TRACK_HEX
import ru.azimut.app.ui.components.ROUTE_LINE_HEX
import ru.azimut.app.ui.components.SHOWN_TRACK_HEX
import ru.azimut.app.ui.components.gradeHex
import ru.azimut.app.ui.tr

/** Palette offered per track: acid defaults, grade colours and plain white/black. */
internal val TRACK_COLOR_PALETTE: List<String> =
    (BG_TRACK_HEX_COLORS + listOf(SHOWN_TRACK_HEX, LIVE_TRACK_HEX, ROUTE_LINE_HEX) + GRADE_COLORS.map { gradeHex(it) } + listOf("#FFFFFF", "#000000"))
        .distinct()

/**
 * Tracks sheet: which saved tracks are drawn on the map, and in which colour.
 * Opened by a long press on the eye control (Android) or a right click on it (desktop).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackPickerSheet(
    tracks: List<TrackSummary>,
    shownIds: Set<String>,
    colors: Map<String, String>,
    onToggle: (id: String, show: Boolean) -> Unit,
    onColor: (id: String, hex: String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    var colorFor by remember { mutableStateOf<TrackSummary?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr("Треки на карте", "Tracks on the map"),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                )
                TextButton(onClick = onClearAll) {
                    Text(tr("Погасить все", "Hide all"))
                }
            }
            Text(
                tr(
                    "Кружок — цвет линии, галочка — показывать на карте.",
                    "Circle sets the line colour, tick shows the track on the map.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            if (tracks.isEmpty()) {
                Text(tr("В журнале пока нет треков", "No tracks in the journal yet"), modifier = Modifier.padding(8.dp))
            }
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                    val shown = track.id in shownIds
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggle(track.id, !shown) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(track.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${(track.distanceMeters / 1000).let { "%.1f".format(it) }} км · ${track.pointCount} " +
                                    tr("точ.", "pts"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // A hidden track still shows the colour it will be drawn with: the
                        // user pick first, otherwise the default palette entry for its position.
                        val hex =
                            colors[track.id]
                                ?: BG_TRACK_HEX_COLORS[index % BG_TRACK_HEX_COLORS.size]
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseTrackColor(hex))
                                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { colorFor = track },
                        )
                        Spacer(Modifier.size(14.dp))
                        Checkbox(checked = shown, onCheckedChange = { onToggle(track.id, it) })
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(tr("Закрыть", "Close"))
            }
        }
    }

    colorFor?.let { track ->
        AlertDialog(
            onDismissRequest = { colorFor = null },
            title = { Text(track.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TRACK_COLOR_PALETTE.chunked(6).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { hex ->
                                val selected = colors[track.id] == hex
                                Box(
                                    Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(parseTrackColor(hex))
                                        .border(
                                            if (selected) 3.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                                            CircleShape,
                                        ).clickable {
                                            onColor(track.id, hex)
                                            colorFor = null
                                        },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onColor(track.id, "")
                    colorFor = null
                }) { Text(tr("Сбросить", "Reset")) }
            },
            dismissButton = { TextButton(onClick = { colorFor = null }) { Text(tr("Отмена", "Cancel")) } },
        )
    }
}

/** "#RRGGBB" -> Compose colour; anything broken falls back to a neutral grey. */
internal fun parseTrackColor(hex: String): Color {
    val value = hex.removePrefix("#").toLongOrNull(16) ?: return Color(0xFF9E9E9E)
    return Color(0xFF000000 or value)
}
