package ru.azimut.app.ui.screens

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/** "x,y" stored in settings, pixels relative to the group's normal place. */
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
 * Free placement for a whole button group (top cluster, recording rail, bottom pair).
 *
 * Groups are direct children of the map box, so their offset is never clipped by a scrolling
 * container; the whole widget group can be dropped anywhere over the map and stays exactly there
 * (the position is persisted in settings).
 */
@Composable
internal fun groupDragModifier(
    id: String,
    editLayout: Boolean,
    offsets: Map<String, String>,
    onOffsetChange: (String, Float, Float) -> Unit,
): Modifier {
    val stored = remember(offsets[id]) { parseControlOffset(offsets[id]) }
    // pointerInput keeps its lambda for as long as its keys hold; without this the callback would
    // still close over the settings snapshot from the first composition and drop earlier moves.
    val latestOnOffsetChange = rememberUpdatedState(onOffsetChange)
    val windowSize = LocalWindowInfo.current.containerSize
    val limitX = windowSize.width.toFloat().coerceAtLeast(600f)
    val limitY = windowSize.height.toFloat().coerceAtLeast(600f)
    var dragX by remember(editLayout) { mutableStateOf(0f) }
    var dragY by remember(editLayout) { mutableStateOf(0f) }
    val commit: () -> Unit = {
        latestOnOffsetChange.value(
            id,
            (stored.first + dragX).coerceIn(-limitX, limitX),
            (stored.second + dragY).coerceIn(-limitY, limitY),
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

/** Offset only: the group is positioned here, the drag itself lives on a grip nearby. */
@Composable
internal fun groupOffsetModifier(
    id: String,
    offsets: Map<String, String>,
    live: Map<String, Pair<Float, Float>> = emptyMap(),
): Modifier {
    val stored = remember(offsets[id]) { parseControlOffset(offsets[id]) }
    // While the grip is being dragged the group follows the live offset, so it never jumps away
    // from the handle and only the final position is written to settings.
    val current = live[id] ?: stored
    return Modifier.offset { IntOffset(current.first.roundToInt(), current.second.roundToInt()) }
}

/** Drag only: moves another element's [groupOffsetModifier] through [live], committing on release. */
@Composable
internal fun groupDragOnly(
    id: String,
    editLayout: Boolean,
    offsets: Map<String, String>,
    onOffsetChange: (String, Float, Float) -> Unit,
    live: MutableMap<String, Pair<Float, Float>>? = null,
): Modifier {
    val stored = remember(offsets[id]) { parseControlOffset(offsets[id]) }
    val latestOnOffsetChange = rememberUpdatedState(onOffsetChange)
    val windowSize = LocalWindowInfo.current.containerSize
    val limitX = windowSize.width.toFloat().coerceAtLeast(600f)
    val limitY = windowSize.height.toFloat().coerceAtLeast(600f)
    var dragX by remember(editLayout) { mutableStateOf(0f) }
    var dragY by remember(editLayout) { mutableStateOf(0f) }
    val commit: () -> Unit = {
        latestOnOffsetChange.value(
            id,
            (stored.first + dragX).coerceIn(-limitX, limitX),
            (stored.second + dragY).coerceIn(-limitY, limitY),
        )
        live?.remove(id)
        dragX = 0f
        dragY = 0f
    }
    return Modifier.then(
        if (editLayout) {
            Modifier.pointerInput(id, offsets[id]) {
                detectDragGestures(
                    onDragEnd = { commit() },
                    onDragCancel = { commit() },
                ) { change, delta ->
                    change.consume()
                    dragX += delta.x
                    dragY += delta.y
                    live?.set(
                        id,
                        (stored.first + dragX).coerceIn(-limitX, limitX) to
                            (stored.second + dragY).coerceIn(-limitY, limitY),
                    )
                }
            }
        } else {
            Modifier
        },
    )
}

/** Per-button free placement (same idea as [groupDragModifier], one control at a time). */
@Composable
internal fun controlDragModifier(
    id: String,
    editLayout: Boolean,
    offsets: Map<String, String>,
    onOffsetChange: (String, Float, Float) -> Unit,
): Modifier = groupDragModifier(id, editLayout, offsets, onOffsetChange)

/** Adds one moved control to the stored map, keeping every earlier move. */
internal fun mergeControlOffset(
    offsets: Map<String, String>,
    id: String,
    x: Float,
    y: Float,
): Map<String, String> = offsets + (id to formatControlOffset(x, y))
