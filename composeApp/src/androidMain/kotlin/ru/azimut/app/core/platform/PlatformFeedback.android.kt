package ru.azimut.app.core.platform

import android.media.AudioManager
import android.media.ToneGenerator

actual object PlatformFeedback {
    private val tone by lazy { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }

    actual fun beepStart() {
        runCatching { tone.startTone(ToneGenerator.TONE_PROP_ACK, 80) }
    }

    actual fun beepEnd() {
        runCatching { tone.startTone(ToneGenerator.TONE_PROP_NACK, 80) }
    }
}
