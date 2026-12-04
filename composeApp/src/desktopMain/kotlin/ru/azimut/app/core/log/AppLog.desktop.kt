package ru.azimut.app.core.log

actual object AppLog {
    actual fun debug(
        tag: String,
        message: String,
    ) = println("AZ-$tag: $message")

    actual fun warn(
        tag: String,
        message: String,
    ) = println("AZ-WARN-$tag: $message")

    actual fun error(
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        println("AZ-ERROR-$tag: $message")
        throwable?.printStackTrace()
    }
}
