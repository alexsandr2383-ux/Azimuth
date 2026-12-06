package ru.azimut.app.core.photo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.azimut.app.core.platform.PlatformHttp

/**
 * Photos of a place from Wikimedia Commons: free licences (CC-BY/CC-BY-SA/CC0/public domain),
 * no API key. Attribution (author + licence) is kept so it can be stored with the point.
 */
data class CommonsPhoto(
    val title: String,
    val descriptionUrl: String,
    /** 1024-px thumbnail; the original can be tens of megabytes. */
    val imageUrl: String,
    val author: String,
    val license: String,
)

object WikimediaPhotos {
    private const val API = "https://commons.wikimedia.org/w/api.php"
    private const val UA = "Azimut/0.9.3 (personal offline navigation app; alexsandr23.83@mail.ru)"

    /** Photos within [radiusMeters] of a point, most relevant first. */
    suspend fun findNearby(
        lat: Double,
        lon: Double,
        radiusMeters: Int = 200,
        limit: Int = 8,
    ): List<CommonsPhoto> {
        val url =
            "$API?action=query&format=json&formatversion=2" +
                "&generator=geosearch&ggscoord=$lat%7C$lon&ggsradius=$radiusMeters" +
                "&ggslimit=$limit&ggsnamespace=6" +
                "&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=1024"
        // Commons answers 5xx or times out under load now and then: one "no photos" answer
        // used to be final, so a momentary hiccup looked like "nothing here".
        // Three attempts with a growing pause; a 4xx (other than 429) is a real answer.
        for (attempt in 0 until 3) {
            if (attempt > 0) kotlinx.coroutines.delay(700L * attempt)
            val resp = PlatformHttp.request("GET", url, mapOf("User-Agent" to UA, "Accept" to "application/json"))
            if (resp != null && resp.status in 200..299) {
                return parse(resp.body.toString(Charsets.UTF_8))
            }
            if (resp != null && resp.status in 400..499 && resp.status != 429) return emptyList()
        }
        return emptyList()
    }

    /** Image bytes by [CommonsPhoto.imageUrl]; null on any failure. */
    suspend fun downloadImage(photo: CommonsPhoto): ByteArray? {
        val resp = PlatformHttp.request("GET", photo.imageUrl, mapOf("User-Agent" to UA))
        if (resp == null || resp.status !in 200..299) return null
        return resp.body.takeIf { it.size > 1024 }
    }

    /** Parses the Commons `generator=geosearch` answer; broken pages are skipped, never thrown. */
    internal fun parse(body: String): List<CommonsPhoto> {
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
        val rootObj = root.asObject() ?: return emptyList()
        val queryObj = rootObj.child("query")?.asObject() ?: return emptyList()
        val pages = queryObj.array("pages") ?: return emptyList()
        val out = mutableListOf<CommonsPhoto>()
        for (page in pages) {
            val obj = page.asObject() ?: continue
            val infoList = obj.array("imageinfo") ?: continue
            val firstInfo = infoList.firstOrNull() ?: continue
            val info = firstInfo.asObject() ?: continue
            val url = info.text("thumburl") ?: info.text("url") ?: continue
            val meta = info.child("extmetadata")?.asObject()
            val artistValue =
                meta
                    ?.child("Artist")
                    ?.asObject()
                    ?.text("value")
                    .orEmpty()
            val licenseValue =
                meta
                    ?.child("LicenseShortName")
                    ?.asObject()
                    ?.text("value")
                    .orEmpty()
            val stripped = artistValue.replace(Regex("<[^>]+>"), "")
            val title = obj.text("title").orEmpty().removePrefix("File:")
            out +=
                CommonsPhoto(
                    title = title,
                    descriptionUrl = info.text("descriptionurl").orEmpty(),
                    imageUrl = url,
                    author = stripped.trim(),
                    license = licenseValue.trim(),
                )
        }
        return out
    }

    private fun kotlinx.serialization.json.JsonElement.asObject(): JsonObject? = runCatching { jsonObject }.getOrNull()

    private fun JsonObject.child(name: String): kotlinx.serialization.json.JsonElement? = this[name]

    private fun JsonObject.text(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.array(name: String): JsonArray? = runCatching { this[name]?.jsonArray }.getOrNull()
}
