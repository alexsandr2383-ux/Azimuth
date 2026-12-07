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
}

data class HttpResp(
    val status: Int,
    val headers: Map<String, String>,
    val body: ByteArray,
    /** The body was longer than `maxBytes`; [body] holds only the prefix. */
    val truncated: Boolean = false,
)
