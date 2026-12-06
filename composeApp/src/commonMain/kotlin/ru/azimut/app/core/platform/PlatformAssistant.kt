package ru.azimut.app.core.platform

/** Delegates a question to an AI assistant already installed on the device. */
expect object PlatformAssistant {
    /** True when some assistant/app can receive a shared question. */
    val available: Boolean

    /** Opens an assistant (or a share chooser) with [question]; returns false when none exists. */
    fun ask(question: String): Boolean
}
