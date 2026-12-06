package ru.azimut.app.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ru.azimut.app.core.model.GeoPoint
import ru.azimut.app.core.routing.RouteResult

/**
 * Route-planning state of the map screen: the draft points, the built result and the small
 * flags around it. A holder keeps `MapScreen` readable and makes the scenario reusable.
 */
internal class RoutePlanState(
    initialProfile: String = "",
    initialAvoidTrails: Boolean = false,
) {
    var from by mutableStateOf<GeoPoint?>(null)
    var to by mutableStateOf<GeoPoint?>(null)
    var via by mutableStateOf(emptyList<GeoPoint>())
    var profile by mutableStateOf(initialProfile)
    var avoidTrails by mutableStateOf(initialAvoidTrails)

    var result by mutableStateOf<RouteResult?>(null)
    var busy by mutableStateOf(false)

    /** Bumped on every new build and on clear: a stale response must not overwrite the new state. */
    var generation by mutableStateOf(0)
    var sheetOpen by mutableStateOf(false)
    var trailWarning by mutableStateOf<RouteResult?>(null)
    var segmentsProgress by mutableStateOf<Pair<Int, Int>?>(null)

    /** Tap asked whether the point is the finish or a via. */
    var pendingPoint by mutableStateOf<GeoPoint?>(null)

    /** Finish already chosen, start not: the next map tap answers "is this the start?". */
    var pendingStart by mutableStateOf<GeoPoint?>(null)

    /** Waiting for a point from the map: FROM or TO. */
    var pickTarget by mutableStateOf<RouteTarget?>(null)

    /** Result waiting for a name in the save dialog. */
    var nameFor by mutableStateOf<RouteResult?>(null)

    val hasDraft: Boolean
        get() = from != null || to != null || via.isNotEmpty() || result != null

    fun clear() {
        generation++
        busy = false
        from = null
        to = null
        via = emptyList()
        result = null
        trailWarning = null
        pickTarget = null
    }
}
