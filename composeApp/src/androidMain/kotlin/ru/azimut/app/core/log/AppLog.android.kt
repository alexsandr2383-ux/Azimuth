package ru.azimut.app.core.log

import android.util.Log

actual object AppLog {
    actual fun debug(
        tag: String,
        message: String,
    ) {
        Log.d("Az-$tag", message)
    }

    actual fun warn(
        tag: String,
        message: String,
    ) {
        Log.w("Az-$tag", message)
    }

    actual fun error(
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        if (throwable == null) Log.e("Az-$tag", message) else Log.e("Az-$tag", message, throwable)
    }
}
