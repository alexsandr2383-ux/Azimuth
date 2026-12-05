package ru.azimut.app.ui.components

/**
 * Shared grade palette for the elevation chart and the map track lines
 * (flat green -> gentle yellow -> steep orange -> very steep red).
 *
 * Colours are deliberately "acid": tracks must stay readable over bright satellite
 * imagery, over the green terrain shading and over the slope overlay.
 */
const val GRADE_FLAT = 0xFF00E676.toInt()
const val GRADE_GENTLE = 0xFFFFEA00.toInt()
const val GRADE_STEEP = 0xFFFF9100.toInt()
const val GRADE_VERY_STEEP = 0xFFFF1744.toInt()

val GRADE_COLORS = listOf(GRADE_FLAT, GRADE_GENTLE, GRADE_STEEP, GRADE_VERY_STEEP)

// Acid line palette for tracks and routes, shared by the desktop canvas and the Android
// MapLibre layers so the same line looks the same on both platforms.
const val LIVE_TRACK_HEX = "#76FF03"
const val SHOWN_TRACK_HEX = "#FFEA00"
const val ROUTE_LINE_HEX = "#00E5FF"
const val ROUTE_TRAIL_HEX = "#FF1744"

val LIVE_TRACK_COLOR = 0xFF76FF03.toInt()
val SHOWN_TRACK_COLOR = 0xFFFFEA00.toInt()
val ROUTE_LINE_COLOR = 0xFF00E5FF.toInt()
val ROUTE_TRAIL_COLOR = 0xFFFF1744.toInt()

/** Vivid per-track colors for journal «eye» lines (cycled by track index). */
val BG_TRACK_HEX_COLORS = listOf("#D500F9", "#00E5FF", "#FFEA00", "#FF3D00", "#76FF03", "#FF4081")

val BG_TRACK_ARGB_COLORS =
    listOf(
        0xFFD500F9.toInt(),
        0xFF00E5FF.toInt(),
        0xFFFFEA00.toInt(),
        0xFFFF3D00.toInt(),
        0xFF76FF03.toInt(),
        0xFFFF4081.toInt(),
    )

/** Grade percent -> bucket 1..4 (same thresholds everywhere: chart, Android, desktop). */
fun gradeBucketOf(percent: Float): Int =
    when {
        percent < 4f -> 1
        percent < 8f -> 2
        percent < 12f -> 3
        else -> 4
    }

/** ARGB int -> "#RRGGBB" for MapLibre style properties. */
fun gradeHex(color: Int): String = "#%06X".format(color and 0xFFFFFF)
