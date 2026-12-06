package ru.azimut.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import ru.azimut.app.core.dem.SusaninWatch
import ru.azimut.app.core.location.LocationFix
import ru.azimut.app.core.protected.ProtectedWatch
import kotlinx.datetime.TimeZone

/**
 * In-trip warnings that only depend on the current fix: Explorer-mode DEM hints and entering a
 * protected area. Each fires once per episode; the text goes to the usual map message.
 */
@Composable
internal fun MapTripWarningsEffects(
    current: LocationFix?,
    recording: Boolean,
    susaninEnabled: Boolean,
    protectedWarnings: Boolean,
    susaninWatch: SusaninWatch,
    protectedWatch: ProtectedWatch,
    protectedZonesLoaded: Boolean,
    langEn: Boolean,
    onMessage: (String) -> Unit,
) {
    val zoneNameFallback = if (langEn) "Protected area" else "ООПТ"
    LaunchedEffect(current, susaninEnabled, protectedWarnings) {
        val fixNow = current ?: return@LaunchedEffect
        val course = fixNow.bearing?.toDouble()?.takeIf { (fixNow.speed ?: 0f) >= MIN_COURSE_SPEED_MPS }
        if (susaninEnabled && recording) {
            val warning =
                susaninWatch.check(
                    fixNow.lat,
                    fixNow.lon,
                    TimeZone.currentSystemDefault(),
                    movingCourseDeg = course,
                )
            if (warning != null) onMessage(if (langEn) warning.messageEn else warning.messageRu)
        }
        if (protectedWarnings && recording && protectedZonesLoaded) {
            val zone = protectedWatch.onPosition(fixNow.lat, fixNow.lon)
            if (zone != null) {
                val name = zone.polygon.name.ifBlank { zoneNameFallback }
                val access = zone.polygon.access
                onMessage(
                    if (access.isNotBlank()) {
                        if (langEn) {
                            "You entered zone $name (access=$access)"
                        } else {
                            "Вы въехали в зону $name (access=$access)"
                        }
                    } else {
                        if (langEn) {
                            "You entered zone $name"
                        } else {
                            "Вы въехали в зону $name"
                        }
                    },
                )
            }
        }
    }
}
