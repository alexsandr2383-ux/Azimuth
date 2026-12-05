package ru.azimut.app.core.platform

import android.content.Context

/**
 * The recording foreground service lives in the `:androidApp` module (it needs the app's
 * resources and R class). The library reaches it through this hook, which the activity installs on
 * start; without an activity the service cannot be launched anyway.
 */
object ServiceHost {
    var startRecordingService: ((Context) -> Unit)? = null
    var stopRecordingService: ((Context) -> Unit)? = null
}
