package ru.azimut.app.core.platform

/**
 * One-shot speech recognition for voice commands. Offline when the system has the language pack
 * (Android `SpeechRecognizer` with `EXTRA_PREFER_OFFLINE`); the app never records audio itself.
 */
expect object PlatformSpeech {
    /** True when speech recognition is available on this platform. */
    val available: Boolean

    /**
     * Starts a recognition session. [onResult] gets the best final phrase; [onError] a short
     * user-facing reason. Exactly one of them fires.
     */
    fun start(
        language: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    )

    /** Ends the current session early (push-to-talk release): the final phrase is delivered. */
    fun stop()

    /** Aborts the session without a result (screen left): no callback fires afterwards. */
    fun cancel()
}
