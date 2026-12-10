package ru.azimut.app.core.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.azimut.app.AppInfo
import ru.azimut.app.core.platform.PlatformHttp
import ru.azimut.app.core.platform.PlatformInfo

@Serializable
private data class GitHubAsset(
    val name: String = "",
    val browser_download_url: String = "",
)

@Serializable
private data class GitHubRelease(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val html_url: String = "",
    val assets: List<GitHubAsset> = emptyList(),
)

sealed interface UpdateResult {
    data class Available(
        val version: String,
        val releaseUrl: String,
        val downloadUrl: String,
        val notes: String,
    ) : UpdateResult

    data object Latest : UpdateResult

    data class Failed(
        val reason: String,
    ) : UpdateResult
}

/** Checks the public GitHub Releases API; no analytics and no upload of local data. */
object UpdateChecker {
    private const val API = "https://api.github.com/repos/alexsandr2383-ux/Azimuth/releases/latest"
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(current: String = AppInfo.VERSION): UpdateResult {
        val response =
            runCatching {
                PlatformHttp.request(
                    method = "GET",
                    url = API,
                    headers =
                        mapOf(
                            "Accept" to "application/vnd.github+json",
                            "User-Agent" to "Azimuth/${AppInfo.VERSION}",
                        ),
                )
            }.getOrNull() ?: return UpdateResult.Failed("network")
        if (response.status !in 200..299) return UpdateResult.Failed("http ${response.status}")
        val release =
            runCatching {
                json.decodeFromString<GitHubRelease>(response.body.toString(Charsets.UTF_8))
            }.getOrNull() ?: return UpdateResult.Failed("bad json")
        val latest = release.tag_name.removePrefix("v").trim()
        if (latest.isBlank() || !isNewer(latest, current)) return UpdateResult.Latest
        val android = !PlatformInfo.isDesktop
        val asset =
            release.assets.firstOrNull { asset ->
                if (android) {
                    asset.name.endsWith(".apk", ignoreCase = true)
                } else {
                    asset.name.endsWith(".exe", ignoreCase = true) ||
                        asset.name.endsWith(".msi", ignoreCase = true) ||
                        asset.name.endsWith("-windows-portable.zip", ignoreCase = true)
                }
            }
        return UpdateResult.Available(
            version = latest,
            releaseUrl = release.html_url,
            downloadUrl = asset?.browser_download_url ?: release.html_url,
            notes = release.body,
        )
    }

    /** Numeric dotted comparison; enough for tags like v0.10.2. */
    internal fun isNewer(
        latest: String,
        current: String,
    ): Boolean {
        val a = latest.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val b = current.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
