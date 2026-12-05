package ru.azimut.app.ui.components

import androidx.compose.ui.platform.ClipEntry

/**
 * Plain-text [ClipEntry] for the suspend [androidx.compose.ui.platform.Clipboard] API.
 * The type is platform-specific (Android wraps `ClipData`, desktop wraps a `String`), so the
 * construction lives behind expect/actual while call sites stay common.
 */
expect fun plainTextClipEntry(text: String): ClipEntry
