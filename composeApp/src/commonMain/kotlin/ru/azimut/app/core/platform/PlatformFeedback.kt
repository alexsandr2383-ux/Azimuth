package ru.azimut.app.core.platform

/** Short audio feedback for push-to-talk: a start beep and a result beep. */
expect object PlatformFeedback {
    fun beepStart()

    fun beepEnd()
}
