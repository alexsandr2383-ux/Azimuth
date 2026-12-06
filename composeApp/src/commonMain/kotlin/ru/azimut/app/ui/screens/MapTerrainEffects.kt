package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.azimut.app.core.astro.SolarPosition
import ru.azimut.app.core.astro.TerrainSunTimes
import ru.azimut.app.core.astro.TimeUtil
import ru.azimut.app.core.dem.DemIndex
import ru.azimut.app.core.dem.DemShade
import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.dem.HillshadeTile
import ru.azimut.app.core.dem.SlopeShade
import ru.azimut.app.core.model.GeoPoint
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * Terrain overlays and the sunset azimuth: hillshade and steepness tiles for the visible 1° cells,
 * plus the terrain-corrected sunset direction. All heavy work runs on Default.
 */
@Composable
internal fun MapTerrainEffects(
    currentGeo: GeoPoint?,
    hillshadeKey: String?,
    demStore: DemStore,
    hillshadeOpacity: Float,
    slopeOverlay: Boolean,
    showSunsetAzimuth: Boolean,
    onSunsetAzimuth: (Double?) -> Unit,
    onHillshadeTiles: (List<HillshadeTile>) -> Unit,
    onSlopeTiles: (List<HillshadeTile>) -> Unit,
) {
    // --- A6 sunset azimuth: terrain-corrected when DEM covers the point ---
    val timeZoneNow = TimeZone.currentSystemDefault()
    val today =
        Clock.System
            .now()
            .toLocalDateTime(timeZoneNow)
            .date
    // TerrainSunTimes rebuilds the full horizon (hundreds of DEM samples) — recompute
    // only on ~1 km movement (0.01° cells) and off the main thread.
    val sunsetCellLat = currentGeo?.lat?.let { kotlin.math.round(it * 100.0) }
    val sunsetCellLon = currentGeo?.lon?.let { kotlin.math.round(it * 100.0) }
    LaunchedEffect(sunsetCellLat, sunsetCellLon, today, demStore, showSunsetAzimuth) {
        if (!showSunsetAzimuth) {
            onSunsetAzimuth(null)
            return@LaunchedEffect
        }
        val loc =
            currentGeo ?: run {
                onSunsetAzimuth(null)
                return@LaunchedEffect
            }
        onSunsetAzimuth(
            withContext(Dispatchers.Default) {
                runCatching {
                    val terrain = TerrainSunTimes.forDate(today, loc.lat, loc.lon, timeZoneNow, demStore)
                    val sunset = terrain?.effective?.sunset ?: return@runCatching null
                    val millis = TimeUtil.millis(today, sunset, timeZoneNow) ?: return@runCatching null
                    SolarPosition.at(millis, loc.lat, loc.lon)?.azimuthDeg
                }.getOrNull()
            },
        )
    }

    // Rendered off the main thread: one tile is a 384x384 Horn pass over the DEM,
    // and doing it synchronously in composition froze the whole UI (white screen
    // on restart, since the setting persists and the render ran at first frame).
    LaunchedEffect(hillshadeKey, hillshadeOpacity) {
        if (hillshadeKey == null) {
            onHillshadeTiles(emptyList())
            return@LaunchedEffect
        }
        onHillshadeTiles(
            withContext(Dispatchers.Default) {
                runCatching {
                    buildList {
                        for (part in hillshadeKey.split(",")) {
                            val bounds = DemIndex.tileBounds(part.trim()) ?: continue
                            DemShade
                                .tileFor(demStore, bounds.first + 0.5, bounds.second + 0.5, opacity = hillshadeOpacity)
                                ?.let { add(it) }
                        }
                    }
                }.getOrDefault(emptyList())
            },
        )
    }
    // Steepness overlay: same 1° tiles as the hillshade, rendered by SlopeShade and drawn
    // above it. Cached inside SlopeShade, so panning back is instant.
    LaunchedEffect(hillshadeKey, slopeOverlay) {
        if (!slopeOverlay || hillshadeKey == null) {
            onSlopeTiles(emptyList())
            return@LaunchedEffect
        }
        onSlopeTiles(
            withContext(Dispatchers.Default) {
                runCatching {
                    buildList {
                        for (part in hillshadeKey.split(",")) {
                            val bounds = DemIndex.tileBounds(part.trim()) ?: continue
                            SlopeShade
                                .tileFor(demStore, bounds.first + 0.5, bounds.second + 0.5)
                                ?.let { add(it) }
                        }
                    }
                }.getOrDefault(emptyList())
            },
        )
    }
}
