package ru.azimut.app.core.routing

import ru.azimut.app.core.platform.AndroidApp

/** Android: BRouter profiles ship as assets. */
actual object RouteEngine {
    actual suspend fun route(request: RouteRequest): RouteResult {
        val assets = AndroidApp.context.assets
        return RouteEngineJvm.route(request) { name ->
            assets.open("brouter/profiles2/$name").use { it.readBytes() }
        }
    }
}
