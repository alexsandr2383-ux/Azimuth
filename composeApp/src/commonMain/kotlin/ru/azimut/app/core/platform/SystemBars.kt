package ru.azimut.app.core.platform

/** Hides or shows the system navigation buttons (Android); no-op on desktop. */
expect fun applySystemBars(hide: Boolean)

/**
 * Tells the platform whether the app draws a dark background, so status/navigation
 * bar icons stay readable. The app theme is its own setting, not the system one.
 */
expect fun applyBarIcons(dark: Boolean)
