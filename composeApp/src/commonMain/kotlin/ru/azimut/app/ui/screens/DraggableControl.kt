package ru.azimut.app.ui.screens

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/** "x,y" stored in settings, pixels relative to the control's normal place. */
internal fun parseControlOffset(stored: String?): Pair<Float, Float> {
    if (stored == null) return 0f to 0f
    val parts = stored.split(',')
    if (parts.size != 2) return 0f to 0f
    return (parts[0].toFloatOrNull() ?: 0f) to (parts[1].toFloatOrNull() ?: 0f)
}

internal fun formatControlOffset(
    x: Float,
    y: Float,
): String = "${x.roundToInt()},${y.roundToInt()}"

/**
 * Modifier for a map button: applies the saved free position and, while layout-edit mode is on,
 * lets the user drag the button. The stored offset is relative to the normal place, so the default
 * layout keeps working and the value only says how far the button was moved.
 */
@Composable
internal fun controlDragModifier(
    id: String,
    editLayout: Boolean,
    offsets: Map<String, String>,
    onOffsetChange: (String, Float, Float) -> Unit,
): Modifier {
    val stored = remember(offsets[id]) { parseControlOffset(offsets[id]) }
    var dragX by remember(editLayout) { mutableStateOf(0f) }
    var dragY by remember(editLayout) { mutableStateOf(0f) }
    val commit: () -> Unit = {
        onOffsetChange(
            id,
            (stored.first + dragX).coerceIn(-700f, 700f),
            (stored.second + dragY).coerceIn(-900f, 900f),
        )
        dragX = 0f
        dragY = 0f
    }
    return Modifier
        .offset { IntOffset((stored.first + dragX).roundToInt(), (stored.second + dragY).roundToInt()) }
        .then(
            if (editLayout) {
                Modifier.pointerInput(id, offsets[id]) {
                    detectDragGestures(
                        // The button's own clickable may cancel the gesture: keep the position then too.
                        onDragEnd = { commit() },
                        onDragCancel = { commit() },
                    ) { change, delta ->
                        change.consume()
                        dragX += delta.x
                        dragY += delta.y
                    }
                }
            } else {
                Modifier
            },
        )
}
