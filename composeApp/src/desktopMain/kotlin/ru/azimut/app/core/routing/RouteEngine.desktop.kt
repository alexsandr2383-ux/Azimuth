package ru.azimut.app.core.routing

/** Windows: BRouter profiles ship in the jar, so they are opened through the class loader. */
actual object RouteEngine {
    actual suspend fun route(request: RouteRequest): RouteResult {
        val loader = RouteEngine::class.java.classLoader ?: error("No class loader")
        return RouteEngineJvm.route(request) { name ->
            loader.getResourceAsStream("brouter/profiles2/$name")?.use { it.readBytes() }
                ?: error("Missing BRouter profile: $name")
        }
    }
}
