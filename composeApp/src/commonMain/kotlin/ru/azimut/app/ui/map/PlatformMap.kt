package ru.azimut.app.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.core.model.Waypoint
import ru.azimut.app.core.routing.RouteSection

@Composable
expect fun PlatformMap(
    modifier: Modifier,
    currentLocation: GeoPoint?,
    trackPoints: List<TrackPoint>,
    waypoints: List<Waypoint>,
    routePoints: List<GeoPoint>,
    routeSections: List<RouteSection>,
    /** Start, via points and finish of the route being planned. */
    routeStops: List<GeoPoint> = emptyList(),
    /** Fuel-ramp markers on the planned route: reserve crossing and dry-tank point. */
    fuelReserve: GeoPoint? = null,
    fuelEmpty: GeoPoint? = null,
    mapLayer: String,
    mapStyle: String,
    baseOpacity: Float = 1f,
    overlayEnabled: Boolean = false,
    overlayLayer: String = "satellite_hd",
    overlayOpacity: Float = 0.6f,
    /** Cache-only mode: never fetch display tiles from the network, show cached ones only. */
    cacheOnly: Boolean = false,
    /** Track opened from the journal: drawn grade-colored (like the elevation chart) when grades exist. */
    shownTrackPoints: List<GeoPoint> = emptyList(),
    /** Start/end pairs of recording gaps in [shownTrackPoints] (pause, lost GPS, restart). */
    shownTrackGaps: List<Pair<GeoPoint, GeoPoint>> = emptyList(),
    shownTrackGrades: List<Float>? = null,
    showPois: Boolean = true,
    showPeaks: Boolean = true,
    peaksMinZoom: Float = 11.4f,
    peaksRefreshKey: Int = 0,
    /** Map rotation in degrees from true north (0 = north up). */
    mapBearing: Float = 0f,
    /** Re-applies [mapBearing] even when it did not change (snap back after manual rotation). */
    orientationResetKey: Int = 0,
    /** Actual camera bearing after a user gesture; null/ignored on platforms without rotation. */
    onCameraBearingChange: (Float) -> Unit = {},
    /** Camera to restore at map creation (last saved viewport); null = platform default. */
    initialCamera: MapCamera? = null,
    /** Reports the viewport centre and zoom after each camera move. */
    onViewportChange: (lat: Double, lon: Double, zoom: Double) -> Unit = { _, _, _ -> },
    /** Increment to ease the camera back to the current location. */
    recenterKey: Int = 0,
    /** Increment to download the visible area for offline use (mobile; desktop has its own button). */
    areaDownloadKey: Int = 0,
    /** Visible-area offline download progress; complete/error terminate a run. */
    onAreaDownloadProgress: (downloaded: Long, total: Long, complete: Boolean, error: Boolean) -> Unit = { _, _, _, _ -> },
    /** Keep the current location centred (heading-up modes). */
    followLocation: Boolean = false,
    /** Desktop: route name and line to offer a "maps along the route" download for. */
    downloadCorridor: Pair<String, List<GeoPoint>>? = null,
    /**
     * Saved tracks drawn as thin background lines (journal eye toggle).
     * Each track is split at its recording gaps, so a pause is not bridged by a solid line.
     */
    backgroundTracks: List<List<List<GeoPoint>>> = emptyList(),
    /** Colour per background track (hex, aligned with [backgroundTracks]); empty = default palette. */
    backgroundTrackColors: List<String> = emptyList(),
    /** Hillshade/slope raster opacity, 0..1. */
    demOpacity: Float = 0.55f,
    /** Protected-areas (OOPT) opacity, 0..1. */
    zoneOpacity: Float = 0.4f,
    /** Planned route markers: start flag, finish flag and via dots. */
    planFrom: GeoPoint? = null,
    planTo: GeoPoint? = null,
    planVia: List<GeoPoint> = emptyList(),
    /** Protected area (OOPT) polygons drawn as translucent fill + outline. */
    protectedAreas: List<ru.azimut.app.core.protected.ProtectedPolygon> = emptyList(),
    /** Per-segment track grade in percent (same count as trackPoints-1); null = plain color. */
    trackGrades: List<Float>? = null,
    /** Sunset azimuth at the current position (terrain-corrected when DEM allows); null = hide. */
    sunsetAzimuthDeg: Double? = null,
    /** Jump the camera to an arbitrary point; [gotoKey] increments per request. */
    gotoTarget: GeoPoint? = null,
    gotoKey: Int = 0,
    /**
     * Frame these points (a track opened from the journal); [fitKey] increments per request.
     * South-west and north-east corners of the box to show.
     */
    fitBounds: Pair<GeoPoint, GeoPoint>? = null,
    fitKey: Int = 0,
    /** Pre-rendered hillshade tiles from the DEM (settings.hillshade). */
    hillshadeTiles: List<ru.azimut.app.core.dem.HillshadeTile> = emptyList(),
    /** Pre-rendered steepness tiles (settings.slopeOverlay), painted above the hillshade. */
    slopeTiles: List<ru.azimut.app.core.dem.HillshadeTile> = emptyList(),
    /** Phone compass heading in degrees true - rotates the location arrow; null = unknown. */
    headingDegrees: Float? = null,
    /** Mobile: "maps along the route" download - key increments per request, bounds are SW/NE corners. */
    corridorKey: Int = 0,
    corridorBounds: Pair<GeoPoint, GeoPoint>? = null,
    corridorMaxZoom: Int = 15,
    onCorridorProgress: (downloaded: Long, total: Long, complete: Boolean, error: Boolean) -> Unit = { _, _, _, _ -> },
    onDownloadCorridorDone: () -> Unit = {},
    onWaypointTap: (Waypoint) -> Unit = {},
    onTap: (GeoPoint) -> Unit,
    onSecondaryTap: (GeoPoint, Offset) -> Unit,
)

/** A map viewport: centre point and zoom level. */
data class MapCamera(
    val lat: Double,
    val lon: Double,
    val zoom: Double,
)

private val TAG_LIKE = Regex("^[a-z_]+[:=][a-z0-9_]+$")

/**
 * Label for a point on the map, or null when its name is not worth drawing: imported POIs often
 * carry the raw OSM tag ("natural=spring") or a synthetic "node/123" name instead of a place name.
 */
fun poiLabelText(
    name: String,
    maxChars: Int = 28,
): String? {
    val text = name.trim()
    if (text.length < 2) return null
    if ('=' in text || TAG_LIKE.matches(text)) return null
    if (text.startsWith("node/") || text.startsWith("way/")) return null
    // Imported POIs often carry a website as their name; a URL is not a label.
    if (text.startsWith("http://") || text.startsWith("https://") || text.startsWith("www.")) return null
    return if (text.length > maxChars) text.take(maxChars - 1).trimEnd() + "…" else text
}
