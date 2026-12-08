package ru.azimut.app.core.platform

/** Cheap online check used by the map to fall back to an imported offline satellite map. */
expect object PlatformNetwork {
    fun isOnline(): Boolean
}
