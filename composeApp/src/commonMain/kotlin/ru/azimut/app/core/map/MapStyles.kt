package ru.azimut.app.core.map

data class MapStyle(
    val id: String,
    val titleRu: String,
    val titleEn: String,
    val tileUrl: String,
    val cacheLayer: String,
    val maxZoom: Int,
    val androidMaxZoom: Int,
    val attribution: String,
    val minTileBytes: Long,
    val bulkDownload: Boolean,
    val hasContours: Boolean = false,
    val underlayFromZoom: Int? = null,
    /** Absolute path of an imported .mbtiles file; such maps are offline and never downloaded. */
    val localPath: String? = null,
    /** Optional coverage: west, south, east, north (MBTiles bounds). */
    val bounds: List<Double>? = null,
    val minZoom: Int = 0,
) {
    fun title(lang: String): String = if (lang == "en") titleEn else titleRu
}

object MapStyles {
    const val DEFAULT_ID = "esri_street"

    /**
     * Satellite imagery that may be shown as a base layer or an overlay. All of them are
     * openly accessible without a key; the list is the single source of truth for the layers
     * sheet, the desktop tile fetcher and the Android style builder.
     */
    val satelliteStyles: List<MapStyle> =
        listOf(
            MapStyle(
                id = "satellite_hd",
                titleRu = "Спутник Esri (World Imagery)",
                titleEn = "Esri World Imagery",
                tileUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
                cacheLayer = "satellite_hd",
                maxZoom = 19,
                androidMaxZoom = 18,
                attribution = "Imagery © Esri, Maxar, Earthstar Geographics",
                minTileBytes = 2000,
                bulkDownload = true,
            ),
            MapStyle(
                id = "satellite_s2",
                titleRu = "Sentinel-2 cloudless 2024",
                titleEn = "Sentinel-2 cloudless 2024",
                tileUrl = "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2024_3857/default/g/{z}/{y}/{x}.jpg",
                cacheLayer = "satellite_s2",
                maxZoom = 14,
                androidMaxZoom = 13,
                attribution = "Sentinel-2 cloudless © EOX IT Services (CC BY-NC-SA 4.0)",
                minTileBytes = 900,
                bulkDownload = true,
            ),
            MapStyle(
                id = "satellite_s2_2023",
                titleRu = "Sentinel-2 cloudless 2023",
                titleEn = "Sentinel-2 cloudless 2023",
                tileUrl = "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2023_3857/default/g/{z}/{y}/{x}.jpg",
                cacheLayer = "satellite_s2_2023",
                maxZoom = 14,
                androidMaxZoom = 13,
                attribution = "Sentinel-2 cloudless © EOX IT Services (CC BY-NC-SA 4.0)",
                minTileBytes = 900,
                bulkDownload = true,
            ),
        )

    val satelliteOptions: List<Pair<String, Pair<String, String>>> =
        satelliteStyles.map { it.cacheLayer to (it.titleRu to it.titleEn) }

    /** Satellite imagery definition for a cache-layer id; legacy ids fall back to Esri imagery. */
    fun satelliteByLayer(layer: String?): MapStyle? {
        if (layer == null) return null
        satelliteStyles.firstOrNull { it.cacheLayer == layer }?.let { return it }
        // "satellite_esri" and "satellite_google" are ids saved by older builds.
        if (layer == "satellite_esri" || layer == "satellite_google") return satelliteStyles.first()
        return null
    }

    /**
     * Transparent overlays drawn on top of any base map. Both are openly licensed and need no
     * key; bulk download stays off (their fair-use policies, unlike Esri/Sentinel imagery).
     */
    val overlayStyles: List<MapStyle> =
        listOf(
            MapStyle(
                id = "seamarks",
                titleRu = "Морские знаки (OpenSeaMap)",
                titleEn = "Sea marks (OpenSeaMap)",
                tileUrl = "https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png",
                cacheLayer = "seamarks",
                maxZoom = 18,
                androidMaxZoom = 18,
                attribution = "© OpenSeaMap contributors (CC BY-SA)",
                minTileBytes = 100,
                bulkDownload = false,
            ),
        )

    val all: List<MapStyle> get() = builtIn + UserXyz.asStyles() + UserMaps.styles

    private val builtIn =
        listOf(
            MapStyle(
                id = "esri_street",
                titleRu = "Esri Street",
                titleEn = "Esri Street",
                tileUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}",
                cacheLayer = "street",
                maxZoom = 18,
                androidMaxZoom = 16,
                attribution = "Map © Esri, HERE, Garmin, OSM contributors",
                minTileBytes = 2800,
                bulkDownload = true,
                underlayFromZoom = 16,
            ),
            MapStyle(
                id = "esri_topo",
                titleRu = "Esri Topo",
                titleEn = "Esri Topo",
                tileUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}",
                cacheLayer = "base_esri_topo",
                maxZoom = 18,
                androidMaxZoom = 16,
                attribution = "Map © Esri, HERE, Garmin, USGS, NGA",
                minTileBytes = 2800,
                bulkDownload = true,
                hasContours = true,
                underlayFromZoom = 16,
            ),
            MapStyle(
                id = "osm",
                titleRu = "OSM стандарт",
                titleEn = "OSM Standard",
                tileUrl = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
                cacheLayer = "base_osm",
                maxZoom = 19,
                androidMaxZoom = 19,
                attribution = "© OpenStreetMap contributors",
                minTileBytes = 300,
                bulkDownload = false,
            ),
            MapStyle(
                id = "osm_hot",
                titleRu = "OSM Humanitarian",
                titleEn = "OSM Humanitarian",
                tileUrl = "https://a.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png",
                cacheLayer = "base_osm_hot",
                maxZoom = 19,
                androidMaxZoom = 19,
                attribution = "© OpenStreetMap contributors, HOT",
                minTileBytes = 300,
                bulkDownload = false,
            ),
            MapStyle(
                id = "cyclosm",
                titleRu = "CyclOSM",
                titleEn = "CyclOSM",
                tileUrl = "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
                cacheLayer = "base_cyclosm",
                maxZoom = 19,
                androidMaxZoom = 19,
                attribution = "© OpenStreetMap contributors, CyclOSM",
                minTileBytes = 300,
                bulkDownload = true,
            ),
            MapStyle(
                id = "opentopomap",
                titleRu = "OpenTopoMap",
                titleEn = "OpenTopoMap",
                tileUrl = "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
                cacheLayer = "base_opentopomap",
                maxZoom = 17,
                androidMaxZoom = 17,
                attribution = "© OpenStreetMap contributors, SRTM | © OpenTopoMap (CC-BY-SA)",
                minTileBytes = 500,
                bulkDownload = true,
                hasContours = true,
            ),
            // Dark base map for night use. CARTO allows non-commercial use with attribution;
            // bulk download is off because their fair-use policy forbids mass scraping.
            MapStyle(
                id = "osm_dark",
                titleRu = "Ночная (CARTO)",
                titleEn = "Dark (CARTO)",
                tileUrl = "https://a.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png",
                cacheLayer = "base_osm_dark",
                maxZoom = 19,
                androidMaxZoom = 19,
                attribution = "© OpenStreetMap contributors, © CARTO",
                minTileBytes = 300,
                bulkDownload = false,
            ),
        )

    fun byId(id: String?): MapStyle =
        all.firstOrNull { it.id == id }
            ?: UserXyz.asStyles().firstOrNull { it.id == id }
            ?: all.first()

    fun byCacheLayer(layer: String): MapStyle? =
        all.firstOrNull { it.cacheLayer == layer }
            ?: UserXyz.asStyles().firstOrNull { it.cacheLayer == layer }

    fun title(
        style: MapStyle,
        lang: String,
    ): String = style.title(lang)

    fun url(
        style: MapStyle,
        z: Int,
        x: Int,
        y: Int,
    ): String =
        style.tileUrl
            .replace("{z}", z.toString())
            .replace("{x}", x.toString())
            .replace("{y}", y.toString())
}
