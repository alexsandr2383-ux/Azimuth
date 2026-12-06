package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.ui.map.MapCamera
import ru.azimut.app.ui.tr
import kotlin.time.Clock

/**
 * Data-download effects kept out of `MapScreen`: area POI, Wikimedia photos, protected zones and
 * the nearest-road search. State lives in `MapScreen`, this only reports results back.
 */
@Composable
internal fun MapDataEffects(
    currentGeo: GeoPoint?,
    camera: MapCamera?,
    recorderLastPoint: GeoPoint?,
    areaDownload: Int,
    poiAutoLoad: Boolean,
    poiFetchTick: Int,
    photoFetchTick: Int,
    zonesFetchTick: Int,
    roadSearchTick: Int,
    onPoiDownload: () -> Unit,
    onAddPoint: (Waypoint) -> Unit,
    onPhotoBusy: (Boolean) -> Unit,
    onZonesBusy: (Boolean) -> Unit,
    onRoadBusy: (Boolean) -> Unit,
    onZonesReload: () -> Unit,
    onMessage: (String?) -> Unit,
    /** Nearest road found: becomes the route from here to the road point. */
    onRouteToRoad: (from: GeoPoint, road: GeoPoint) -> Unit,
) {
    val noFixMessage = tr("Нет GPS-фикса. Дождитесь определения координат.", "No GPS fix yet.")
    val photosNoneMessage = tr("Фото поблизости не найдено.", "No photos found nearby.")
    val photosAddedPrefix = tr("Добавлено фото: ", "Photos added: ")
    val zonesOkMessage = tr("Зоны ООПТ загружены: ", "Protected zones downloaded: ")
    val zonesEmptyMessage = tr("В этой области зон ООПТ не найдено.", "No protected zones found here.")
    val zonesNoNetMessage = tr("Нет сети — зоны ООПТ не загружены.", "No network — protected zones not downloaded.")
    val zonesBusyMessage = tr("Сервис Overpass занят, повторите позже.", "Overpass is busy, try again later.")
    val zonesFailedMessage = tr("Не удалось загрузить зоны ООПТ.", "Could not download protected zones.")
    val roadFoundPrefix = tr("Ближайшая дорога: ", "Nearest road: ")
    val roadUnnamed = tr("без названия", "unnamed")
    val roadNoNetMessage = tr("Нет сети — поиск дороги недоступен.", "No network — road search unavailable.")
    val roadNotFoundMessage = tr("Дорога в радиусе 2 км не найдена.", "No road within 2 km.")

    LaunchedEffect(areaDownload) {
        if (areaDownload > 0 && poiAutoLoad) onPoiDownload()
    }
    LaunchedEffect(photoFetchTick) {
        if (photoFetchTick == 0) return@LaunchedEffect
        val center = currentGeo ?: camera?.let { GeoPoint(it.lat, it.lon) }
        if (center == null) {
            onMessage(noFixMessage)
            return@LaunchedEffect
        }
        onPhotoBusy(true)
        val found =
            withContext(Dispatchers.IO) {
                runCatching {
                    ru.azimut.app.core.photo.AreaPhotos
                        .fetchAround(center.lat, center.lon)
                }.getOrDefault(emptyList())
            }
        onPhotoBusy(false)
        var added = 0
        found.forEach { photo ->
            onAddPoint(
                Waypoint(
                    id = "photo-${Clock.System.now().toEpochMilliseconds()}-$added",
                    name = photo.title,
                    description = photo.credit,
                    lat = photo.lat,
                    lon = photo.lon,
                    createdAt = Clock.System.now().toEpochMilliseconds(),
                    category = ru.azimut.app.core.model.PoiTypes.SIGHT,
                    photos = listOf(photo.fileName),
                    source = "Wikimedia Commons",
                ),
            )
            added++
        }
        onMessage(if (added == 0) photosNoneMessage else photosAddedPrefix + added)
    }
    LaunchedEffect(poiFetchTick) {
        if (poiFetchTick > 0) onPoiDownload()
    }
    LaunchedEffect(roadSearchTick) {
        if (roadSearchTick == 0) return@LaunchedEffect
        val here = currentGeo ?: recorderLastPoint
        if (here == null) {
            onMessage(noFixMessage)
            return@LaunchedEffect
        }
        onRoadBusy(true)
        val result =
            withContext(Dispatchers.IO) {
                ru.azimut.app.core.routing.NearestRoad
                    .find(here.lat, here.lon)
            }
        onRoadBusy(false)
        val target = result.point
        if (result.outcome == ru.azimut.app.core.routing.NearestRoad.Outcome.OK && target != null) {
            onRouteToRoad(here, target)
            onMessage(
                roadFoundPrefix +
                    result.name.ifBlank { roadUnnamed } +
                    " · ${formatDistance(result.distanceMeters)}",
            )
        } else {
            onMessage(
                if (result.outcome == ru.azimut.app.core.routing.NearestRoad.Outcome.NO_NET) {
                    roadNoNetMessage
                } else {
                    roadNotFoundMessage
                },
            )
        }
    }
    LaunchedEffect(zonesFetchTick) {
        if (zonesFetchTick == 0) return@LaunchedEffect
        val center = currentGeo ?: camera?.let { GeoPoint(it.lat, it.lon) } ?: return@LaunchedEffect
        onZonesBusy(true)
        val result =
            withContext(Dispatchers.IO) {
                ru.azimut.app.core.protected
                    .OverpassZones
                    .fetchAround(center.lat, center.lon, 0.25)
            }
        onZonesBusy(false)
        onZonesReload()
        onMessage(
            when (result.outcome) {
                ru.azimut.app.core.protected.OverpassZones.Outcome.OK -> zonesOkMessage + result.zones
                ru.azimut.app.core.protected.OverpassZones.Outcome.EMPTY -> zonesEmptyMessage
                ru.azimut.app.core.protected.OverpassZones.Outcome.NO_NET -> zonesNoNetMessage
                ru.azimut.app.core.protected.OverpassZones.Outcome.SERVER_BUSY -> zonesBusyMessage
                ru.azimut.app.core.protected.OverpassZones.Outcome.FAILED -> zonesFailedMessage
            },
        )
    }
}
