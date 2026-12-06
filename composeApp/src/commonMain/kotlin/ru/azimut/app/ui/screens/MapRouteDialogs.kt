package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.routing.RouteResult

/**
 * The three small questions of the route scenario: «Сюда/Через», «старт маршрута?» and the
 * trail warning with its instant «Без троп» alternative.
 */
@Composable
internal fun MapRouteDialogs(
    pendingPoint: GeoPoint?,
    finishSet: Boolean,
    pendingStart: GeoPoint?,
    trailWarning: RouteResult?,
    onHere: (GeoPoint) -> Unit,
    onVia: (GeoPoint) -> Unit,
    onStart: (GeoPoint) -> Unit,
    onDismissPoint: () -> Unit,
    onDismissStart: () -> Unit,
    onDismissTrailWarning: () -> Unit,
    onAvoidTrails: () -> Unit,
) {
    pendingPoint?.let { point ->
        PlanPointDialog(
            finishSet = finishSet,
            onHere = { onHere(point) },
            onVia = { onVia(point) },
            onDismiss = onDismissPoint,
        )
    }
    pendingStart?.let { point ->
        PlanStartDialog(
            onStart = { onStart(point) },
            onDismiss = onDismissStart,
        )
    }
    trailWarning?.let { result ->
        TrailWarningDialog(
            result = result,
            onDismiss = onDismissTrailWarning,
            onAvoidTrails = onAvoidTrails,
        )
    }
}
