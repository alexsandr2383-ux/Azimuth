package ru.azimut.app.core.log

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import ru.azimut.app.core.platform.PlatformFiles

/**
 * Desktop logging: the app is started from a shortcut with no console, so stdout is lost.
 * Everything also goes to `NavData/logs/azimut.log` (rotated at 2 MB) so a user-reported
 * problem can be diagnosed after the fact.
 */
actual object AppLog {
    private const val MAX_BYTES = 2L * 1024 * 1024
    private val lock = Any()
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    /** Unit tests point this at the build dir, so they never pollute the user log. */
    private val dir: File
        get() = System.getProperty("azimut.logDir")?.let { File(it) } ?: File(PlatformFiles.navDataRoot(), "logs")
    private val logFile: File get() = File(dir, "azimut.log")

    private fun record(
        level: String,
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        println("AZ-$tag: $message")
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
    ) = record("D", tag, message, null)

    actual fun warn(
        tag: String,
        message: String,
    ) = record("W", tag, message, null)

    actual fun error(
        tag: String,
        message: String,
        throwable: Throwable?,
    ) = record("E", tag, message, throwable)
}
