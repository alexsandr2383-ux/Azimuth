package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.core.routing.formatRouteDuration
import ru.azimut.app.ui.tr

internal enum class RouteTarget { FROM, TO }

/** One line for the route card and the collapsed header: distance, time, climb, steepest grade. */
internal fun routeSummary(result: RouteResult): String =
    "${formatDistance(result.distanceMeters.toDouble())} · ${formatRouteDuration(result.timeSeconds)} · " +
        "↑${result.ascendMeters} м ↓${result.descentMeters} м · уклон до ${result.maxGradePercent}%"

/** Warnings shown on the route card and in the trail dialog; empty for a clean route. */
@Composable
internal fun routeWarnings(result: RouteResult): List<String> =
    buildList {
        if (result.experimental) {
            add(
                tr(
                    "Экспериментальный прямой путь (Сусанин): дороги нет, проверьте проходимость",
                    "Experimental straight line (Explorer): no road under it, check passability",
                ),
            )
        }
        if (result.trailCount > 0) {
            add(
                tr(
                    "ТРОПА (не дорога): ${result.trailCount} уч., ${formatDistance(result.trailMeters.toDouble())}",
                    "TRAIL (not a road): ${result.trailCount} sections, ${formatDistance(result.trailMeters.toDouble())}",
                ),
            )
        }
        if (result.restrictedMeters > 0) {
            add(
                tr(
                    "Запрет для мото по OSM: ${formatDistance(result.restrictedMeters.toDouble())}",
                    "Motor vehicles banned per OSM: ${formatDistance(result.restrictedMeters.toDouble())}",
                ),
            )
        }
        if (result.fordCount > 0) add(tr("Броды: ${result.fordCount}", "Fords: ${result.fordCount}"))
    }
