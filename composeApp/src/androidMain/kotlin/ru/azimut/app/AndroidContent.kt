package ru.azimut.app

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

/**
 * The activity lives in `:androidApp`, but the Compose entry point stays in the library: calling
 * `setContent` from a module that does not own the Compose runtime produced a
 * `NoSuchMethodError: setContent$default` on device.
 */
fun ComponentActivity.setAzimutContent() {
    setContent { App() }
}
