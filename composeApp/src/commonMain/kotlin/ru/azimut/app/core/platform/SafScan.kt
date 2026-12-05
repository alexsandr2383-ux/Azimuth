package ru.azimut.app.core.platform

/**
 * Pure rules of the Android SAF folder scan. The DocumentsContract walk itself needs a real
 * provider, but everything that decides "descend / skip / import" is testable on the JVM — and
 * this is exactly the logic that used to fail silently.
 */
object SafScanPolicy {
    /** Deep enough for Download/…/GPX collections, shallow enough to stay fast. */
    const val MAX_DEPTH = 8

    /** Hard cap: a phone-wide scan should never produce thousands of candidates. */
    const val MAX_FILES = 500

    /** App-private trees are huge and already covered by the trusted NavData scan. */
    val SKIP_DIRECTORIES = setOf("Android", "data", "obb")

    /** Lower-case extension without the dot, or "" when there is none. */
    fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun isImportable(
        name: String,
        extensions: Set<String>,
    ): Boolean = extensionOf(name) in extensions

    /** Whether a directory entry with this name may be walked into at [depth]. */
    fun shouldDescend(
        name: String,
        depth: Int,
        collected: Int,
    ): Boolean =
        depth < MAX_DEPTH &&
            collected < MAX_FILES &&
            name !in SKIP_DIRECTORIES
}

/**
 * Last-resort name for a content URI when the provider does not answer DISPLAY_NAME:
 * `content://…/document/primary%3ADownload%2Ftrack.gpx` → `track.gpx`.
 */
fun contentUriFileName(path: String): String {
    val tail = path.substringAfterLast('/')
    val decoded = percentDecode(tail)
    return decoded.substringAfterLast('/').substringAfterLast('\\')
}

/** Minimal %XX decoder: the SAF URI tail is UTF-8 percent-encoded. */
internal fun percentDecode(value: String): String {
    if ('%' !in value) return value
    val bytes = mutableListOf<Byte>()
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '%' && i + 2 < value.length) {
            val code = value.substring(i + 1, i + 3).toIntOrNull(16)
            if (code != null) {
                bytes += code.toByte()
                i += 3
                continue
            }
        }
        bytes += c.code.toByte()
        i++
    }
    return bytes.toByteArray().decodeToString()
}
