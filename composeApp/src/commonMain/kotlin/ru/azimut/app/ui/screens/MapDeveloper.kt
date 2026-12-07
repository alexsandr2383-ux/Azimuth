package ru.azimut.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.poi.Peaks
import ru.azimut.app.ui.map.MapCamera
import ru.azimut.app.ui.tr

/**
 * Developer tools: experimental switches that are too rough for the normal settings screen.
 * Everything here is opt-in and safe to toggle; the zoom badge is the first tool.
 */
@Composable
internal fun DeveloperDialog(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    zoom: Double?,
    center: MapCamera?,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Для разработчиков", "Developer tools")) },
        text = {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                var showAi by remember { mutableStateOf(false) }
                Text(
                    tr(
                        "Экспериментальные инструменты. Здесь будем добавлять то, что нужно для отладки.",
                        "Experimental tools. Debug-only helpers will be added here.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DeveloperSwitch(
                    title = tr("Показывать зум карты", "Show map zoom"),
                    subtitle = tr("на 3 секунды после изменения", "for 3 seconds after it changes"),
                    checked = settings.debugZoomBadge,
                ) { onSettingsChange(settings.copy(debugZoomBadge = it)) }
                DeveloperSwitch(
                    title = tr("Показывать координаты центра", "Show centre coordinates"),
                    subtitle = tr("координаты в той же плашке", "coordinates in the same badge"),
                    checked = settings.debugCenterBadge,
                ) { onSettingsChange(settings.copy(debugCenterBadge = it)) }
                DeveloperSwitch(
                    title = tr("Показывать вершины", "Show peaks"),
                    subtitle = tr("пики OSM с высотой, с z11.4", "OSM peaks with elevation, from z11.4"),
                    checked = settings.debugShowPeaks,
                ) { onSettingsChange(settings.copy(debugShowPeaks = it)) }
                Text(
                    tr(
                        "Вершины скрывать ниже z ${formatZoom(settings.debugPeaksMinZoom.toDouble()).removePrefix("z ")}",
                        "Hide peaks below z ${formatZoom(settings.debugPeaksMinZoom.toDouble()).removePrefix("z ")}",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Slider(
                    value = settings.debugPeaksMinZoom,
                    onValueChange = { raw ->
                        val snapped = kotlin.math.round(raw * 5f) / 5f
                        onSettingsChange(settings.copy(debugPeaksMinZoom = snapped))
                    },
                    valueRange = 8f..14f,
                    steps = 29,
                )
                var refreshStatus by remember { mutableStateOf<String?>(null) }
                val scope = rememberCoroutineScope()
                val updatingText = tr("обновляю…", "updating…")
                val peaksPrefix = tr("вершин: ", "peaks: ")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            val position = center ?: return@OutlinedButton
                            refreshStatus = updatingText
                            scope.launch {
                                val count = Peaks.refreshAround(position.lat, position.lon)
                                refreshStatus = "$peaksPrefix$count"
                                onSettingsChange(settings.copy(peaksRefreshKey = settings.peaksRefreshKey + 1))
                            }
                        },
                    ) { Text(tr("Обновить вершины", "Refresh peaks")) }
                    refreshStatus?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                OutlinedButton(
                    onClick = { showAi = !showAi },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (showAi) {
                            tr("Скрыть ИИ / Советник", "Hide AI advisor")
                        } else {
                            tr("Настроить ИИ / Советник", "Configure AI advisor")
                        },
                    )
                }
                Text(
                    tr("Облачный советник: ", "Cloud advisor: ") +
                        if (settings.aiEnabled) tr("вкл", "on") else tr("выкл", "off"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (showAi) {
                    AiSettingsSection(settings, onSettingsChange)
                }
                Text(
                    buildString {
                        append(tr("Сейчас: зум ", "Now: zoom "))
                        append(zoom?.let(::formatZoom) ?: "—")
                        if (settings.debugCenterBadge) {
                            append(" · ")
                            append(center?.let { formatCenter(it.lat, it.lon) } ?: "—")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Закрыть", "Close")) }
        },
    )
}

@Composable
private fun DeveloperSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** One decimal is enough to see 9.4 vs 9.6 while debugging zoom thresholds. */
internal fun formatZoom(zoom: Double): String = "z " + (kotlin.math.round(zoom * 10.0) / 10.0)

internal fun formatCenter(
    lat: Double,
    lon: Double,
): String = fixed4(lat) + ", " + fixed4(lon)

private fun fixed4(value: Double): String {
    val scaled = kotlin.math.round(value * 10_000).toLong()
    val sign = if (scaled < 0) "-" else ""
    val abs = kotlin.math.abs(scaled)
    val frac = (abs % 10_000).toString().padStart(4, '0')
    return "$sign${abs / 10_000}.$frac"
}

/** Small transient chip; the caller controls when it appears and disappears. */
@Composable
internal fun ZoomDebugChip(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MapPanelColor.copy(alpha = 0.88f),
        contentColor = MapPanelContent,
        shadowElevation = 3.dp,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}
