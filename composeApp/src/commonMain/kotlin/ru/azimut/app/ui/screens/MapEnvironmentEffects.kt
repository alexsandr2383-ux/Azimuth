package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import ru.azimut.app.core.platform.PlatformHeading
import ru.azimut.app.core.platform.PlatformInfo
import ru.azimut.app.ui.map.MapCamera

/**
 * Compass lifecycle: started while the map is open (the arrow needs it even when standing still)
 * and released when the screen goes away or the smoothing setting changes.
 */
@Composable
internal fun HeadingEffect(headingSmoothing: Boolean) {
    DisposableEffect(headingSmoothing) {
        if (PlatformHeading.available) {
            PlatformHeading.start(headingSmoothing)
        } else {
            PlatformHeading.stop()
        }
        // Leaving the map screen must release the compass sensor too.
        onDispose { PlatformHeading.stop() }
    }
}

/**
 * Remembers the last map position on mobile: a debounced save while the camera moves and one on
 * dispose, so the next launch restores the view. Desktop keeps its own window state.
 */
@Composable
internal fun CameraPersistenceEffect(
    camera: MapCamera?,
    onSaveCamera: (MapCamera) -> Unit,
) {
    LaunchedEffect(camera) {
        val c = camera ?: return@LaunchedEffect
        if (PlatformInfo.isDesktop) return@LaunchedEffect
        delay(1_000)
        onSaveCamera(c)
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!PlatformInfo.isDesktop) {
                camera?.let(onSaveCamera)
            }
        }
    }
}
