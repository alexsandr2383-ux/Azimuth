package ru.azimut.app.core.log

import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import ru.azimut.app.core.platform.PlatformFiles

/**
 * Android logging: logcat is ephemeral and cannot be shown inside the app, so the app also keeps
 * `NavData/logs/azimut.log` (rotated at 2 MB) exactly like the desktop build. The in-app log
 * viewer therefore shows the same file on both platforms.
 */
actual object AppLog {
    private const val MAX_BYTES = 2L * 1024 * 1024
    private val lock = Any()
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    private val dir: File get() = File(PlatformFiles.navDataRoot(), "logs")
    private val logFile: File get() = File(dir, "azimut.log")

    private fun record(
        level: String,
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        val line =
            buildString {
                append(LocalDateTime.now().format(timeFormat))
                append(' ')
                append(level)
                append(' ')
                append(tag)
                append(": ")
                append(message)
                if (throwable != null) {
                    append('\n')
                    append(stackTrace(throwable))
                }
            }
        synchronized(lock) {
            runCatching {
                dir.mkdirs()
                if (logFile.length() > MAX_BYTES) {
                    val previous = File(dir, "azimut.log.1")
                    previous.delete()
                    logFile.renameTo(previous)
                }
                logFile.appendText(line + "\n")
            }
        }
    }

    private fun stackTrace(throwable: Throwable): String {
        val buffer = StringWriter()
        throwable.printStackTrace(PrintWriter(buffer))
        return buffer.toString().trimEnd()
    }

    actual fun debug(
        tag: String,
        message: String,
    ) {
        Log.d("Az-$tag", message)
        record("D", tag, message, null)
    }

    actual fun warn(
        tag: String,
        message: String,
    ) {
        Log.w("Az-$tag", message)
        record("W", tag, message, null)
    }

    actual fun error(
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        if (throwable == null) Log.e("Az-$tag", message) else Log.e("Az-$tag", message, throwable)
        record("E", tag, message, throwable)
    }
}
