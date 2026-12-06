package ru.azimut.app.core.platform

import android.app.Activity
import android.provider.Settings
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

object SystemBars {
    var activity: Activity? = null
    var hide: Boolean = true
    var dark: Boolean = true
}

/**
 * AOSP navigation mode: 0 = three on-screen buttons, 1 = two buttons, 2 = gesture.
 * OEMs that do not expose the key fall back to gesture, which keeps the old behaviour.
 */
private fun hasThreeButtonNavigation(activity: Activity): Boolean =
    runCatching {
        Settings.Secure.getInt(activity.contentResolver, "navigation_mode", 2) == 0
    }.getOrDefault(false)

actual fun applySystemBars(hide: Boolean) {
    SystemBars.hide = hide
    val activity = SystemBars.activity ?: return
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    // With three on-screen buttons the transient (swipe-to-reveal) bar is too flaky to leave the
    // app: taps miss, the bar auto-hides, and "exit" becomes a lottery. Keep the navigation bar
    // visible there and hide it only for gesture navigation, where swipes work.
    if (hide && !hasThreeButtonNavigation(activity)) {
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    } else {
        controller.show(WindowInsetsCompat.Type.navigationBars())
    }
}

actual fun applyBarIcons(dark: Boolean) {
    SystemBars.dark = dark
    val activity = SystemBars.activity ?: return
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    // Dark app background needs light icons and vice versa.
    controller.isAppearanceLightStatusBars = !dark
    controller.isAppearanceLightNavigationBars = !dark
}
