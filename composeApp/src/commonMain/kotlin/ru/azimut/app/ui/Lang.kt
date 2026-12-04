package ru.azimut.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

val LocalLang = compositionLocalOf { "ru" }

/**
 * Current UI language for formatters that live in core (distances, speeds, bearings) and cannot
 * use a composition local. Set once from the settings; follows [LocalLang] in the UI.
 */
object UiLanguage {
    var code: String = "ru"

    val en: Boolean get() = code == "en"

    /** Unit suffix for metres/kilometres, e.g. "250 м" vs "250 m". */
    val metersShort: String get() = if (en) "m" else "м"
    val kilometersShort: String get() = if (en) "km" else "км"
    val speedUnit: String get() = if (en) "km/h" else "км/ч"
    val windUnit: String get() = if (en) "m/s" else "м/с"

    fun distance(meters: Double): String =
        when {
            meters < 1000 -> "${meters.toInt()} $metersShort"
            else -> {
                val km = (meters / 100.0).toInt() / 10.0
                "$km $kilometersShort"
            }
        }
}

@Composable
fun tr(
    ru: String,
    en: String,
): String = if (LocalLang.current == "en") en else ru
