package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.map.MapStyles
import ru.azimut.app.core.map.UserMaps
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.ui.tr

/**
 * Top-right map cluster: tracks (eye), POI, layers and search, moved as one group by the ⠿ grip
 * in layout-edit mode. Extracted from `MapScreen` to keep that file smaller.
 */
@Composable
internal fun BoxScope.MapTopCluster(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    layoutEdit: Boolean,
    liveGroupOffsets: MutableMap<String, Pair<Float, Float>>,
    onControlMoved: (String, Float, Float) -> Unit,
    controlSize: Dp,
    controlSpacing: Dp,
    compact: Boolean,
    points: List<Waypoint>,
    poiVersion: Int,
    onShowTrackPicker: (Boolean) -> Unit,
    onShowPoiTypes: (Boolean) -> Unit,
    showLayers: Boolean,
    onShowLayers: (Boolean) -> Unit,
    showSearch: Boolean,
    onShowSearch: (Boolean) -> Unit,
    onGo: (GeoPoint) -> Unit,
) {
    // POI toggle + Layers, with Search right under Layers: top-right corner.
    // In a short landscape window a vertical stack would collide with the centred recording
    // rail (Layers/Search were hidden under it), so the cluster becomes a horizontal row.
    val content: @Composable () -> Unit = {
        if (layoutEdit) {
            // The buttons themselves swallow drags on some devices, so the cluster is moved
            // by this small grip (the whole group follows it).
            Surface(
                modifier =
                    Modifier
                        .size(28.dp)
                        .then(groupDragOnly("top", layoutEdit, settings.controlOffsets, onControlMoved, liveGroupOffsets)),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            ) {
                Text("⠿", modifier = Modifier.padding(4.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
        if ("tracks" !in settings.hiddenControls) {
            MapControl(
                // Eye = journal tracks sheet: which tracks are drawn and in which colour.
                Icons.Filled.Visibility,
                tr("Треки на карте", "Tracks on the map"),
                true,
                size = controlSize,
                modifier = controlDragModifier("tracks", layoutEdit, settings.controlOffsets, onControlMoved),
                dragMode = layoutEdit,
            ) {
                onShowTrackPicker(true)
            }
        }
        // POI next to the eye: tap toggles the layer, long press picks the types.
        if ("poi" !in settings.hiddenControls) {
            MapControl(
                Icons.Filled.Place,
                tr("Точки POI: вкл/выкл (долгий тап — типы)", "POI points: on/off (long press for types)"),
                settings.showPois,
                size = controlSize,
                modifier = controlDragModifier("poi", layoutEdit, settings.controlOffsets, onControlMoved),
                dragMode = layoutEdit,
                onLongPress = { onShowPoiTypes(true) },
            ) {
                onSettingsChange(settings.copy(showPois = !settings.showPois))
            }
            if ("layers" !in settings.hiddenControls) {
                Box {
                    MapControl(
                        Icons.Filled.Layers,
                        tr("Слои", "Layers"),
                        settings.mapLayer == "satellite" || settings.overlayEnabled,
                        size = controlSize,
                        modifier = controlDragModifier("layers", layoutEdit, settings.controlOffsets, onControlMoved),
                        dragMode = layoutEdit,
                    ) {
                        onShowLayers(true)
                    }
                    if (showLayers) {
                        MapLayersSheet(
                            settings = settings,
                            onSettingsChange = onSettingsChange,
                            allStyles =
                                MapStyles.all +
                                    ru.azimut.app.core.map.UserXyz
                                        .asStyles(),
                            overlayOptions =
                                MapStyles.satelliteOptions +
                                    MapStyles.overlayStyles.map {
                                        it.cacheLayer to Pair(it.titleRu, it.titleEn)
                                    } +
                                    ru.azimut.app.core.map.UserXyz.asStyles().map {
                                        it.cacheLayer to Pair(it.titleRu, it.titleEn)
                                    } +
                                    UserMaps.stylesFlow
                                        .collectAsState()
                                        .value
                                        .map { it.cacheLayer to Pair(it.titleRu, it.titleEn) },
                            onPoiTypes = { onShowPoiTypes(true) },
                            onDismiss = { onShowLayers(false) },
                        )
                    }
                }
            }
        }
        if ("search" !in settings.hiddenControls) {
            MapControl(
                Icons.Filled.Search,
                tr("Поиск", "Search"),
                size = controlSize,
                modifier = controlDragModifier("search", layoutEdit, settings.controlOffsets, onControlMoved),
                dragMode = layoutEdit,
            ) { onShowSearch(true) }
        }
        if (showSearch) {
            MapSearchSheet(
                points =
                    points +
                        remember(poiVersion) {
                            ru.azimut.app.core.poi.PoiCache
                                .asWaypoints()
                        },
                onGo = onGo,
                onDismiss = { onShowSearch(false) },
            )
        }
    }
    val baseModifier =
        Modifier
            .align(Alignment.TopEnd)
            .padding(top = 10.dp, end = 10.dp)
            .then(groupOffsetModifier("top", settings.controlOffsets, liveGroupOffsets))
            .gestureBarrier()
    if (compact) {
        Row(
            baseModifier,
            horizontalArrangement = Arrangement.spacedBy(controlSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    } else {
        Column(
            baseModifier,
            verticalArrangement = Arrangement.spacedBy(controlSpacing),
            horizontalAlignment = Alignment.End,
        ) {
            content()
        }
    }
}
