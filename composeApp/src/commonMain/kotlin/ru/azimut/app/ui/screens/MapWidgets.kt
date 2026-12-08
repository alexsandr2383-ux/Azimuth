package ru.azimut.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.datetime.toLocalDateTime
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.model.distanceMeters
import ru.azimut.app.core.model.TrackPoint
import ru.azimut.app.ui.components.HoverTooltip
import ru.azimut.app.ui.tr
import kotlin.math.abs

/** Guru-style map overlay palette: light panels with dark icons on any map. */
internal val MapPanelColor =
    androidx.compose.ui.graphics
        .Color(0xFFFAF8F3)
internal val MapPanelContent =
    androidx.compose.ui.graphics
        .Color(0xFF1C1C1E)
internal val MapAccent =
    androidx.compose.ui.graphics
        .Color(0xFF0F766E)
internal val MapAccentSoft =
    androidx.compose.ui.graphics
        .Color(0xFFCDEDE8)
internal val MapRecordRed =
    androidx.compose.ui.graphics
        .Color(0xFFE53935)
internal val MapButtonShape =
    androidx.compose.foundation.shape
        .RoundedCornerShape(14.dp)

/**
 * Accent inside the map sheets: the teal brand colour on light surfaces, the theme
 * primary on dark ones, where the dark teal is too dim to read.
 */
@Composable
internal fun mapSheetAccent(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        MaterialTheme.colorScheme.primary
    } else {
        MapAccent
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MapControl(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    /** Text shown instead of the icon (e.g. «POI»). */
    label: String? = null,
    iconRotation: Float = 0f,
    size: Dp = 48.dp,
    /** Free placement: offset + (in layout-edit mode) drag handling. */
    modifier: Modifier = Modifier,
    /** Layout-edit mode: the button does not react to taps, so dragging cannot be swallowed. */
    dragMode: Boolean = false,
    /** Long press (touch) or right click (desktop) opens a related sheet instead of toggling. */
    onLongPress: (() -> Unit)? = null,
    /** Press-and-hold (push-to-talk): [onPress] fires on touch down, [onRelease] on touch up. */
    onPress: (() -> Unit)? = null,
    onRelease: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    HoverTooltip(contentDescription) {
        val gesture =
            when {
                dragMode -> Modifier
                onPress != null ->
                    Modifier.pointerInput(onPress, onLongPress) {
                        detectTapGestures(
                            onPress = {
                                onPress?.invoke()
                                tryAwaitRelease()
                                onRelease?.invoke()
                                onClick()
                            },
                            onLongPress = { onLongPress?.invoke() },
                        )
                    }
                onLongPress != null ->
                    Modifier
                        .combinedClickable(onClick = onClick, onLongClick = onLongPress)
                        .onSecondaryClick(onLongPress)
                else -> Modifier.clickable { onClick() }
            }
        Box(
            modifier
                .size(size)
                .shadow(4.dp, MapButtonShape)
                .clip(MapButtonShape)
                // Slightly translucent so the map stays readable, but the shadow + border keep the
                // control visible over light and dark imagery.
                .background(if (active) MapAccentSoft.copy(alpha = 0.66f) else MapPanelColor.copy(alpha = 0.6f))
                .border(1.dp, MapPanelContent.copy(alpha = 0.22f), MapButtonShape)
                .then(gesture),
            contentAlignment = Alignment.Center,
        ) {
            if (label != null) {
                Text(
                    label,
                    color = if (active) MapAccent else MapPanelContent,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
            } else {
                Icon(
                    icon,
                    contentDescription,
                    Modifier.size(24.dp).rotate(iconRotation),
                    tint = if (active) MapAccent else MapPanelContent,
                )
            }
        }
    }
}

/** Right mouse button press: Compose has no ready-made modifier for it. */
internal fun Modifier.onSecondaryClick(action: () -> Unit): Modifier =
    pointerInput(action) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                    event.changes.forEach { it.consume() }
                    action()
                }
            }
        }
    }

/** Below this speed the GPS course is noise, so heading-up falls back to the compass. */
internal const val MIN_COURSE_SPEED_MPS = 1.5f

/** A journal track finished this recently can be continued (points appended). */
internal const val CONTINUE_WINDOW_MS = 6L * 60 * 60 * 1000

@Composable
internal fun orientationLabel(mode: String): String =
    when (mode) {
        "course" -> tr("Ориентация: по ходу движения", "Orientation: course up")
        else -> tr("Ориентация: север вверху", "Orientation: north up")
    }

/**
 * Makes the whole area consume taps so gestures do not fall through to the map
 * behind the on-screen controls (buttons, badges, banners).
 */
internal fun Modifier.gestureBarrier(): Modifier =
    pointerInput(Unit) {
        detectTapGestures { }
    }

/**
 * Per-segment grade in percent for grade coloring; null when the DEM does not
 * cover most of the track (honest fallback to the plain color). Gaps inherit
 * the previous value so short/void segments do not flash a wrong color.
 */
internal fun computeGrades(
    points: List<TrackPoint>,
    dem: ru.azimut.app.core.dem.DemStore,
): List<Float>? {
    if (points.size < 2) return null
    val grades = FloatArray(points.size - 1)
    var sampled = 0
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val dist = distanceMeters(GeoPoint(a.lat, a.lon), GeoPoint(b.lat, b.lon))
        // Short segments (dense GPS logs are ~4 m apart) still need a height: prefer the
        // recorded altitude and fall back to the DEM, otherwise a whole real track loses colours.
        val ha = if (dist >= 5.0) dem.heightAt(a.lat, a.lon) ?: a.altitude else a.altitude ?: dem.heightAt(a.lat, a.lon)
        val hb = if (dist >= 5.0) dem.heightAt(b.lat, b.lon) ?: b.altitude else b.altitude ?: dem.heightAt(b.lat, b.lon)
        if (ha == null || hb == null) {
            grades[i - 1] = -1f
        } else {
            sampled++
            grades[i - 1] = (abs(hb - ha) / dist * 100.0).toFloat().coerceAtMost(60f)
        }
    }
    // Partial DEM coverage is normal (a track can leave the downloaded 1° tile): colour what
    // we know and leave the rest as gaps instead of dropping colours for the whole track.
    if (sampled < (points.size - 1) / 4) return null
    var last = 0f
    for (i in grades.indices) {
        if (grades[i] < 0) grades[i] = last else last = grades[i]
    }
    return grades.toList()
}

internal fun shortDateTime(millis: Long): String {
    val dt =
        kotlin.time.Instant
            .fromEpochMilliseconds(millis)
            .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())

    fun two(v: Int) = v.toString().padStart(2, '0')
    return "${two(dt.day)}.${two(dt.monthNumber)} ${two(dt.hour)}:${two(dt.minute)}"
}

/**
 * Recording status card under the top plaque: idle = «Не записано» (tap starts
 * the REC flow), recording = live elapsed time and point count.
 */
@Composable
internal fun RecordingStatusCard(
    recording: Boolean,
    elapsedSec: Long,
    points: Int,
    distanceMeters: Double = 0.0,
    rejectedAccuracy: Float? = null,
    onRecPressed: () -> Unit,
) {
    androidx.compose.material3.Surface(
        modifier = Modifier.clickable { onRecPressed() },
        shape = MapButtonShape,
        color = if (recording) MapRecordRed else MapPanelColor,
        contentColor = if (recording) androidx.compose.ui.graphics.Color.White else MapPanelContent,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (recording) {
                val hh = elapsedSec / 3600
                val mm = (elapsedSec % 3600) / 60
                val ss = elapsedSec % 60
                val stamp = if (hh > 0) "%d:%02d:%02d".format(hh, mm, ss) else "%02d:%02d".format(mm, ss)
                val dist = if (distanceMeters >= 950) "%.1f км".format(distanceMeters / 1000) else "${distanceMeters.toInt()} м"
                // A recording that cannot write anything says why: otherwise it just sits at 0 pts.
                val line =
                    if (rejectedAccuracy != null && points == 0) {
                        tr(
                            "● $stamp · сигнал GPS слабый (±${rejectedAccuracy.toInt()} м), точки не пишутся",
                            "● $stamp · weak GPS (±${rejectedAccuracy.toInt()} m), not recording points",
                        )
                    } else {
                        "● $stamp · $dist · $points " + tr("точ.", "pts") + " · " +
                            tr("нажмите, чтобы остановить", "tap to stop")
                    }
                Text(line, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            } else {
                Text(tr("⏺ Не записано", "⏺ Not recording"), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
