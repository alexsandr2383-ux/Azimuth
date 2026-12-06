package ru.azimut.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import ru.azimut.app.core.dem.SlopeShade
import ru.azimut.app.ui.LocalLang
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.location.LocationFix
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.model.Track
import ru.azimut.app.core.model.TransportProfile
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.platform.PlatformInfo
import ru.azimut.app.core.routing.FollowProgress
import ru.azimut.app.core.routing.FollowSetup
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.ui.tr
import kotlin.math.roundToInt

/**
 * Bottom-left (wide screens) / bottom-centre (narrow screens) map information stack:
 * the big-speed panel, the «Режим Сусанина» badge, the built route card with its
 * progress/warnings/actions and the card of the shown track.
 *
 * State stays in `MapScreen`; only plain values and callbacks come in here.
 */
@Composable
internal fun BoxScope.MapBottomInfoColumn(
    settings: AppSettings,
    current: LocationFix?,
    traveledMeters: Double,
    wide: Boolean,
    panelMaxHeight: Dp,
    routeLabel: String,
    routeResult: RouteResult?,
    /** Profile the route was built with, shown on the card. */
    routeProfileId: String,
    routeCollapsed: Boolean,
    onRouteCollapsedChange: (Boolean) -> Unit,
    fuelText: String?,
    onClearRoute: () -> Unit,
    onSaveRoute: (RouteResult) -> Unit,
    /** Opens the route settings (transport, via points, rebuild). */
    onRouteSettings: (() -> Unit)? = null,
    /** Opens the AI advisor for the built route. */
    onAdvisor: ((RouteResult) -> Unit)? = null,
    onFollowRoute: (RouteResult) -> Unit,
    onDownloadRouteMaps: (RouteResult) -> Unit,
    shownTrack: Track?,
    following: Boolean,
    followProgress: FollowProgress?,
    offRoute: Boolean,
    followSetup: FollowSetup,
    onShowTrack: (Track?, Boolean, FollowSetup) -> Unit,
    onDownloadTrackMaps: (Track) -> Unit,
    onRequestTrackMaps: (Track) -> Unit,
    onHeightChange: (Int) -> Unit,
) {
    // Bottom info
    Column(
        modifier =
            (
                if (wide) {
                    Modifier.align(Alignment.BottomStart).widthIn(max = 480.dp)
                } else {
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                }
            ).onSizeChanged { onHeightChange(it.height) }
                .heightIn(max = panelMaxHeight)
                .navigationBarsPadding()
                .padding(start = 10.dp, top = 10.dp, end = 70.dp, bottom = 10.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (settings.slopeOverlay) {
            // Legend for the steepness overlay: the map itself only shows the colours.
            val lang = LocalLang.current
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MapPanelColor,
                contentColor = MapPanelContent,
                tonalElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Уклоны:", "Steepness:"), style = MaterialTheme.typography.labelSmall)
                    for (item in SlopeShade.CLASSES.drop(1)) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .background(Color(item.color), RoundedCornerShape(2.dp)),
                        )
                        Text(
                            if (lang == "en") item.labelEn else item.labelRu,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
        if (settings.bigSpeed) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MapPanelColor,
                contentColor = MapPanelContent,
                tonalElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        current?.speed?.let { ((it * 3.6).roundToInt()).toString() } ?: "—",
                        style = MaterialTheme.typography.displayMedium,
                    )
                    Text(
                        " " + tr("км/ч", "km/h"),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        formatDistance(traveledMeters),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
        if (settings.susaninEnabled) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.96f),
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ) {
                Text(
                    tr("Режим Сусанина", "Explorer Mode"),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        routeResult?.takeIf { it.ok }?.let { result ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                // The Explorer corridor has no road under it: an amber card separates it from a
                // regular built route at a glance.
                color =
                    if (result.experimental) {
                        Color(0xFFB26A00).copy(alpha = 0.94f)
                    } else {
                        Color(0xFF1565C0).copy(alpha = 0.94f)
                    },
                contentColor = Color.White,
            ) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onRouteCollapsedChange(!routeCollapsed) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector =
                                    if (routeCollapsed) {
                                        Icons.Filled.ExpandMore
                                    } else {
                                        Icons.Filled.ExpandLess
                                    },
                                contentDescription =
                                    if (routeCollapsed) {
                                        tr("Развернуть", "Expand")
                                    } else {
                                        tr("Свернуть", "Collapse")
                                    },
                                tint = Color.White,
                            )
                        }
                        Text(
                            if (routeCollapsed) {
                                routeLabel + " · " + routeSummary(result)
                            } else {
                                routeLabel
                            },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!routeCollapsed) {
                            TextButton(
                                onClick = { onClearRoute() },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Text(
                                    tr("Очистить", "Clear"),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        if (onRouteSettings != null) {
                            TextButton(
                                onClick = { onRouteSettings() },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Text(
                                    tr("Параметры маршрута", "Route settings"),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        TextButton(
                            onClick = { onRouteCollapsedChange(true) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(
                                tr("Скрыть", "Hide"),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    if (!routeCollapsed) {
                        Text(
                            routeSummary(result),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // Which transport the line was built for: the sheet is the only place that
                        // showed it before, so the card looked identical after a profile change.
                        val profile = TransportProfile.byId(routeProfileId)
                        Text(
                            tr("Транспорт: ", "Transport: ") + tr(profile.titleRu, profile.titleEn),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        fuelText?.let { ft ->
                            Text(
                                ft,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFFCC80),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        routeWarnings(result).forEach { warning ->
                            Text(
                                "⚠ $warning",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFFCC80),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(
                                onClick = { onSaveRoute(result) },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Text(
                                    tr("Сохранить / GPX", "Save / GPX"),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            TextButton(
                                onClick = { onFollowRoute(result) },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Text(
                                    tr("Вести по маршруту", "Navigate"),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            if (onAdvisor != null) {
                                TextButton(
                                    onClick = { onAdvisor(result) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                ) {
                                    Text(
                                        tr("Советник", "Advisor"),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                            if (PlatformInfo.isDesktop) {
                                TextButton(
                                    onClick = { onDownloadRouteMaps(result) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                ) {
                                    Text(
                                        tr("Карты вдоль маршрута", "Maps along route"),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (routeResult?.ok != true) {
            shownTrack?.let { track ->
                ShownTrackCard(
                    track = track,
                    following = following,
                    progress = followProgress,
                    offRoute = offRoute,
                    onFollow = { onShowTrack(track, it, followSetup) },
                    onHide = {
                        onShowTrack(
                            null,
                            false,
                            ru.azimut.app.core.routing
                                .FollowSetup(),
                        )
                    },
                    onDownloadMaps =
                        if (PlatformInfo.isDesktop) {
                            { onDownloadTrackMaps(track) }
                        } else {
                            { onRequestTrackMaps(track) }
                        },
                )
            }
        }
    }
}
