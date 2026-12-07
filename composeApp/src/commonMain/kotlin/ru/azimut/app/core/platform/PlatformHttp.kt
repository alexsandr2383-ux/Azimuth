package ru.azimut.app.core.platform

/** Minimal GET client for optional online data (weather). Returns null on any failure. */
expect object PlatformHttp {
    suspend fun getText(url: String): String?

    /**
     * Arbitrary HTTP request (GET/PUT/PROPFIND/MKCOL/DELETE...) for user-initiated
     * downloads and WebDAV sync. Header names in the result are lower-case.
     *
     * Timeouts are configurable: public mirror racing needs a short read timeout, while big
     * downloads need a long one.
     */
    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        rangeFrom: Long = 0L,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 30_000,
        /** Stop reading after this many bytes; 0 = unlimited. [HttpResp.truncated] is then true. */
        maxBytes: Long = 0L,
    ): HttpResp?

    /** Streams a GET body straight to [targetPath]; no ByteArray of the whole file is built. */
    suspend fun downloadToFile(
        url: String,
        headers: Map<String, String> = emptyMap(),
        targetPath: String,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 120_000,
    ): HttpFileResp?

    /** Streams [sourcePath] as the request body (PUT); no ByteArray of the whole file is built. */
    suspend fun uploadFile(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        sourcePath: String,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 120_000,
    ): HttpFileResp?
}

data class HttpFileResp(
    val status: Int,
    val bytes: Long,
)

data class HttpResp(
    val status: Int,
    val headers: Map<String, String>,
    val body: ByteArray,
    /** The body was longer than `maxBytes`; [body] holds only the prefix. */
    val truncated: Boolean = false,
)
