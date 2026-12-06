package ru.azimut.app.core.platform

actual object PlatformAssistant {
    actual val available: Boolean = false

    actual fun ask(question: String): Boolean = false
}
