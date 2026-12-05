package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.astro.Daylight
import ru.azimut.app.core.astro.SunState
import ru.azimut.app.core.astro.SunTimes
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.formatCoord
import ru.azimut.app.core.weather.WeatherSnapshot
import ru.azimut.app.core.weather.WeatherStore
import ru.azimut.app.core.weather.weatherDescription
import ru.azimut.app.core.weather.weatherText
import ru.azimut.app.ui.components.AccordionSection
import ru.azimut.app.ui.components.InfoRow
import ru.azimut.app.ui.components.SwitchRow
import ru.azimut.app.ui.tr
import kotlin.math.roundToInt
import kotlin.time.Clock

/**
 * The «Погода и световой день» accordion, split out of `SettingsScreen.kt`.
 *
 * The weather snapshot and the loading flag are only read here, so they are local state. The
 * calculation point comes from the screen (`daylightCoords`): the DEM and ООПТ sections need it too.
 */
@Composable
fun SettingsWeatherSection(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    daylightCoords: Pair<Double, Double>?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onMessage: (String) -> Unit,
    scope: CoroutineScope,
) {
    val timeZone = TimeZone.currentSystemDefault()
    val today =
        Clock.System
            .now()
            .toLocalDateTime(timeZone)
            .date
    val daylight =
        daylightCoords?.let { (lat, lon) ->
            runCatching { SunTimes.forDate(today, lat, lon, timeZone) }.getOrNull()
        }
    // Terrain-corrected daylight when the user asked for it; falls back to nominal.
    // Remembered: the horizon costs ~28 800 DEM samples and re-parsing a ~26 MB tile, and the
    // screen recomposes on every GPS fix and every settings toggle.
    val terrainDaylight =
        if (settings.weatherRelief) {
            daylightCoords?.let { (lat, lon) ->
                remember(daylightCoords, today, timeZone) {
                    runCatching {
                        ru.azimut.app.core.astro.TerrainSunTimes
                            .forDate(
                                today,
                                lat,
                                lon,
                                timeZone,
                                ru.azimut.app.core.dem
                                    .DemStore(),
                            )
                    }.getOrNull()
                }
            }
        } else {
            null
        }
    // File reads must not run in composition — load async, null meanwhile.
    var weather by remember { mutableStateOf<WeatherSnapshot?>(null) }
    var weatherBusy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        weather = withContext(Dispatchers.IO) { WeatherStore.load() }
    }
    val noWeatherCoordsMessage =
        tr(
            "Нужен GPS-фикс или координаты базы.",
            "A GPS fix or base coordinates are required.",
        )
    val weatherFailedMessage = tr("Не удалось загрузить погоду.", "Could not load the weather.")

    AccordionSection(
        tr("Погода и световой день", "Weather & daylight"),
        expanded,
        onToggle,
        icon = Icons.Filled.WbSunny,
        iconTint = Color(0xFFF9A825),
        summary = if (settings.weatherRelief) tr("с рельефом", "terrain") else tr("без рельефа", "flat"),
    ) {
        val daylightValue =
            when {
                daylightCoords == null -> tr("нужен GPS-фикс или база", "needs a GPS fix or base")
                daylight == null -> tr("ошибка расчёта", "calculation error")
                else -> formatDaylight(terrainDaylight?.effective ?: daylight, settings.language)
            }
        InfoRow(tr("Световой день", "Daylight"), daylightValue)
        if (terrainDaylight != null) {
            InfoRow(
                tr("Рельеф", "Terrain"),
                if (terrainDaylight.terrainAdjusted) {
                    tr("с учётом рельефа (DEM)", "terrain-corrected (DEM)")
                } else {
                    tr("без учёта рельефа — нет DEM", "no terrain data — DEM missing")
                },
            )
        }
        InfoRow(
            tr("Точка расчёта", "Calculation point"),
            daylightCoords?.let { formatCoord(it.first, it.second) } ?: tr("не задана", "not set"),
        )
        InfoRow(
            tr("Погода", "Weather"),
            weather?.let { weatherText(it, settings.language) } ?: tr("нет данных", "no data"),
        )
        weather?.daily?.takeIf { it.isNotEmpty() }?.let { daily ->
            Text(
                tr("Прогноз на 3 дня", "Forecast for 3 days"),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 4.dp),
            )
            val rowStyle = MaterialTheme.typography.bodySmall
            daily.forEach { entry ->
                val day = entry.date.substringAfter('-') // "MM-DD"
                val dayText = day.substringAfter('-') + "." + day.substringBefore('-')
                val range =
                    when {
                        entry.minC != null && entry.maxC != null ->
                            "${entry.minC.roundToInt()}…${entry.maxC.roundToInt()}°C"
                        entry.maxC != null -> "${entry.maxC.roundToInt()}°C"
                        else -> "—"
                    }
                val precip = entry.precipitationPercent?.let { "$it%" } ?: "—"
                val windLabel = if (settings.language == "en") "rain" else "дождь"
                Text(
                    "$dayText · $range · ${weatherDescription(entry.code, settings.language)} · $windLabel $precip",
                    style = rowStyle,
                    maxLines = 1,
                )
            }
        }
        weather?.hourly?.takeIf { it.isNotEmpty() }?.let { hourly ->
            Text(
                tr("Почасовой прогноз (24 ч)", "Hourly forecast (24 h)"),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 4.dp),
            )
            val rowStyle = MaterialTheme.typography.bodySmall
            hourly.take(24).forEach { entry ->
                val hh = entry.time.substringAfter('T').take(5)
                val temp = entry.temperatureC?.let { "${it.roundToInt()}°C" } ?: "—"
                val precip = entry.precipitationPercent?.let { "$it%" } ?: "—"
                val wind = entry.windMs?.let { "${it.roundToInt()} ${ru.azimut.app.core.text.UiLanguage.windUnit}" } ?: "—"
                Text("$hh · $temp · ${if (settings.language == "en") "rain" else "дождь"} $precip · $wind", style = rowStyle, maxLines = 1)
            }
        }
        weather?.let { snapshot ->
            InfoRow(tr("Обновлено", "Updated"), formatStamp(snapshot.fetchedAt, timeZone))
            InfoRow(
                tr("Точка прогноза", "Forecast point"),
                formatCoord(snapshot.lat, snapshot.lon),
            )
        }
        OutlinedButton(
            onClick = {
                if (weatherBusy) return@OutlinedButton
                val point = daylightCoords
                if (point == null) {
                    onMessage(noWeatherCoordsMessage)
                    return@OutlinedButton
                }
                weatherBusy = true
                scope.launch {
                    val snapshot = WeatherStore.refresh(point.first, point.second)
                    weatherBusy = false
                    if (snapshot != null) {
                        weather = snapshot
                    } else {
                        onMessage(weatherFailedMessage)
                    }
                }
            },
            enabled = !weatherBusy,
        ) {
            Text(
                if (weatherBusy) {
                    tr("Загрузка…", "Loading…")
                } else {
                    tr("Обновить погоду", "Refresh weather")
                },
            )
        }
        SwitchRow(
            tr("Учитывать рельеф", "Account for terrain"),
            settings.weatherRelief,
            { onSettingsChange(settings.copy(weatherRelief = it)) },
            tr(
                "Восход/закат корректируются по DEM (NavData/dem)",
                "Sunrise/sunset are corrected from the DEM (NavData/dem)",
            ),
        )
        SwitchRow(
            tr("Линия заката на карте", "Sunset line on map"),
            settings.showSunsetAzimuth,
            { onSettingsChange(settings.copy(showSunsetAzimuth = it)) },
            tr(
                "Жёлтый пунктир от позиции в сторону заката",
                "Yellow dashed line from your position toward sunset",
            ),
        )
    }
}

/**
 * «18:42–20:15 · 1 ч 33 мин», or the polar day/night/error variants. Language comes from the
 * settings, not the composition, because the caller already holds it.
 */
private fun formatDaylight(
    daylight: Daylight,
    lang: String,
): String {
    val en = lang == "en"
    return when (daylight.state) {
        SunState.POLAR_DAY -> if (en) "polar day" else "полярный день"
        SunState.POLAR_NIGHT -> if (en) "polar night" else "полярная ночь"
        SunState.NORMAL -> {
            val rise = daylight.sunrise
            val set = daylight.sunset
            if (rise == null || set == null) {
                if (en) "no data" else "нет данных"
            } else {
                val minutes = daylight.durationMinutes ?: 0
                val length =
                    if (en) {
                        "${minutes / 60} h ${minutes % 60} min"
                    } else {
                        "${minutes / 60} ч ${minutes % 60} мин"
                    }
                "${formatClock(rise)}–${formatClock(set)} · $length"
            }
        }
    }
}
