package ru.azimut.app.core.platform

import java.nio.charset.Charset

actual object PlatformText {
    actual fun decodeCp1251(bytes: ByteArray): String =
        String(bytes, Charset.forName("windows-1251"))
}
