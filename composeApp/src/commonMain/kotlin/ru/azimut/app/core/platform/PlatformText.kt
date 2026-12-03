package ru.azimut.app.core.platform

/**
 * Legacy single-byte encodings used by older exports. OziExplorer `.wpt` files, for
 * instance, are written in windows-1251 while the header claims nothing at all, so a
 * UTF-8 read turns Russian names into mojibake.
 */
expect object PlatformText {
    fun decodeCp1251(bytes: ByteArray): String
}
