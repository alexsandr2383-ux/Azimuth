package ru.azimut.app.core.platform

actual object PlatformSpeech {
    actual val available: Boolean = false

    actual fun start(
        language: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        // Desktop has no speech stack; the caller shows a text prompt instead.
        onError("Голос доступен только на Android.")
    }

    actual fun stop() = Unit

    actual fun cancel() = Unit
}
