package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.poi.PoiCache
import ru.azimut.app.ui.map.MapCamera
import ru.azimut.app.ui.tr

/**
 * «POI этой области»: loads OpenStreetMap POIs around the viewport. The span grows as the map
 * zooms out, so a continent-wide request is never sent by accident.
 */
@Composable
internal fun rememberPoiDownload(
    scope: CoroutineScope,
    camera: MapCamera?,
    currentGeo: GeoPoint?,
    busyNow: () -> Boolean,
    onBusy: (Boolean) -> Unit,
    onVersion: () -> Unit,
    onMessage: (String?) -> Unit,
): () -> Unit {
    val noFixMessage = tr("Нет GPS-фикса. Дождитесь определения координат.", "No GPS fix yet.")
    val poiOkPrefix = tr("POI загружены: ", "POI loaded: ")
    val poiEmptyMsg = tr("В этой области POI не найдено.", "No POI found in this area.")
    val poiNoNetMsg = tr("Нет сети — POI не загружены.", "No network — POI not loaded.")
    val poiBusyMsg = tr("Сервис OSM занят, повторите позже.", "OSM server is busy, try again later.")
    val poiFailedMsg = tr("Не удалось загрузить POI.", "Could not load POI.")
    val latestCamera by rememberUpdatedState(camera)
    val latestFix by rememberUpdatedState(currentGeo)
    return {
        if (!busyNow()) {
            val cam =
                latestCamera ?: latestFix?.let {
                    MapCamera(it.lat, it.lon, 14.0)
                }
            if (cam == null) {
                onMessage(noFixMessage)
            } else {
                val span =
                    when {
                        cam.zoom >= 13 -> 0.05
                        cam.zoom >= 11 -> 0.15
                        cam.zoom >= 9 -> 0.4
                        else -> 0.8
                    }
                onBusy(true)
                scope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            PoiCache.fetchRegion(
                                cam.lat - span,
                                cam.lon - span,
                                cam.lat + span,
                                cam.lon + span,
                            )
                        }
                    onBusy(false)
                    onVersion()
                    onMessage(
                        when (result.outcome) {
                            PoiCache.Outcome.OK -> poiOkPrefix + result.count
                            PoiCache.Outcome.EMPTY -> poiEmptyMsg
                            PoiCache.Outcome.NO_NET -> poiNoNetMsg
                            PoiCache.Outcome.SERVER_BUSY -> poiBusyMsg
                            PoiCache.Outcome.FAILED -> poiFailedMsg
                        },
                    )
                }
            }
        }
    }
}
