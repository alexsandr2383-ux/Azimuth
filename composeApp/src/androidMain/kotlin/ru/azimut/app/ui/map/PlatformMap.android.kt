package ru.azimut.app.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlin.math.min
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.net.ConnectivityReceiver
import ru.azimut.app.core.model.ZoneStyle
import ru.azimut.app.ui.components.BG_TRACK_HEX_COLORS
import ru.azimut.app.ui.components.GRADE_COLORS
import ru.azimut.app.ui.components.LIVE_TRACK_HEX
import ru.azimut.app.ui.components.ROUTE_LINE_HEX
import ru.azimut.app.ui.components.ROUTE_TRAIL_HEX
import ru.azimut.app.ui.components.SHOWN_TRACK_HEX
import ru.azimut.app.ui.components.gradeBucketOf
import ru.azimut.app.ui.components.gradeHex
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import ru.azimut.app.core.map.MapStyle
import ru.azimut.app.core.map.MapStyles
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.routing.RouteSection
import java.io.File
import ru.azimut.app.core.routing.RouteSectionKind

@Composable
actual fun PlatformMap(
    modifier: Modifier,
    currentLocation: GeoPoint?,
    trackPoints: List<TrackPoint>,
    waypoints: List<Waypoint>,
    routePoints: List<GeoPoint>,
    routeSections: List<RouteSection>,
    routeStops: List<GeoPoint>,
    fuelReserve: GeoPoint?,
    fuelEmpty: GeoPoint?,
    mapLayer: String,
    mapStyle: String,
    baseOpacity: Float,
    overlayEnabled: Boolean,
    overlayLayer: String,
    overlayOpacity: Float,
    cacheOnly: Boolean,
    shownTrackPoints: List<GeoPoint>,
    shownTrackGaps: List<Pair<GeoPoint, GeoPoint>>,
    shownTrackGrades: List<Float>?,
    showPois: Boolean,
    mapBearing: Float,
    orientationResetKey: Int,
    onCameraBearingChange: (Float) -> Unit,
    initialCamera: MapCamera?,
    onViewportChange: (lat: Double, lon: Double, zoom: Double) -> Unit,
    recenterKey: Int,
    areaDownloadKey: Int,
    onAreaDownloadProgress: (downloaded: Long, total: Long, complete: Boolean, error: Boolean) -> Unit,
    followLocation: Boolean,
    downloadCorridor: Pair<String, List<GeoPoint>>?,
    /** Saved tracks drawn as thin background lines (journal eye toggle). */
    backgroundTracks: List<List<List<GeoPoint>>>,
    backgroundTrackColors: List<String>,
    demOpacity: Float,
    zoneOpacity: Float,
    planFrom: GeoPoint?,
    planTo: GeoPoint?,
    planVia: List<GeoPoint>,
    protectedAreas: List<ru.azimut.app.core.protected.ProtectedPolygon>,
    trackGrades: List<Float>?,
    sunsetAzimuthDeg: Double?,
    gotoTarget: GeoPoint?,
    gotoKey: Int,
    fitBounds: Pair<GeoPoint, GeoPoint>?,
    fitKey: Int,
    hillshadeTiles: List<ru.azimut.app.core.dem.HillshadeTile>,
    slopeTiles: List<ru.azimut.app.core.dem.HillshadeTile>,
    headingDegrees: Float?,
    corridorKey: Int,
    corridorBounds: Pair<GeoPoint, GeoPoint>?,
    corridorMaxZoom: Int,
    onCorridorProgress: (Long, Long, Boolean, Boolean) -> Unit,
    onDownloadCorridorDone: () -> Unit,
    onWaypointTap: (Waypoint) -> Unit,
    onTap: (GeoPoint) -> Unit,
    onSecondaryTap: (GeoPoint, Offset) -> Unit,
) {
    val context = LocalContext.current
    val mapView = remember { MapView(context).apply { onCreate(null) } }
    val onTapState by rememberUpdatedState(onTap)
    val onSecondaryTapState by rememberUpdatedState(onSecondaryTap)
    val onWaypointTapState by rememberUpdatedState(onWaypointTap)
    val waypointsState by rememberUpdatedState(waypoints)
    val onCameraBearingState by rememberUpdatedState(onCameraBearingChange)
    val onViewportChangeState by rememberUpdatedState(onViewportChange)
    val currentLocationState by rememberUpdatedState(currentLocation)
    val layerState by rememberUpdatedState(mapLayer)
    val styleState by rememberUpdatedState(mapStyle)
    val satelliteState by rememberUpdatedState(overlayLayer)
    val overlayEnabledState by rememberUpdatedState(overlayEnabled)
    val baseOpacityState by rememberUpdatedState(baseOpacity)
    val overlayOpacityState by rememberUpdatedState(overlayOpacity)
    // Cache-only: force MapLibre off the network. A forced value is sticky —
    // connectivity broadcasts do not reset it until it is cleared with null.
    LaunchedEffect(cacheOnly) {
        ConnectivityReceiver.instance(context).setConnected(if (cacheOnly) false else null)
    }

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleVersion by remember { mutableIntStateOf(0) }
    var appliedFitKey by remember { mutableIntStateOf(-1) }
    var appliedStyleKey by remember {
        mutableStateOf(
            styleKey(mapLayer, mapStyle, overlayLayer, overlayEnabled, overlayLayer, baseOpacity, overlayOpacity),
        )
    }
    var centered by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        mapView.onStart()
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    Box(modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                if (map == null) {
                    view.getMapAsync { mapLibreMap ->
                        map = mapLibreMap
                        // Restore the last saved viewport before the first frame; skip the
                        // "jump to first fix" behaviour when a saved position exists.
                        val restored = initialCamera
                        if (restored != null) {
                            mapLibreMap.moveCamera(
                                CameraUpdateFactory.newLatLngZoom(
                                    LatLng(restored.lat, restored.lon),
                                    restored.zoom,
                                ),
                            )
                            centered = true
                        }
                        // The app has its own orientation control in the right-side button stack;
                        // MapLibre's compass sat in the top-right corner and fought that control.
                        mapLibreMap.uiSettings.isCompassEnabled = false
                        mapLibreMap.uiSettings.isRotateGesturesEnabled = true
                        mapLibreMap.addOnCameraIdleListener {
                            onCameraBearingState(mapLibreMap.cameraPosition.bearing.toFloat())
                            mapLibreMap.cameraPosition.target?.let { target ->
                                onViewportChangeState(
                                    target.latitude,
                                    target.longitude,
                                    mapLibreMap.cameraPosition.zoom,
                                )
                            }
                        }
                        mapLibreMap.addOnMapClickListener { latLng ->
                            val screen = mapLibreMap.projection.toScreenLocation(latLng)
                            // A tap on a cluster zooms into it (OsmAnd-style); single points open
                            // their card instead.
                            val cluster = mapLibreMap.queryRenderedFeatures(screen, "waypoints-cluster")
                            if (cluster.isNotEmpty()) {
                                val centre = cluster.firstOrNull()?.geometry() as? Point
                                if (centre != null) {
                                    val nextZoom = (mapLibreMap.cameraPosition.zoom + 2.0).coerceAtMost(18.0)
                                    mapLibreMap.easeCamera(
                                        CameraUpdateFactory.newLatLngZoom(
                                            LatLng(centre.latitude(), centre.longitude()),
                                            nextZoom,
                                        ),
                                        250,
                                    )
                                }
                                return@addOnMapClickListener true
                            }
                            val features =
                                mapLibreMap
                                    .queryRenderedFeatures(screen, "waypoints-layer")
                                    .ifEmpty { mapLibreMap.queryRenderedFeatures(screen, "waypoints-low") }
                            val wpId = features.firstOrNull()?.getStringProperty("id")
                            val wp = wpId?.let { id -> waypointsState.firstOrNull { it.id == id } }
                            if (wp != null) {
                                onWaypointTapState(wp)
                            } else {
                                onTapState(GeoPoint(latLng.latitude, latLng.longitude))
                            }
                            true
                        }
                        mapLibreMap.addOnMapLongClickListener { latLng ->
                            // Screen position in px, so the context menu opens under the finger.
                            val screen = mapLibreMap.projection.toScreenLocation(latLng)
                            onSecondaryTapState(
                                GeoPoint(latLng.latitude, latLng.longitude),
                                Offset(screen.x, screen.y),
                            )
                            true
                        }
                        appliedStyleKey =
                            styleKey(
                                layerState,
                                styleState,
                                satelliteState,
                                overlayEnabledState,
                                satelliteState,
                                baseOpacityState,
                                overlayOpacityState,
                            )
                        applyMapStyle(
                            mapLibreMap,
                            layerState,
                            styleState,
                            satelliteState,
                            overlayEnabledState,
                            satelliteState,
                            baseOpacityState,
                            overlayOpacityState,
                        ) { styleVersion++ }
                    }
                }
            },
        )
    }

    LaunchedEffect(mapLayer, mapStyle, overlayEnabled, overlayLayer, baseOpacity, overlayOpacity) {
        val key =
            styleKey(
                mapLayer,
                mapStyle,
                satelliteState,
                overlayEnabled,
                overlayLayer,
                baseOpacity,
                overlayOpacity,
            )
        if (key != appliedStyleKey) {
            appliedStyleKey = key
            val target = map ?: return@LaunchedEffect
            applyMapStyle(
                target,
                mapLayer,
                mapStyle,
                satelliteState,
                overlayEnabled,
                overlayLayer,
                baseOpacity,
                overlayOpacity,
            ) { styleVersion++ }
        }
    }

    LaunchedEffect(styleVersion, demOpacity, zoneOpacity) {
        val style = map?.style ?: return@LaunchedEffect
        ensureSources(style, demOpacity, zoneOpacity)
    }

    LaunchedEffect(routePoints, routeSections, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("route-src") ?: return@LaunchedEffect
        val sections = routeSections.ifEmpty { listOf(RouteSection(RouteSectionKind.ROAD, routePoints)) }
        val features =
            sections.filter { it.points.size >= 2 }.map { section ->
                Feature
                    .fromGeometry(
                        LineString.fromLngLats(section.points.map { Point.fromLngLat(it.lon, it.lat) }),
                    ).apply { addBooleanProperty("trail", section.kind == RouteSectionKind.TRAIL) }
            }
        source.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    LaunchedEffect(routeStops, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("stops-src") ?: return@LaunchedEffect
        val features =
            routeStops.mapIndexed { index, stop ->
                Feature.fromGeometry(Point.fromLngLat(stop.lon, stop.lat)).apply {
                    addStringProperty(
                        "role",
                        when (index) {
                            0 -> "start"
                            routeStops.lastIndex -> "finish"
                            else -> "via"
                        },
                    )
                }
            }
        source.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    // Fuel ramps: reserve crossing and dry-tank point on the planned route.
    LaunchedEffect(fuelReserve, fuelEmpty, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("fuel-src") ?: return@LaunchedEffect
        val features =
            listOfNotNull(
                fuelReserve?.let {
                    Feature
                        .fromGeometry(Point.fromLngLat(it.lon, it.lat))
                        .apply { addStringProperty("role", "reserve") }
                },
                fuelEmpty?.let {
                    Feature
                        .fromGeometry(Point.fromLngLat(it.lon, it.lat))
                        .apply { addStringProperty("role", "empty") }
                },
            )
        source.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    // Recorded track: single feature, or grade-bucketed features when DEM grades are available.
    LaunchedEffect(trackPoints, trackGrades, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("track-src") ?: return@LaunchedEffect
        // Gap bridges (segStart) are drawn dashed from their own source.
        val gapSource = map?.style?.getSourceAs<GeoJsonSource>("track-gap-src")
        val bridges =
            trackPoints.withIndex().filter { it.index > 0 && it.value.segStart }.map { (i, p) ->
                val a = trackPoints[i - 1]
                Feature.fromGeometry(
                    LineString.fromLngLats(listOf(Point.fromLngLat(a.lon, a.lat), Point.fromLngLat(p.lon, p.lat))),
                )
            }
        gapSource?.setGeoJson(FeatureCollection.fromFeatures(bridges.toTypedArray()))
        val grades = trackGrades
        if (grades != null && grades.size == trackPoints.size - 1 && trackPoints.size >= 2) {
            val features =
                withContext(Dispatchers.Default) {
                    gradeFeatures(trackPoints.map { it.lat to it.lon }, grades)
                }
            source.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
        } else {
            val lines =
                ru.azimut.app.core.model
                    .splitSegments(
                        ru.azimut.app.core.model
                            .simplifyTrack(trackPoints),
                    ).map { seg -> seg.map { Point.fromLngLat(it.lon, it.lat) } }
                    .filter { it.size >= 2 }
            source.setGeoJson(
                FeatureCollection.fromFeatures(
                    lines.map { Feature.fromGeometry(LineString.fromLngLats(it)) }.toTypedArray(),
                ),
            )
        }
    }

    // Track opened from the journal: one feature per segment, so the layer filters can colour
    // each segment by grade and draw recording gaps as separate pieces.
    LaunchedEffect(shownTrackPoints, shownTrackGrades, shownTrackGaps, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("shown-src") ?: return@LaunchedEffect
        val grades = shownTrackGrades
        val gapStarts = shownTrackGaps.map { it.first }.toHashSet()
        val collection =
            withContext(Dispatchers.Default) {
                val features = ArrayList<Feature>(shownTrackPoints.size)
                for (i in 1 until shownTrackPoints.size) {
                    val a = shownTrackPoints[i - 1]
                    val b = shownTrackPoints[i]
                    if (a in gapStarts) continue
                    val bucket =
                        if (grades != null && grades.size == shownTrackPoints.size - 1) {
                            gradeBucket(grades[i - 1])
                        } else {
                            0
                        }
                    features +=
                        Feature
                            .fromGeometry(
                                LineString.fromLngLats(
                                    listOf(Point.fromLngLat(a.lon, a.lat), Point.fromLngLat(b.lon, b.lat)),
                                ),
                            ).apply { addNumberProperty("g", bucket) }
                }
                FeatureCollection.fromFeatures(features.toTypedArray())
            }
        source.setGeoJson(collection)
        map?.style?.getSourceAs<GeoJsonSource>("shown-gap-src")?.setGeoJson(
            FeatureCollection.fromFeatures(
                shownTrackGaps
                    .map { (a, b) ->
                        Feature.fromGeometry(
                            LineString.fromLngLats(
                                listOf(Point.fromLngLat(a.lon, a.lat), Point.fromLngLat(b.lon, b.lat)),
                            ),
                        )
                    }.toTypedArray(),
            ),
        )
    }
    // DEM shading transparency from the district-data dialog: one place for all raster tiles.
    LaunchedEffect(demOpacity, styleVersion) {
        val style = map?.style ?: return@LaunchedEffect
        val alpha = demOpacity.coerceIn(0f, 1f)
        style.layers.forEach { layer ->
            if (layer.id.startsWith("shade-layer-") || layer.id.startsWith("slope-layer-")) {
                layer.setProperties(PropertyFactory.rasterOpacity(alpha))
            }
        }
    }

    // Planned route markers: refreshed whenever the plan changes.
    LaunchedEffect(planFrom, planTo, planVia, styleVersion) {
        val style = map?.style ?: return@LaunchedEffect

        fun setPoint(
            sourceId: String,
            point: GeoPoint?,
        ) {
            val features =
                if (point == null) {
                    emptyArray()
                } else {
                    arrayOf(
                        Feature.fromGeometry(Point.fromLngLat(point.lon, point.lat)),
                    )
                }
            style.getSourceAs<GeoJsonSource>(sourceId)?.setGeoJson(FeatureCollection.fromFeatures(features))
        }
        setPoint("plan-start-src", planFrom)
        setPoint("plan-finish-src", planTo)
        val viaFeatures =
            planVia.map { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }.toTypedArray()
        style.getSourceAs<GeoJsonSource>("plan-via-src")?.setGeoJson(FeatureCollection.fromFeatures(viaFeatures))
    }

    // Protected-area transparency from the district-data dialog.
    LaunchedEffect(zoneOpacity, styleVersion) {
        val style = map?.style ?: return@LaunchedEffect
        val alpha = zoneOpacity.coerceIn(0f, 1f)
        val fill = ZoneStyle.fillAlpha(alpha)
        val line = ZoneStyle.lineAlpha(alpha)
        (style.getLayer("protected-fill") as? org.maplibre.android.style.layers.FillLayer)
            ?.setProperties(PropertyFactory.fillOpacity(fill))
        (style.getLayer("protected-line") as? LineLayer)
            ?.setProperties(PropertyFactory.lineOpacity(line))
    }

    // Protected areas (OOPT): translucent fill + solid outline under the route lines.
    LaunchedEffect(protectedAreas, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("protected-src") ?: return@LaunchedEffect
        val features =
            withContext(Dispatchers.Default) {
                protectedAreas.mapNotNull { polygon ->
                    val rings =
                        polygon.rings.map { ring ->
                            ring.map { p -> Point.fromLngLat(p[0], p[1]) }
                        }
                    if (rings.isEmpty()) return@mapNotNull null
                    Feature.fromGeometry(
                        org.maplibre.geojson.Polygon
                            .fromLngLats(rings),
                    )
                }
            }
        source.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    // Sunset azimuth arrow: a short dashed yellow line at the given azimuth from the fix.
    // Saved points: one GeoJSON source, clustered and collided by MapLibre itself. This replaces
    // a per-point Compose overlay: 7–8k points no longer cost the UI thread anything per frame.
    LaunchedEffect(waypoints, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("waypoints-src") ?: return@LaunchedEffect
        val fallbackIcon =
            "poi-" +
                ru.azimut.app.core.model.PoiTypes.ALL
                    .first()
        val features =
            withContext(Dispatchers.Default) {
                waypoints.map { waypoint ->
                    val icon =
                        if (waypoint.poiType in ru.azimut.app.core.model.PoiTypes.ALL) {
                            "poi-" + waypoint.poiType
                        } else {
                            fallbackIcon
                        }
                    Feature.fromGeometry(Point.fromLngLat(waypoint.lon, waypoint.lat)).apply {
                        addStringProperty("id", waypoint.id)
                        addStringProperty("name", poiLabelText(waypoint.name) ?: "")
                        addStringProperty("icon", icon)
                    }
                }
            }
        val collection = FeatureCollection.fromFeatures(features.toTypedArray())
        source.setGeoJson(collection)
        map?.style?.getSourceAs<GeoJsonSource>("waypoints-plain-src")?.setGeoJson(collection)
    }

    // POI toggle used to be stored but never applied on Android: every layer stayed visible.
    LaunchedEffect(showPois, styleVersion) {
        val style = map?.style ?: return@LaunchedEffect
        val visibility =
            if (showPois) {
                org.maplibre.android.style.layers.Property.VISIBLE
            } else {
                org.maplibre.android.style.layers.Property.NONE
            }
        listOf("waypoints-low", "waypoints-cluster", "waypoints-cluster-count", "waypoints-layer")
            .forEach { id -> style.getLayer(id)?.setProperties(PropertyFactory.visibility(visibility)) }
    }

    LaunchedEffect(currentLocation, headingDegrees, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("location-src") ?: return@LaunchedEffect
        if (currentLocation == null) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        } else {
            val props = com.google.gson.JsonObject()
            props.addProperty("heading", headingDegrees ?: 0f)
            source.setGeoJson(
                FeatureCollection.fromFeature(
                    Feature.fromGeometry(
                        Point.fromLngLat(currentLocation.lon, currentLocation.lat),
                        props,
                    ),
                ),
            )
        }
    }

    // Saved tracks from the journal: thin background lines under everything else.
    LaunchedEffect(backgroundTracks, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("saved-tracks-src") ?: return@LaunchedEffect
        val features =
            withContext(Dispatchers.Default) {
                // "c" is the track index (colour); pieces of one track share it, so a recording
                // gap is simply a missing line instead of a long straight hop.
                val paletteSize = (backgroundTrackColors.size.takeIf { it > 0 } ?: BG_TRACK_COLORS.size)
                backgroundTracks.flatMapIndexed { trackIndex, pieces ->
                    val index = trackIndex % paletteSize
                    pieces.mapNotNull { line ->
                        if (line.size < 2) return@mapNotNull null
                        Feature
                            .fromGeometry(
                                LineString.fromLngLats(
                                    ru.azimut.app.core.model
                                        .simplifyGeoLine(line)
                                        .map { Point.fromLngLat(it.lon, it.lat) },
                                ),
                            ).apply { addNumberProperty("c", index) }
                    }
                }
            }
        source.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    // Custom track colours from the tracks sheet: recolour the per-colour layers and add
    // extra ones when more tracks are shown than the default palette entries.
    LaunchedEffect(backgroundTrackColors, styleVersion) {
        val style = map?.style ?: return@LaunchedEffect
        val palette = backgroundTrackColors.ifEmpty { BG_TRACK_COLORS }
        palette.forEachIndexed { index, hex ->
            val id = "saved-tracks-line-$index"
            val existing = style.getLayer(id) as? LineLayer
            if (existing != null) {
                existing.setProperties(PropertyFactory.lineColor(hex))
            } else {
                style.addLayer(
                    LineLayer(id, "saved-tracks-src")
                        .withProperties(
                            PropertyFactory.lineColor(hex),
                            PropertyFactory.lineWidth(4f),
                            PropertyFactory.lineOpacity(0.9f),
                        ).withFilter(Expression.eq(Expression.get("c"), index)),
                )
            }
        }
    }

    LaunchedEffect(currentLocation, sunsetAzimuthDeg, styleVersion) {
        val source = map?.style?.getSourceAs<GeoJsonSource>("sunset-src") ?: return@LaunchedEffect
        val az = sunsetAzimuthDeg
        val loc = currentLocation
        if (az == null || loc == null) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        } else {
            val lengthM = 2_000.0
            val dLat = (lengthM * kotlin.math.cos(az * kotlin.math.PI / 180.0)) / 111_320.0
            val dLon =
                (lengthM * kotlin.math.sin(az * kotlin.math.PI / 180.0)) /
                    (111_320.0 * kotlin.math.cos(loc.lat * kotlin.math.PI / 180.0))
            val line =
                LineString.fromLngLats(
                    listOf(Point.fromLngLat(loc.lon, loc.lat), Point.fromLngLat(loc.lon + dLon, loc.lat + dLat)),
                )
            source.setGeoJson(FeatureCollection.fromFeature(Feature.fromGeometry(line)))
        }
    }

    // Hillshade overlays from the DEM: one ImageSource per tile.
    LaunchedEffect(hillshadeTiles, styleVersion) {
        val style = map?.style ?: return@LaunchedEffect
        val wanted = hillshadeTiles.associateBy { it.name }
        for (tile in wanted.values) {
            val id = "shade-" + tile.name
            val source = style.getSource(id)
            val quad =
                org.maplibre.android.geometry.LatLngQuad(
                    org.maplibre.android.geometry
                        .LatLng(tile.latTop, tile.lonLeft),
                    org.maplibre.android.geometry
                        .LatLng(tile.latTop, tile.lonRight),
                    org.maplibre.android.geometry
                        .LatLng(tile.latBottom, tile.lonRight),
                    org.maplibre.android.geometry
                        .LatLng(tile.latBottom, tile.lonLeft),
                )
            val bitmap =
                android.graphics.Bitmap
                    .createBitmap(
                        tile.width,
                        tile.height,
                        android.graphics.Bitmap.Config.ARGB_8888,
                    ).apply { setPixels(tile.pixels, 0, tile.width, 0, 0, tile.width, tile.height) }
            val existing = source as? org.maplibre.android.style.sources.ImageSource
            if (existing == null) {
                style.addSource(
                    org.maplibre.android.style.sources
                        .ImageSource(id, quad, bitmap),
                )
                addBelowLines(
                    style,
                    org.maplibre.android.style.layers
                        .RasterLayer("shade-layer-" + tile.name, id)
                        .withProperties(PropertyFactory.rasterOpacity(demOpacity.coerceIn(0f, 1f))),
                )
            } else {
                // ImageSource has no in-place bitmap swap in this version: replace the source.
                style.removeLayer("shade-layer-" + tile.name)
                style.removeSource(id)
                style.addSource(
                    org.maplibre.android.style.sources
                        .ImageSource(id, quad, bitmap),
                )
                addBelowLines(
                    style,
                    org.maplibre.android.style.layers
                        .RasterLayer("shade-layer-" + tile.name, id)
                        .withProperties(PropertyFactory.rasterOpacity(demOpacity.coerceIn(0f, 1f))),
                )
            }
        }
        // Drop shade sources no longer requested (DEM removed, tile scrolled away).
        val stale =
            style.sources
                .filterIsInstance<org.maplibre.android.style.sources.ImageSource>()
                .map { it.id }
                .filter { it.startsWith("shade-") && it.removePrefix("shade-") !in wanted.keys }
        for (name in stale) {
            style.removeLayer("shade-layer-" + name.removePrefix("shade-"))
            style.removeSource(name)
        }
    }

    // Steepness overlay (settings.slopeOverlay): same tiles, painted above the hillshade and
    // below the track lines so tracks stay readable.
    LaunchedEffect(slopeTiles, styleVersion, demOpacity) {
        val style = map?.style ?: return@LaunchedEffect
        val wanted = slopeTiles.associateBy { it.name }
        for (tile in wanted.values) {
            val id = "slope-" + tile.name
            val quad =
                org.maplibre.android.geometry.LatLngQuad(
                    org.maplibre.android.geometry
                        .LatLng(tile.latTop, tile.lonLeft),
                    org.maplibre.android.geometry
                        .LatLng(tile.latTop, tile.lonRight),
                    org.maplibre.android.geometry
                        .LatLng(tile.latBottom, tile.lonRight),
                    org.maplibre.android.geometry
                        .LatLng(tile.latBottom, tile.lonLeft),
                )
            val bitmap =
                android.graphics.Bitmap
                    .createBitmap(
                        tile.width,
                        tile.height,
                        android.graphics.Bitmap.Config.ARGB_8888,
                    ).apply { setPixels(tile.pixels, 0, tile.width, 0, 0, tile.width, tile.height) }
            style.removeLayer("slope-layer-" + tile.name)
            style.removeSource(id)
            style.addSource(
                org.maplibre.android.style.sources
                    .ImageSource(id, quad, bitmap),
            )
            addBelowLines(
                style,
                org.maplibre.android.style.layers
                    .RasterLayer("slope-layer-" + tile.name, id)
                    .withProperties(PropertyFactory.rasterOpacity(demOpacity.coerceIn(0f, 1f))),
            )
        }
        val stale =
            style.sources
                .filterIsInstance<org.maplibre.android.style.sources.ImageSource>()
                .map { it.id }
                .filter { it.startsWith("slope-") && it.removePrefix("slope-") !in wanted.keys }
        for (name in stale) {
            style.removeLayer("slope-layer-" + name.removePrefix("slope-"))
            style.removeSource(name)
        }
    }

    // "Go to coordinates": recentre on the requested point.
    LaunchedEffect(map, gotoKey) {
        val target = gotoTarget ?: return@LaunchedEffect
        if (gotoKey == 0) return@LaunchedEffect
        map?.easeCamera(
            CameraUpdateFactory.newLatLngZoom(
                org.maplibre.android.geometry
                    .LatLng(target.lat, target.lon),
                maxOf(map?.cameraPosition?.zoom ?: 11.0, 11.0),
            ),
            250,
        )
    }

    // A track opened from the journal: frame the whole track instead of leaving the camera put.
    LaunchedEffect(fitKey, styleVersion) {
        val box = fitBounds ?: return@LaunchedEffect
        // A camera update issued before the style is ready is silently dropped, so wait for it
        // (styleVersion) and keep the old key-based guard to fit only once per opened track.
        if (fitKey == 0 || styleVersion == 0) return@LaunchedEffect
        // The effect also re-runs on style changes; refitting would throw away the user's pan/zoom.
        if (appliedFitKey == fitKey) return@LaunchedEffect
        appliedFitKey = fitKey
        runCatching {
            map?.easeCamera(
                CameraUpdateFactory.newLatLngBounds(
                    org.maplibre.android.geometry.LatLngBounds.from(
                        box.second.lat,
                        box.second.lon,
                        box.first.lat,
                        box.first.lon,
                    ),
                    96,
                ),
                600,
            )
        }.onFailure {
            ru.azimut.app.core.log.AppLog
                .error("Fit", "easeCamera failed", it)
        }
    }

    // In north-up mode location updates must not move the camera, or panning would be impossible.
    LaunchedEffect(map, mapBearing, orientationResetKey, followLocation, currentLocation.takeIf { followLocation }) {
        val target = map ?: return@LaunchedEffect
        val camera = CameraPosition.Builder(target.cameraPosition).bearing(mapBearing.toDouble())
        if (followLocation && currentLocation != null) {
            camera.target(LatLng(currentLocation.lat, currentLocation.lon))
        }
        target.easeCamera(CameraUpdateFactory.newCameraPosition(camera.build()), 250)
    }

    // "Back to location" button: re-centre on the current fix, keep the current zoom.
    LaunchedEffect(map, recenterKey) {
        val target = map ?: return@LaunchedEffect
        if (recenterKey == 0) return@LaunchedEffect
        val location = currentLocationState ?: return@LaunchedEffect
        target.easeCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(location.lat, location.lon),
                target.cameraPosition.zoom,
            ),
            250,
        )
    }

    // Visible-area offline download: the mobile counterpart of the desktop "Download" button.
    // MapLibre keeps the tiles in its own offline database, so the map serves them with no network.
    val areaProgressState by rememberUpdatedState(onAreaDownloadProgress)
    val corridorProgressState by rememberUpdatedState(onCorridorProgress)
    val corridorMaxZoomState by rememberUpdatedState(corridorMaxZoom)
    val corridorBoundsState by rememberUpdatedState(corridorBounds)
    var corridorRegion by remember { mutableStateOf<OfflineRegion?>(null) }
    LaunchedEffect(corridorKey) {
        if (corridorKey == 0) return@LaunchedEffect
        val target = map ?: return@LaunchedEffect
        if (corridorRegion != null) return@LaunchedEffect // one region at a time
        val bounds = corridorBoundsState ?: return@LaunchedEffect
        val style = MapStyles.byId(styleState)
        val styleUrl =
            offlineStyleUrl(context, style, layerState == "satellite", satelliteState)
                ?: return@LaunchedEffect
        val definition =
            OfflineTilePyramidRegionDefinition(
                styleUrl,
                LatLngBounds
                    .Builder()
                    .include(LatLng(bounds.first.lat, bounds.first.lon))
                    .include(LatLng(bounds.second.lat, bounds.second.lon))
                    .build(),
                8.0,
                corridorMaxZoomState.toDouble().coerceAtLeast(8.0),
                context.resources.displayMetrics.density,
            )
        OfflineManager.getInstance(context).createOfflineRegion(
            definition,
            ByteArray(0),
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(region: OfflineRegion) {
                    corridorRegion = region
                    region.setObserver(
                        object : OfflineRegion.OfflineRegionObserver {
                            override fun onStatusChanged(status: OfflineRegionStatus) {
                                corridorProgressState(
                                    status.completedResourceCount,
                                    status.requiredResourceCount,
                                    status.isComplete,
                                    false,
                                )
                                if (status.isComplete) corridorRegion = null
                            }

                            override fun onError(error: OfflineRegionError) {
                                corridorProgressState(0, 0, false, true)
                                corridorRegion = null
                            }

                            override fun mapboxTileCountLimitExceeded(limit: Long) {
                                corridorProgressState(0, limit, false, true)
                                corridorRegion = null
                            }
                        },
                    )
                    region.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    corridorProgressState(0, 0, false, true)
                }
            },
        )
    }
    var offlineRegion by remember { mutableStateOf<OfflineRegion?>(null) }
    LaunchedEffect(areaDownloadKey) {
        if (areaDownloadKey == 0) return@LaunchedEffect
        val target = map ?: return@LaunchedEffect
        if (offlineRegion != null) return@LaunchedEffect // one region at a time
        val style = MapStyles.byId(styleState)
        val styleUrl =
            offlineStyleUrl(context, style, layerState == "satellite", satelliteState)
                ?: return@LaunchedEffect
        val zoom = target.cameraPosition.zoom
        val definition =
            OfflineTilePyramidRegionDefinition(
                styleUrl,
                target.projection.visibleRegion.latLngBounds,
                zoom.coerceAtLeast(1.0),
                min(zoom + 2, style.androidMaxZoom.toDouble()).coerceAtLeast(zoom),
                context.resources.displayMetrics.density,
            )
        OfflineManager.getInstance(context).createOfflineRegion(
            definition,
            ByteArray(0),
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(region: OfflineRegion) {
                    offlineRegion = region
                    region.setObserver(
                        object : OfflineRegion.OfflineRegionObserver {
                            override fun onStatusChanged(status: OfflineRegionStatus) {
                                areaProgressState(
                                    status.completedResourceCount,
                                    status.requiredResourceCount,
                                    status.isComplete,
                                    false,
                                )
                                if (status.isComplete) offlineRegion = null
                            }

                            override fun onError(error: OfflineRegionError) {
                                areaProgressState(0, 0, false, true)
                                offlineRegion = null
                            }

                            override fun mapboxTileCountLimitExceeded(limit: Long) {
                                areaProgressState(0, limit, false, true)
                                offlineRegion = null
                            }
                        },
                    )
                    region.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    areaProgressState(0, 0, false, true)
                }
            },
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            // Stop downloads and drop the reference: the region stays in the
            // OfflineManager (downloaded tiles are kept) but is no longer driven.
            offlineRegion?.setDownloadState(OfflineRegion.STATE_INACTIVE)
            offlineRegion = null
            // "Maps along the route" is a second region; leaving the map must stop it too.
            corridorRegion?.setDownloadState(OfflineRegion.STATE_INACTIVE)
            corridorRegion = null
        }
    }

    LaunchedEffect(currentLocation) {
        val location = currentLocation ?: return@LaunchedEffect
        if (!centered) {
            centered = true
            map?.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(location.lat, location.lon), 14.0),
            )
        }
    }
}

private fun ensureSources(
    style: Style,
    demOpacity: Float,
    zoneOpacity: Float,
) {
    val gradeColors = GRADE_COLORS.map { gradeHex(it) }
    if (style.getSource("saved-tracks-src") == null) {
        // Registered first so journal tracks stay under the recorded/route lines.
        // One vivid color per track (cycled) instead of a single dull grey.
        style.addSource(GeoJsonSource("saved-tracks-src", FeatureCollection.fromFeatures(emptyArray())))
        BG_TRACK_COLORS.forEachIndexed { index, color ->
            style.addLayer(
                LineLayer("saved-tracks-line-$index", "saved-tracks-src")
                    .withProperties(
                        PropertyFactory.lineColor(color),
                        PropertyFactory.lineWidth(4f),
                        PropertyFactory.lineOpacity(0.9f),
                    ).withFilter(Expression.eq(Expression.get("c"), index)),
            )
        }
    }
    if (style.getSource("protected-src") == null) {
        style.addSource(GeoJsonSource("protected-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            org.maplibre.android.style.layers.FillLayer("protected-fill", "protected-src").withProperties(
                PropertyFactory.fillColor("#C62828"),
                PropertyFactory.fillOpacity(ZoneStyle.fillAlpha(zoneOpacity)),
            ),
        )
        style.addLayer(
            org.maplibre.android.style.layers.LineLayer("protected-line", "protected-src").withProperties(
                PropertyFactory.lineColor("#EF5350"),
                PropertyFactory.lineWidth(2.5f),
                PropertyFactory.lineOpacity(ZoneStyle.lineAlpha(zoneOpacity)),
            ),
        )
    }
    if (style.getSource("route-src") == null) {
        style.addSource(GeoJsonSource("route-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            LineLayer("route-line", "route-src")
                .withProperties(
                    PropertyFactory.lineColor(ROUTE_LINE_HEX),
                    PropertyFactory.lineWidth(6f),
                ).withFilter(Expression.eq(Expression.get("trail"), false)),
        )
        // Trails: dashed orange so "TRAIL (not a road)" stands out from the road route.
        style.addLayer(
            LineLayer("route-trail", "route-src")
                .withProperties(
                    PropertyFactory.lineColor(ROUTE_TRAIL_HEX),
                    PropertyFactory.lineWidth(7f),
                    PropertyFactory.lineDasharray(arrayOf(1.6f, 1.0f)),
                ).withFilter(Expression.eq(Expression.get("trail"), true)),
        )
    }
    if (style.getSource("stops-src") == null) {
        style.addSource(GeoJsonSource("stops-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            CircleLayer("stops-layer", "stops-src").withProperties(
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor("#1565C0"),
                PropertyFactory.circleColor(
                    Expression.match(
                        Expression.get("role"),
                        Expression.color(android.graphics.Color.WHITE),
                        Expression.stop("start", Expression.color(android.graphics.Color.parseColor("#2E7D32"))),
                        // Black, not red: the finish marker is a black-and-white flag.
                        Expression.stop("finish", Expression.color(android.graphics.Color.parseColor("#1C1C1E"))),
                    ),
                ),
            ),
        )
    }
    if (style.getSource("fuel-src") == null) {
        style.addSource(GeoJsonSource("fuel-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            CircleLayer("fuel-layer", "fuel-src").withProperties(
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleColor(
                    Expression.match(
                        Expression.get("role"),
                        Expression.color(android.graphics.Color.parseColor("#E65100")),
                        Expression.stop("reserve", Expression.color(android.graphics.Color.parseColor("#FF9800"))),
                        Expression.stop("empty", Expression.color(android.graphics.Color.parseColor("#6A1B9A"))),
                    ),
                ),
            ),
        )
    }
    if (style.getSource("track-src") == null) {
        style.addSource(GeoJsonSource("track-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            LineLayer("track-line", "track-src")
                .withProperties(
                    PropertyFactory.lineColor(LIVE_TRACK_HEX),
                    PropertyFactory.lineWidth(6f),
                ).withFilter(
                    Expression.eq(Expression.has(Expression.get("grade")), Expression.literal(false)),
                ),
        )
        style.addSource(GeoJsonSource("track-gap-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            LineLayer("track-gap", "track-gap-src").withProperties(
                PropertyFactory.lineColor("#455A64"),
                PropertyFactory.lineWidth(4f),
                PropertyFactory.lineDasharray(arrayOf(2f, 2f)),
            ),
        )
        // Grade-colored segments when DEM grades are available.
        gradeColors.forEachIndexed { index, color ->
            style.addLayer(
                LineLayer("track-grade-" + index, "track-src")
                    .withProperties(
                        PropertyFactory.lineColor(color),
                        PropertyFactory.lineWidth(5f),
                        // String compare: a numeric property did not match the literal filter on device.
                    ).withFilter(Expression.eq(Expression.get("grade"), Expression.literal((index + 1).toString()))),
            )
        }
    }
    if (style.getSource("shown-src") == null) {
        style.addSource(GeoJsonSource("shown-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            LineLayer("shown-line", "shown-src")
                .withProperties(
                    PropertyFactory.lineColor(SHOWN_TRACK_HEX),
                    PropertyFactory.lineWidth(6f),
                ).withFilter(Expression.eq(Expression.get("g"), 0)),
        )
        // Same pattern as the saved background tracks (which colour correctly on device):
        // one source, one layer per grade bucket with a numeric property filter.
        gradeColors.forEachIndexed { index, color ->
            style.addLayer(
                LineLayer("shown-grade-$index", "shown-src")
                    .withProperties(
                        PropertyFactory.lineColor(color),
                        PropertyFactory.lineWidth(6f),
                    ).withFilter(Expression.eq(Expression.get("g"), index + 1)),
            )
        }
    }
    if (style.getSource("shown-gap-src") == null) {
        style.addSource(GeoJsonSource("shown-gap-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            LineLayer("shown-gap", "shown-gap-src").withProperties(
                PropertyFactory.lineColor("#8D6E63"),
                PropertyFactory.lineWidth(3f),
                PropertyFactory.lineDasharray(arrayOf(2f, 2f)),
            ),
        )
    }
    if (style.getSource("sunset-src") == null) {
        style.addSource(GeoJsonSource("sunset-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            LineLayer("sunset-line", "sunset-src").withProperties(
                PropertyFactory.lineColor("#FFD54F"),
                PropertyFactory.lineWidth(4f),
                PropertyFactory.lineDasharray(arrayOf(2f, 1.5f)),
            ),
        )
    }
    if (style.getSource("waypoints-src") == null) {
        // Thousands of saved points: let MapLibre cluster and collide them natively (OsmAnd-style)
        // instead of drawing one Compose marker per point.
        style.addSource(
            GeoJsonSource(
                "waypoints-src",
                FeatureCollection.fromFeatures(emptyArray()),
                GeoJsonOptions()
                    .withCluster(true)
                    .withClusterRadius(50)
                    // Clusters are a single zoom band: circles appear at z15 and break at z16,
                    // where single icons and names take over (waypoints-layer minZoom = 16).
                    .withClusterMaxZoom(12),
            ),
        )
        ensurePoiIcons(style)
        style.addLayer(
            org.maplibre.android.style.layers
                .CircleLayer("waypoints-cluster", "waypoints-src")
                .withProperties(
                    PropertyFactory.circleColor("#1E88E5"),
                    // Semi-transparent and screen-size stable: at a distance the circles used to
                    // grow with point_count (more merged points) and cover the whole map.
                    PropertyFactory.circleOpacity(0.7f),
                    PropertyFactory.circleRadius(
                        Expression.interpolate(
                            Expression.linear(),
                            Expression.zoom(),
                            Expression.stop(10f, 10f),
                            Expression.stop(13f, 11.5f),
                            Expression.stop(15f, 13f),
                        ),
                    ),
                    PropertyFactory.circleStrokeWidth(1.5f),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                ).withFilter(Expression.has("point_count"))
                .apply {
                    // District clusters: z8..11.6, then compact icons, then full icons.
                    minZoom = 8f
                    maxZoom = 11.6f
                },
        )
        style.addLayer(
            org.maplibre.android.style.layers
                .SymbolLayer("waypoints-cluster-count", "waypoints-src")
                .withProperties(
                    PropertyFactory.textField(Expression.get("point_count")),
                    PropertyFactory.textFont(arrayOf(POI_FONT)),
                    PropertyFactory.textSize(
                        Expression.interpolate(
                            Expression.linear(),
                            Expression.zoom(),
                            Expression.stop(10f, 9.5f),
                            Expression.stop(15f, 11.5f),
                        ),
                    ),
                    PropertyFactory.textColor("#FFFFFF"),
                    PropertyFactory.textAllowOverlap(true),
                    PropertyFactory.textIgnorePlacement(true),
                ).withFilter(Expression.has("point_count"))
                .apply {
                    // District clusters: z8..11.6, then compact icons, then full icons.
                    minZoom = 8f
                    maxZoom = 11.6f
                },
        )
        // A second, unclustered copy for overview zooms: a clustered source emits only cluster
        // features below maxZoom, so the low-zoom icon layer had nothing to draw.
        style.addSource(
            GeoJsonSource("waypoints-plain-src", FeatureCollection.fromFeatures(emptyArray())),
        )
        style.addLayerBelow(
            org.maplibre.android.style.layers
                .SymbolLayer("waypoints-low", "waypoints-plain-src")
                .withProperties(
                    // Individual points stay visible under the cluster circles: peaks and other
                    // precise waypoints must not disappear just because they were grouped.
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconSize(0.5f),
                    PropertyFactory.iconAllowOverlap(false),
                    PropertyFactory.iconIgnorePlacement(false),
                ).apply {
                    minZoom = 8f
                    maxZoom = 12f
                },
            "waypoints-cluster",
        )
        style.addLayer(
            org.maplibre.android.style.layers
                .SymbolLayer("waypoints-layer", "waypoints-plain-src")
                .withProperties(
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconSize(
                        Expression.interpolate(
                            Expression.linear(),
                            Expression.zoom(),
                            Expression.stop(12f, 0.8f),
                            Expression.stop(16f, 1.25f),
                        ),
                    ),
                    PropertyFactory.iconAllowOverlap(false),
                    PropertyFactory.iconIgnorePlacement(false),
                    // Names are drawn by the engine with native collision handling (OsmAnd-style)
                    // instead of a per-point Compose overlay. They start at z13 so z12 stays compact.
                    PropertyFactory.textField(Expression.get("name")),
                    PropertyFactory.textFont(arrayOf(POI_FONT)),
                    PropertyFactory.textSize(
                        Expression.interpolate(
                            Expression.linear(),
                            Expression.zoom(),
                            Expression.stop(12f, 0f),
                            Expression.stop(13f, 10f),
                            Expression.stop(16f, 13f),
                        ),
                    ),
                    PropertyFactory.textColor("#12324A"),
                    PropertyFactory.textHaloColor("#F2F6FA"),
                    PropertyFactory.textHaloWidth(1.4f),
                    PropertyFactory.textAnchor(org.maplibre.android.style.layers.Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textOffset(arrayOf(0f, 1.1f)),
                    PropertyFactory.textAllowOverlap(false),
                    PropertyFactory.textIgnorePlacement(false),
                )
                // Full icons from z12; the clustered source only feeds the z8..11.6 circles.
                .apply { minZoom = 12f },
        )
    }
    if (style.getSource("location-src") == null) {
        style.addSource(GeoJsonSource("location-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addImage("location-arrow", locationArrowBitmap())
        style.addLayer(
            org.maplibre.android.style.layers.SymbolLayer("location-layer", "location-src").withProperties(
                PropertyFactory.iconImage("location-arrow"),
                PropertyFactory.iconRotate(
                    Expression.coalesce(Expression.get("heading"), Expression.literal(0f)),
                ),
                PropertyFactory.iconRotationAlignment(org.maplibre.android.style.layers.Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
    }
    // Planned route: start/finish flags and via dots, above the route line itself.
    if (style.getSource("plan-start-src") == null) {
        style.addImage("plan-start-flag", planFlagBitmap(finish = false))
        style.addImage("plan-finish-flag", planFlagBitmap(finish = true))
        style.addSource(GeoJsonSource("plan-start-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addSource(GeoJsonSource("plan-finish-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addSource(GeoJsonSource("plan-via-src", FeatureCollection.fromFeatures(emptyArray())))
        style.addLayer(
            org.maplibre.android.style.layers
                .CircleLayer("plan-via-layer", "plan-via-src")
                .withProperties(
                    PropertyFactory.circleRadius(5f),
                    PropertyFactory.circleColor("#FFEA00"),
                    PropertyFactory.circleStrokeWidth(2f),
                    PropertyFactory.circleStrokeColor("#1C1C1E"),
                ),
        )
        style.addLayer(
            org.maplibre.android.style.layers
                .SymbolLayer("plan-start-layer", "plan-start-src")
                .withProperties(
                    PropertyFactory.iconImage("plan-start-flag"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconAnchor("bottom"),
                ),
        )
        style.addLayer(
            org.maplibre.android.style.layers
                .SymbolLayer("plan-finish-layer", "plan-finish-src")
                .withProperties(
                    PropertyFactory.iconImage("plan-finish-flag"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconAnchor("bottom"),
                ),
        )
    }
}

// Font stack name; the glyph PBFs live in assets/fonts/Azimut/.
private const val POI_FONT = "Azimut"

private fun ensurePoiIcons(style: Style) {
    for (type in ru.azimut.app.core.model.PoiTypes.ALL) {
        val id = "poi-$type"
        // A broken glyph must not take the whole waypoint layer down with it.
        runCatching { if (style.getImage(id) == null) style.addImage(id, poiIconBitmap(type)) }
            .onFailure { android.util.Log.e("AzimutPoiIcon", "icon $type failed: ${it.javaClass.simpleName}: ${it.message}") }
    }
}

internal fun poiIconBitmap(type: String): android.graphics.Bitmap {
    val size = 96
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val s = 26f
    if (type == ru.azimut.app.core.model.PoiTypes.CACHE) {
        drawGeocacheEmblem(c, cx, cy, s)
        return bmp
    }
    val color =
        android.graphics.Color.parseColor(
            ru.azimut.app.ui.components
                .poiTypeColorHex(type),
        )
    val (shapes, accents) = poiGlyph(type, cx, cy, s)
    val paint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            strokeJoin = android.graphics.Paint.Join.ROUND
            strokeCap = android.graphics.Paint.Cap.ROUND
            style = android.graphics.Paint.Style.FILL_AND_STROKE
        }
    // A soft shadow separates the glyph from light and dark map tiles alike.
    c.save()
    c.translate(1.5f, 2f)
    paint.color = android.graphics.Color.argb(60, 0, 0, 0)
    paint.strokeWidth = 12f
    shapes.forEach { c.drawPath(it, paint) }
    c.restore()
    // White rim: the marker stays readable on satellite imagery and on the light base map.
    paint.color = android.graphics.Color.WHITE
    paint.strokeWidth = 9f
    shapes.forEach { c.drawPath(it, paint) }
    // Coloured glyph, no circular badge — like OsmAnd's pictograms but drawn from scratch.
    paint.color = color
    paint.strokeWidth = 2.2f
    shapes.forEach { c.drawPath(it, paint) }
    paint.color = android.graphics.Color.WHITE
    accents.forEach { c.drawPath(it, paint) }
    return bmp
}

/**
 * Geocache marker: the geocaching.su mark — four-colour ring, orange disc, dark pennant on a
 * pole. It is a logo, so it keeps its own colours instead of the shared one-colour glyph style.
 */
private fun drawGeocacheEmblem(
    c: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    s: Float,
) {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val ring = s * 0.44f
    val outer = s * 1.12f
    val discR = outer - ring
    val shadow =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(60, 0, 0, 0)
        }
    c.drawCircle(cx + 1.5f, cy + 2f, outer, shadow)
    paint.color = android.graphics.Color.WHITE
    c.drawCircle(cx, cy, outer, paint)
    val ringColors =
        intArrayOf(
            android.graphics.Color.parseColor("#FFD400"),
            android.graphics.Color.parseColor("#00A651"),
            android.graphics.Color.parseColor("#0072BC"),
            android.graphics.Color.parseColor("#F7931E"),
        )
    val midR = outer - ring / 2f
    val oval = android.graphics.RectF(cx - midR, cy - midR, cx + midR, cy + midR)
    val arc =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = ring
        }
    for (i in 0 until 4) {
        arc.color = ringColors[i]
        c.drawArc(oval, i * 90f - 90f, 90f, false, arc)
    }
    paint.color = android.graphics.Color.parseColor("#E97B2F")
    c.drawCircle(cx, cy, discR, paint)
    paint.color = android.graphics.Color.parseColor("#231F20")
    val poleW = s * 0.18f
    val poleX = cx - s * 0.5f
    c.drawRect(poleX, cy - s * 0.85f, poleX + poleW, cy + s * 0.85f, paint)
    val flag =
        android.graphics.Path().apply {
            moveTo(poleX + poleW, cy - s * 0.85f)
            lineTo(cx + s * 0.85f, cy - s * 0.52f)
            lineTo(poleX + poleW, cy - s * 0.18f)
            close()
        }
    c.drawPath(flag, paint)
}

/** Glyph silhouettes plus white accents (keyhole, pin hole) for one POI type. */
private fun poiGlyph(
    type: String,
    cx: Float,
    cy: Float,
    s: Float,
): Pair<List<android.graphics.Path>, List<android.graphics.Path>> {
    val shapes = mutableListOf<android.graphics.Path>()
    val accents = mutableListOf<android.graphics.Path>()

    fun poly(vararg pts: Float): android.graphics.Path {
        val path = android.graphics.Path()
        path.moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) {
            path.lineTo(pts[i], pts[i + 1])
            i += 2
        }
        path.close()
        return path
    }

    fun rect(
        l: Float,
        t: Float,
        r: Float,
        b: Float,
    ) = poly(l, t, r, t, r, b, l, b)

    fun oval(
        x: Float,
        y: Float,
        r: Float,
    ): android.graphics.Path =
        android.graphics.Path().apply {
            addOval(android.graphics.RectF(x - r, y - r, x + r, y + r), android.graphics.Path.Direction.CW)
        }
    when (type) {
        ru.azimut.app.core.model.PoiTypes.WATER -> {
            // Teardrop: rounded bottom, narrow top.
            val d = android.graphics.Path()
            d.moveTo(cx, cy - s)
            d.cubicTo(cx + s * 0.95f, cy + s * 0.05f, cx + s * 0.62f, cy + s * 0.95f, cx, cy + s * 0.95f)
            d.cubicTo(cx - s * 0.62f, cy + s * 0.95f, cx - s * 0.95f, cy + s * 0.05f, cx, cy - s)
            d.close()
            shapes += d
        }
        ru.azimut.app.core.model.PoiTypes.SHELTER -> {
            shapes +=
                poly(
                    cx - s,
                    cy + s * 0.85f,
                    cx - s,
                    cy - s * 0.05f,
                    cx,
                    cy - s,
                    cx + s,
                    cy - s * 0.05f,
                    cx + s,
                    cy + s * 0.85f,
                )
            accents += rect(cx - s * 0.22f, cy + s * 0.2f, cx + s * 0.22f, cy + s * 0.85f)
        }
        ru.azimut.app.core.model.PoiTypes.CAMP -> {
            shapes +=
                poly(
                    cx - s,
                    cy + s * 0.8f,
                    cx,
                    cy - s,
                    cx + s,
                    cy + s * 0.8f,
                )
            accents +=
                poly(
                    cx - s * 0.22f,
                    cy + s * 0.8f,
                    cx,
                    cy + s * 0.05f,
                    cx + s * 0.22f,
                    cy + s * 0.8f,
                )
        }
        ru.azimut.app.core.model.PoiTypes.FOOD -> {
            // Cup with a saucer: reads as food/cafe at 24 dp far better than cutlery bars.
            shapes +=
                poly(
                    cx - s * 0.58f,
                    cy - s * 0.42f,
                    cx + s * 0.46f,
                    cy - s * 0.42f,
                    cx + s * 0.30f,
                    cy + s * 0.48f,
                    cx - s * 0.38f,
                    cy + s * 0.48f,
                )
            val ring =
                android.graphics.Path().apply {
                    fillType = android.graphics.Path.FillType.EVEN_ODD
                    addOval(android.graphics.RectF(cx + s * 0.30f, cy - s * 0.28f, cx + s * 0.86f, cy + s * 0.28f), android.graphics.Path.Direction.CW)
                    addOval(android.graphics.RectF(cx + s * 0.44f, cy - s * 0.14f, cx + s * 0.72f, cy + s * 0.14f), android.graphics.Path.Direction.CW)
                }
            shapes += ring
            shapes +=
                poly(
                    cx - s * 0.78f,
                    cy + s * 0.56f,
                    cx + s * 0.62f,
                    cy + s * 0.56f,
                    cx + s * 0.58f,
                    cy + s * 0.72f,
                    cx - s * 0.72f,
                    cy + s * 0.72f,
                )
        } ru.azimut.app.core.model.PoiTypes.SHOP -> {
            // Shopping bag: shops must not look like cafes.
            shapes += rect(cx - s * 0.62f, cy - s * 0.08f, cx + s * 0.62f, cy + s * 0.86f)
            val handle =
                android.graphics.Path().apply {
                    fillType = android.graphics.Path.FillType.EVEN_ODD
                    addOval(android.graphics.RectF(cx - s * 0.3f, cy - s * 0.66f, cx + s * 0.3f, cy + s * 0.06f), android.graphics.Path.Direction.CW)
                    addOval(android.graphics.RectF(cx - s * 0.17f, cy - s * 0.52f, cx + s * 0.17f, cy - s * 0.08f), android.graphics.Path.Direction.CW)
                }
            shapes += handle
            accents += rect(cx - s * 0.62f, cy - s * 0.08f, cx + s * 0.62f, cy + s * 0.06f)
        } ru.azimut.app.core.model.PoiTypes.FUEL -> {
            shapes +=
                poly(
                    cx - s * 0.72f,
                    cy - s,
                    cx + s * 0.18f,
                    cy - s,
                    cx + s * 0.18f,
                    cy + s,
                    cx - s * 0.72f,
                    cy + s,
                )
            shapes +=
                poly(
                    cx + s * 0.18f,
                    cy - s * 0.45f,
                    cx + s * 0.62f,
                    cy - s * 0.05f,
                    cx + s * 0.62f,
                    cy + s * 0.7f,
                    cx + s * 0.25f,
                    cy + s * 0.7f,
                    cx + s * 0.25f,
                    cy + s * 0.35f,
                )
            accents += rect(cx - s * 0.55f, cy - s * 0.75f, cx - s * 0.0f, cy - s * 0.3f)
        }
        ru.azimut.app.core.model.PoiTypes.MEDICAL -> {
            shapes +=
                poly(
                    cx - s * 0.3f,
                    cy - s,
                    cx + s * 0.3f,
                    cy - s,
                    cx + s * 0.3f,
                    cy - s * 0.3f,
                    cx + s,
                    cy - s * 0.3f,
                    cx + s,
                    cy + s * 0.3f,
                    cx + s * 0.3f,
                    cy + s * 0.3f,
                    cx + s * 0.3f,
                    cy + s,
                    cx - s * 0.3f,
                    cy + s,
                    cx - s * 0.3f,
                    cy + s * 0.3f,
                    cx - s,
                    cy + s * 0.3f,
                    cx - s,
                    cy - s * 0.3f,
                    cx - s * 0.3f,
                    cy - s * 0.3f,
                )
        }
        ru.azimut.app.core.model.PoiTypes.SIGHT -> {
            val d = android.graphics.Path()
            for (i in 0 until 10) {
                val a = Math.toRadians((i * 36 - 90).toDouble())
                val rad = if (i % 2 == 0) s else s * 0.44f
                val x = cx + (rad * kotlin.math.cos(a)).toFloat()
                val y = cy + (rad * kotlin.math.sin(a)).toFloat()
                if (i == 0) d.moveTo(x, y) else d.lineTo(x, y)
            }
            d.close()
            shapes += d
        }
        ru.azimut.app.core.model.PoiTypes.TRANSPORT -> {
            shapes +=
                poly(
                    cx - s,
                    cy - s * 0.55f,
                    cx + s,
                    cy - s * 0.55f,
                    cx + s,
                    cy + s * 0.55f,
                    cx - s,
                    cy + s * 0.55f,
                )
            shapes += oval(cx - s * 0.55f, cy + s * 0.75f, s * 0.24f)
            shapes += oval(cx + s * 0.55f, cy + s * 0.75f, s * 0.24f)
            accents += rect(cx - s * 0.7f, cy - s * 0.35f, cx - s * 0.1f, cy + s * 0.05f)
            accents += rect(cx + s * 0.1f, cy - s * 0.35f, cx + s * 0.7f, cy + s * 0.05f)
        }
        ru.azimut.app.core.model.PoiTypes.COMPETITION -> {
            shapes += rect(cx - s * 0.62f, cy - s, cx - s * 0.38f, cy + s)
            shapes +=
                poly(
                    cx - s * 0.38f,
                    cy - s,
                    cx + s * 0.95f,
                    cy - s * 0.55f,
                    cx - s * 0.38f,
                    cy - s * 0.05f,
                )
        }
        ru.azimut.app.core.model.PoiTypes.OWN -> {
            val d = android.graphics.Path()
            d.moveTo(cx, cy + s)
            d.cubicTo(cx - s * 0.95f, cy + s * 0.1f, cx - s * 0.9f, cy - s, cx, cy - s)
            d.cubicTo(cx + s * 0.9f, cy - s, cx + s * 0.95f, cy + s * 0.1f, cx, cy + s)
            d.close()
            shapes += d
            accents += oval(cx, cy - s * 0.32f, s * 0.3f)
        }
        else -> shapes += oval(cx, cy, s * 0.45f)
    }
    return shapes to accents
}

/**
 * Compass arrow for the current location: blue pointer with a thin white outline,
 * tip = north at iconRotate 0. Drawn in code — no per-density assets. MAP rotation
 * alignment keeps the world azimuth correct when the map itself is rotated (heading-up).
 */
internal fun locationArrowBitmap(): android.graphics.Bitmap {
    val size = 96
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val arrow = android.graphics.Path()
    arrow.moveTo(size / 2f, size * 0.12f)
    arrow.lineTo(size * 0.80f, size * 0.84f)
    arrow.lineTo(size / 2f, size * 0.66f)
    arrow.lineTo(size * 0.20f, size * 0.84f)
    arrow.close()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    // Thin white rim so the arrow stays visible on any base layer.
    paint.style = android.graphics.Paint.Style.STROKE
    paint.strokeWidth = 8f
    paint.strokeJoin = android.graphics.Paint.Join.ROUND
    paint.color = android.graphics.Color.WHITE
    canvas.drawPath(arrow, paint)
    paint.style = android.graphics.Paint.Style.FILL
    paint.color = android.graphics.Color.parseColor("#1565C0")
    canvas.drawPath(arrow, paint)
    return bmp
}

/** Grade percent -> color bucket 1..4 (flat, gentle, steep, very steep). */
internal fun gradeBucket(percent: Float): Int = gradeBucketOf(percent)

/** Vivid per-track colors for journal «eye» lines (cycled by track index). */
private val BG_TRACK_COLORS = BG_TRACK_HEX_COLORS

/**
 * Splits [points] wherever a gap starts, so each returned run is a continuous stretch.
 * Gaps are matched by their start point; a boundary missing from the list is ignored.
 */
internal fun splitAtGaps(
    points: List<GeoPoint>,
    gaps: List<Pair<GeoPoint, GeoPoint>>,
): List<List<GeoPoint>> {
    if (gaps.isEmpty() || points.size < 2) return listOf(points)
    val starts = gaps.map { it.first }.toHashSet()
    val runs = mutableListOf<List<GeoPoint>>()
    var from = 0
    for (i in 1 until points.size) {
        if (points[i - 1] in starts) {
            if (i - from >= 2) runs.add(points.subList(from, i))
            from = i
        }
    }
    if (points.size - from >= 2) runs.add(points.subList(from, points.size))
    return runs
}

/** Chains consecutive same-bucket segments into per-bucket line features. */
internal fun gradeFeatures(
    points: List<Pair<Double, Double>>,
    grades: List<Float>,
): List<Feature> {
    val tails = arrayOfNulls<Point>(4)
    val buckets = Array(4) { mutableListOf<Point>() }
    for (i in 1 until points.size) {
        // Negative grade = no height data for this segment: do not paint it as flat green.
        if (grades[i - 1] < 0f) continue
        val b = gradeBucket(grades[i - 1]) - 1
        val prev = Point.fromLngLat(points[i - 1].second, points[i - 1].first)
        val cur = Point.fromLngLat(points[i].second, points[i].first)
        if (tails[b] != prev) {
            if (tails[b] != null && buckets[b].isNotEmpty()) buckets[b].clear()
            buckets[b].add(prev)
        }
        buckets[b].add(cur)
        tails[b] = cur
    }
    return buckets
        .mapIndexed { index, pts ->
            if (pts.size >= 2) {
                Feature.fromGeometry(LineString.fromLngLats(pts)).apply {
                    addStringProperty("grade", (index + 1).toString())
                }
            } else {
                null
            }
        }.filterNotNull()
}

/** Same bucketing as [gradeFeatures], but one GeoJSON collection per grade bucket (4 sources). */
internal fun gradeBucketCollections(
    points: List<Pair<Double, Double>>,
    grades: List<Float>,
): List<FeatureCollection> {
    val tails = arrayOfNulls<Point>(4)
    val buckets = Array(4) { mutableListOf<Point>() }
    for (i in 1 until points.size) {
        if (grades[i - 1] < 0f) continue
        val b = gradeBucket(grades[i - 1]) - 1
        val prev = Point.fromLngLat(points[i - 1].second, points[i - 1].first)
        val cur = Point.fromLngLat(points[i].second, points[i].first)
        if (tails[b] != prev) {
            if (tails[b] != null && buckets[b].isNotEmpty()) buckets[b].clear()
            buckets[b].add(prev)
        }
        buckets[b].add(cur)
        tails[b] = cur
    }
    return buckets.map { pts ->
        if (pts.size >= 2) {
            FeatureCollection.fromFeatures(arrayOf(Feature.fromGeometry(LineString.fromLngLats(pts))))
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    }
}

private const val STYLE_SAT = "asset://map_style_sat.json"

/**
 * Offline regions cannot fetch asset:// style URLs, so any style used for an
 * offline download is dumped to a cache file and referenced via file://.
 */
private fun offlineStyleUrl(
    context: android.content.Context,
    style: MapStyle,
    satellite: Boolean,
    satelliteLayer: String = "",
): String? {
    if (style.localPath != null) return null // local .mbtiles: nothing to fetch
    val satStyle = satelliteStyle(satelliteLayer)
    val file =
        if (satellite) {
            File(context.cacheDir, "offline-style-sat-${satStyle.cacheLayer}.json")
        } else {
            File(context.cacheDir, "offline-style-${style.id}.json")
        }
    if (!file.exists()) {
        file.writeText(if (satellite) baseStyleJson(satStyle) else baseStyleJson(style))
    }
    return "file://${file.absolutePath}"
}

/** Satellite imagery selected in the layers sheet; Esri imagery is the fallback. */
private fun satelliteStyle(layer: String): MapStyle = MapStyles.satelliteByLayer(layer) ?: MapStyles.satelliteStyles.first()

/**
 * Raster shading must sit below every line layer, not just below the saved-tracks one: the
 * slope overlay used to land above the journal track and hid it completely.
 */
private fun addBelowLines(
    style: org.maplibre.android.maps.Style,
    layer: org.maplibre.android.style.layers.Layer,
) {
    val anchor =
        listOf("protected-line", "route-line", "track-line", "shown-line")
            .firstOrNull { style.getLayer(it) != null }
    if (anchor != null) style.addLayerBelow(layer, anchor) else style.addLayer(layer)
}

private fun styleKey(
    mapLayer: String,
    mapStyle: String,
    satelliteLayer: String,
    overlayEnabled: Boolean,
    overlayLayer: String,
    baseOpacity: Float,
    overlayOpacity: Float,
): String =
    listOf(
        mapLayer,
        mapStyle,
        satelliteLayer,
        overlayEnabled.toString(),
        overlayLayer,
        baseOpacity.toString(),
        overlayOpacity.toString(),
    ).joinToString("|")

private fun applyMapStyle(
    map: MapLibreMap,
    mapLayer: String,
    mapStyle: String,
    satelliteLayer: String = "",
    overlayEnabled: Boolean = false,
    overlayLayer: String = "",
    baseOpacity: Float = 1f,
    overlayOpacity: Float = 1f,
    onLoaded: () -> Unit,
) {
    val style = if (mapLayer == "satellite") satelliteStyle(satelliteLayer) else MapStyles.byId(mapStyle)
    val overlay =
        if (overlayEnabled && mapLayer == "base") {
            MapStyles.satelliteByLayer(overlayLayer)
                ?: MapStyles.overlayStyles.firstOrNull { it.cacheLayer == overlayLayer }
        } else {
            null
        }
    // Base opacity only makes sense while an overlay is drawn on top; otherwise the map
    // would just look faded (desktop does the same).
    val effectiveBaseOpacity = if (overlay != null) baseOpacity else 1f
    map.setStyle(
        Style.Builder().fromJson(
            baseStyleJson(style, effectiveBaseOpacity, overlay, overlayOpacity),
        ),
    ) { onLoaded() }
}

private fun baseStyleJson(
    style: MapStyle,
    baseOpacity: Float = 1f,
    overlay: MapStyle? = null,
    overlayOpacity: Float = 1f,
): String {
    fun sourceJson(s: MapStyle): String {
        val url = jsonEscape(s.tileUrl)
        val attribution = jsonEscape(s.attribution)
        return if (s.localPath != null) {
            """{"type":"raster","url":"mbtiles://${jsonEscape(s.localPath)}","tileSize":256}"""
        } else {
            """{"type":"raster","tiles":["$url"],"tileSize":256,"minzoom":0,"maxzoom":${s.androidMaxZoom},"attribution":"$attribution"}"""
        }
    }
    val baseId = jsonEscape(style.cacheLayer)
    val sources = StringBuilder("\"$baseId\":${sourceJson(style)}")
    val baseLayer =
        "{\"id\":\"background\",\"type\":\"background\",\"paint\":{\"background-color\":\"#1b2416\"}}" +
            ",{\"id\":\"$baseId\",\"type\":\"raster\",\"source\":\"$baseId\",\"minzoom\":0,\"maxzoom\":22," +
            "\"paint\":{\"raster-opacity\":${baseOpacity.coerceIn(0f, 1f)}}}"
    val layers = StringBuilder(baseLayer)
    if (overlay != null && overlay.cacheLayer != style.cacheLayer) {
        val overlayId = jsonEscape(overlay.cacheLayer)
        sources.append(",\"$overlayId\":${sourceJson(overlay)}")
        layers.append(
            ",{\"id\":\"$overlayId\",\"type\":\"raster\",\"source\":\"$overlayId\",\"minzoom\":0," +
                "\"maxzoom\":22,\"paint\":{\"raster-opacity\":${overlayOpacity.coerceIn(0f, 1f)}}}",
        )
    }
    return """{"version":8,"name":"Azimuth ${jsonEscape(style.id)}","glyphs":"asset://fonts/{fontstack}/{range}.pbf","sources":{$sources},"layers":[$layers]}"""
}

private fun jsonEscape(value: String): String =
    buildString {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

/**
 * Little map flag on a pole: a green flag (start) or a black-and-white checkered one (finish).
 * Drawn by hand because a symbol layer needs a raster icon.
 */
private fun planFlagBitmap(finish: Boolean): android.graphics.Bitmap {
    val size = 64
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
        }
    // Pole.
    paint.color = android.graphics.Color.parseColor("#1C1C1E")
    canvas.drawRect(size * 0.18f, size * 0.12f, size * 0.26f, size * 0.92f, paint)
    val left = size * 0.26f
    val right = size * 0.9f
    val top = size * 0.14f
    val bottom = size * 0.52f
    if (finish) {
        // Black-and-white checkered finish flag, as in racing: 4x3 cells, never red.
        val cols = 4
        val rows = 3
        val cellW = (right - left) / cols
        val cellH = (bottom - top) / rows
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                paint.color =
                    if ((row + col) % 2 == 0) {
                        android.graphics.Color.parseColor("#FFFFFF")
                    } else {
                        android.graphics.Color.parseColor("#1C1C1E")
                    }
                canvas.drawRect(
                    left + col * cellW,
                    top + row * cellH,
                    left + (col + 1) * cellW,
                    top + (row + 1) * cellH,
                    paint,
                )
            }
        }
    } else {
        // Green start flag: same shape as the finish one, colour is the difference.
        paint.color = android.graphics.Color.parseColor("#00C853")
        canvas.drawRect(left, top, right, bottom, paint)
        // A white chevron so the flag reads as "go" even on a green forest background.
        val chevron = android.graphics.Path()
        chevron.moveTo(left + (right - left) * 0.3f, (top + bottom) * 0.5f)
        chevron.lineTo(left + (right - left) * 0.55f, top + (bottom - top) * 0.25f)
        chevron.lineTo(left + (right - left) * 0.55f, top + (bottom - top) * 0.75f)
        chevron.close()
        paint.color = android.graphics.Color.WHITE
        canvas.drawPath(chevron, paint)
    }
    paint.style = android.graphics.Paint.Style.STROKE
    paint.strokeWidth = 2f
    paint.color = android.graphics.Color.parseColor("#1C1C1E")
    canvas.drawRect(left, top, right, bottom, paint)
    return bitmap
}
