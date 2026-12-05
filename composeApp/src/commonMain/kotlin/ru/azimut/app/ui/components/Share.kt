package ru.azimut.app.ui.components

/**
 * System-level text sharing: an ACTION_SEND chooser on Android, clipboard on
 * desktop (where there is no universal share sheet).
 */
expect object Share {
    fun shareText(text: String)

    /**
     * Text plus the point's saved photos. [photos] are file names inside NavData/photos/;
     * desktop has no share sheet, so it copies just the text.
     */
    fun sharePoint(
        text: String,
        photos: List<String>,
    )
}
