package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import ru.azimut.app.core.dem.DataNeed
import ru.azimut.app.core.dem.DataNeeds
import ru.azimut.app.core.dem.DemStore
import ru.azimut.app.core.model.GeoPoint

/**
 * When to offer the "Загрузить данные района?" dialog: first fix while recording, hillshade turned
 * on without DEM, or a track opened in a district without DEM. One offer per launch.
 */
@Composable
internal fun MapDataOfferFunnel(
    currentGeo: GeoPoint?,
    recording: Boolean,
    hillshade: Boolean,
    shownTrackStart: GeoPoint?,
    demStore: DemStore,
    zoneFilesLoaded: Boolean,
    offerShown: Boolean,
    onOfferShown: () -> Unit,
    onOffer: (List<DataNeed>) -> Unit,
) {
    fun offerFor(
        lat: Double,
        lon: Double,
    ) {
        val needs = DataNeeds.missing(demStore, lat, lon, zoneFilesLoaded)
        // Only nag about terrain: missing restriction zones alone are not worth a dialog on
        // every launch (they can be fetched from "Данные района" when the user wants them).
        if (DataNeed.DEM in needs) onOffer(needs)
    }
    LaunchedEffect(currentGeo, recording) {
        val fixNow = currentGeo ?: return@LaunchedEffect
        if (!recording || offerShown) return@LaunchedEffect
        onOfferShown()
        offerFor(fixNow.lat, fixNow.lon)
    }
    // Hillshade switched on without DEM around the fix.
    LaunchedEffect(hillshade, currentGeo) {
        if (hillshade && currentGeo != null && !offerShown) {
            offerFor(currentGeo.lat, currentGeo.lon)
            onOfferShown()
        }
    }
    // A track opened on the map in a district without DEM.
    LaunchedEffect(shownTrackStart) {
        val start = shownTrackStart ?: return@LaunchedEffect
        if (!offerShown && !demStore.hasTileFor(start.lat, start.lon)) {
            offerFor(start.lat, start.lon)
            onOfferShown()
        }
    }
}
