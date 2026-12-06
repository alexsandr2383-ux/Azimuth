package ru.azimut.app.core.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Short assistant-style chimes generated in code (no audio assets, works offline):
 * a rising two-tone "ding" when listening starts and a lower single "dong" when it ends.
 * `AudioTrack` plays at full media volume.
 */
actual object PlatformFeedback {
    private const val SAMPLE_RATE = 44_100

    private val mainHandler = Handler(Looper.getMainLooper())

    actual fun beepStart() {
        play(listOf(660.0 to 80, 880.0 to 120))
    }

    actual fun beepEnd() {
        play(listOf(523.0 to 160))
    }

    /** [notes] are (frequencyHz, durationMs); a short fade avoids clicks. */
    private fun play(notes: List<Pair<Double, Int>>) {
        runCatching {
            val totalSamples = notes.sumOf { it.second * SAMPLE_RATE / 1000 }
            val samples = ShortArray(totalSamples)
            var index = 0
            for ((frequency, durationMs) in notes) {
                val n = durationMs * SAMPLE_RATE / 1000
                val fadeIn = SAMPLE_RATE / 100
                val fadeOut = SAMPLE_RATE / 50
                for (j in 0 until n) {
                    val t = j.toDouble() / SAMPLE_RATE
                    val envelope =
                        min(1.0, j.toDouble() / fadeIn) * min(1.0, (n - j).toDouble() / fadeOut)
                    samples[index++] =
                        (sin(2 * PI * frequency * t) * 16_000.0 * envelope).toInt().toShort()
                }
            }
            val track =
                AudioTrack(
                    AudioAttributes
                        .Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                    AudioFormat
                        .Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    totalSamples * 2,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE,
                )
            track.write(samples, 0, totalSamples)
            track.setVolume(1f)
            track.play()
            val durationMs = notes.sumOf { it.second } + 120
            mainHandler.postDelayed({
                runCatching {
                    track.stop()
                    track.release()
                }
            }, durationMs.toLong())
        }
    }
}
