package ru.azimut.app.core.platform

import ru.azimut.app.AppInfo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

actual object PlatformHttp {
    actual suspend fun getText(url: String): String? {
        val resp = request("GET", url) ?: return null
        if (resp.status !in 200..299) return null
        return resp.body.toString(Charsets.UTF_8)
    }

    actual suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        rangeFrom: Long,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        maxBytes: Long,
    ): HttpResp? =
        withContext(Dispatchers.IO) {
            runCatching {
                val connection =
                    (URL(url).openConnection() as HttpURLConnection).apply {
                        requestMethod = method
                        connectTimeout = connectTimeoutMs
                        readTimeout = readTimeoutMs
                        setRequestProperty("User-Agent", AZIMUT_USER_AGENT)
                        if (rangeFrom > 0) setRequestProperty("Range", "bytes=$rangeFrom-")
                        headers.forEach { (name, value) -> setRequestProperty(name, value) }
                        if (body != null) {
                            doOutput = true
                            setRequestProperty("Content-Length", body.size.toString())
                            body.inputStream().use { input -> outputStream.use { input.copyTo(it) } }
                        }
                    }
                try {
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val out = ByteArrayOutputStream()
                    var truncated = false
                    if (stream != null) {
                        stream.use { input ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                if (maxBytes > 0 && total + read > maxBytes) {
                                    truncated = true
                                    break
                                }
                                out.write(buffer, 0, read)
                                total += read
                            }
                        }
                    }
                    val headerNames = connection.headerFields ?: emptyMap()
                    val flat =
                        headerNames.entries
                            .filter { it.key != null }
                            .associate { it.key.lowercase() to (it.value.firstOrNull() ?: "") }
                    HttpResp(status, flat, out.toByteArray(), truncated)
                } finally {
                    connection.disconnect()
                }
            }.onFailure {
                // Silent nulls look like "no network" in callers; keep the real cause visible.
                android.util.Log.w("AzimuthHttp", "request $method $url failed", it)
            }.getOrNull()
        }

    actual suspend fun downloadToFile(
        url: String,
        headers: Map<String, String>,
        targetPath: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): HttpFileResp? =
        withContext(Dispatchers.IO) {
            runCatching {
                val connection =
                    (URL(url).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = connectTimeoutMs
                        readTimeout = readTimeoutMs
                        setRequestProperty("User-Agent", AZIMUT_USER_AGENT)
                        headers.forEach { (name, value) -> setRequestProperty(name, value) }
                    }
                try {
                    val status = connection.responseCode
                    var written = 0L
                    if (status in 200..299) {
                        val target = java.io.File(targetPath)
                        target.parentFile?.mkdirs()
                        connection.inputStream.use { input ->
                            target.outputStream().use { output ->
                                val buffer = ByteArray(256 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    output.write(buffer, 0, read)
                                    written += read
                                }
                            }
                        }
                    } else {
                        connection.errorStream?.close()
                    }
                    HttpFileResp(status, written)
                } finally {
                    connection.disconnect()
                }
            }.onFailure {
                android.util.Log.w("AzimuthHttp", "download $url failed", it)
            }.getOrNull()
        }

    actual suspend fun uploadFile(
        method: String,
        url: String,
        headers: Map<String, String>,
        sourcePath: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): HttpFileResp? =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = java.io.File(sourcePath)
                val connection =
                    (URL(url).openConnection() as HttpURLConnection).apply {
                        requestMethod = method
                        connectTimeout = connectTimeoutMs
                        readTimeout = readTimeoutMs
                        setRequestProperty("User-Agent", AZIMUT_USER_AGENT)
                        headers.forEach { (name, value) -> setRequestProperty(name, value) }
                        setRequestProperty("Content-Length", source.length().toString())
                        doOutput = true
                    }
                try {
                    source.inputStream().use { input -> connection.outputStream.use { input.copyTo(it) } }
                    val status = connection.responseCode
                    connection.errorStream?.close()
                    HttpFileResp(status, source.length())
                } finally {
                    connection.disconnect()
                }
            }.onFailure {
                android.util.Log.w("AzimuthHttp", "upload $url failed", it)
            }.getOrNull()
        }
}

/** Some public mirrors reject generic "offline navigation" user agents with 403. */
internal val AZIMUT_USER_AGENT = "Azimuth/" + AppInfo.VERSION + " (alexsandr23.83@mail.ru)"
