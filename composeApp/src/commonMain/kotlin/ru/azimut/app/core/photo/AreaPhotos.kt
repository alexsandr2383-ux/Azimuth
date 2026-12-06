package ru.azimut.app.core.photo

import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.azimut.app.core.platform.PlatformFiles
import kotlin.time.Clock

/**
 * "Photos of this area": scans a coarse grid around a point, asks Wikimedia Commons for pictures
 * near each grid node and downloads them into NavData/photos/. The caller turns every result into
 * a map point, so the area gets a photo layer without downloading anything by hand.
 */
object AreaPhotos {
    data class Found(
        val lat: Double,
        val lon: Double,
        val title: String,
        val fileName: String,
        val credit: String,
    )

    private const val PHOTOS_DIR = "photos"

    /** One photo per Commons title; [limit] caps the number of downloaded images. */
    suspend fun fetchAround(
        lat: Double,
        lon: Double,
        radiusMeters: Int = 3_000,
        limit: Int = 30,
        onProgress: (downloaded: Int, found: Int) -> Unit = { _, _ -> },
    ): List<Found> {
        val nodes = grid(lat, lon, radiusMeters)
        val seen = HashSet<String>()
        val out = ArrayList<Found>(limit)
        for (node in nodes) {
            if (out.size >= limit) break
            val photos =
                withContext(Dispatchers.Default) {
                    runCatching { WikimediaPhotos.findNearby(node.first, node.second, radiusMeters / 2, 8) }
                        .getOrDefault(emptyList())
                }
            for (photo in photos) {
                if (out.size >= limit) break
                val title = photo.title.removePrefix("File:")
                if (!seen.add(title)) continue
                val bytes =
                    withContext(Dispatchers.Default) {
                        runCatching { WikimediaPhotos.downloadImage(photo) }.getOrNull()
                    } ?: continue
                val fileName = "commons-area-${Clock.System.now().toEpochMilliseconds()}-${out.size}.jpg"
                val written =
                    runCatching {
                        PlatformFiles.ensureDirs()
                        PlatformFiles.writeBytes("$PHOTOS_DIR/$fileName", bytes)
                        true
                    }.getOrDefault(false)
                if (!written) continue
                out +=
                    Found(
                        lat = node.first,
                        lon = node.second,
                        title = title,
                        fileName = fileName,
                        credit =
                            buildString {
                                append(title)
                                if (photo.author.isNotBlank()) append(" · ").append(photo.author)
                                if (photo.license.isNotBlank()) append(" · ").append(photo.license)
                                append(" · Wikimedia Commons")
                            },
                    )
                onProgress(out.size, out.size)
            }
        }
        return out
    }

    /** 3×3 grid of query points covering the requested radius. */
    private fun grid(
        lat: Double,
        lon: Double,
        radiusMeters: Int,
    ): List<Pair<Double, Double>> {
        val stepMeters = radiusMeters * 0.7
        val dLat = stepMeters / 111_320.0
        val dLon = stepMeters / (111_320.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.2))
        val out = ArrayList<Pair<Double, Double>>(9)
        for (row in -1..1) {
            for (col in -1..1) {
                out += (lat + row * dLat) to (lon + col * dLon)
            }
        }
        return out
    }
}
