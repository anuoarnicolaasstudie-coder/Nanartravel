package nl.nanartravel.app.alerts

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.toNlEpochMillis
import nl.nanartravel.app.widget.NextTripViews
import nl.nanartravel.app.widget.TripState
import nl.nanartravel.app.widget.WidgetKit
import nl.nanartravel.app.widget.WidgetPreferences
import nl.nanartravel.app.widget.WidgetTheme
import nl.nanartravel.app.widget.Widgets
import nl.nanartravel.app.widget.effectiveEndpoints

/**
 * Home screen widget: the next connection (plus alternatives in 4x4) on a configured or pinned route.
 * Times, not a countdown, so it stays right between redraws. It lives in `alerts` because placed widgets
 * are bound to this class name.
 */
class NextTripWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        Widgets.async(this, context) { update(context, it, targetIds = ids) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        Widgets.async(this, context) { update(context, it, targetIds = intArrayOf(id)) }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = WidgetPreferences(context)
        appWidgetIds.forEach { id ->
            prefs.remove(id)
            shownEndpointByWidget.remove(id)
        }
    }

    override fun onDisabled(context: Context) {
        WidgetKit.cancelRedraw(context, Widgets.REDRAW_TRIP)
        shownEndpointByWidget.clear()
    }

    companion object {
        private const val NEAR_DEPARTURE_MINUTES = 15L
        private const val NEAR_DEPARTURE_POLL_MS = 2 * 60_000L
        private const val AFTER_DEPARTURE_GRACE_MS = 30_000L
        private const val MIN_REDRAW_DELAY_MS = 60_000L
        private const val MAX_ALTERNATIVES = 2

        /** The route the widget shows by default: the pinned one, else the first. */
        fun routeOf(routes: List<SavedRoute>): SavedRoute? = routes.firstOrNull { it.pinned } ?: routes.firstOrNull()

        /**
         * Next redraw timestamp in epoch ms:
         * - When departure is > 15 min away: wakes at `departure - 15 min` so live delays/early shifts get polled before leaving.
         * - When departure is within 15 min: wakes every ~2 min (or right after departure + 30s if closer) so an early bus
         *   updates the widget before the user misses it.
         */
        internal fun nextRedrawAtMs(departure: LocalDateTime, now: LocalDateTime, nowMs: Long): Long {
            val leavesMs = departure.toNlEpochMillis()
            val afterLeavesMs = leavesMs + AFTER_DEPARTURE_GRACE_MS
            val minutesUntil = Duration.between(now, departure).toMinutes()
            val targetMs = when {
                minutesUntil > NEAR_DEPARTURE_MINUTES -> departure.minusMinutes(NEAR_DEPARTURE_MINUTES).toNlEpochMillis()
                minutesUntil >= 0L -> minOf(nowMs + NEAR_DEPARTURE_POLL_MS, afterLeavesMs)
                else -> nowMs + MIN_REDRAW_DELAY_MS
            }
            return maxOf(targetMs, nowMs + MIN_REDRAW_DELAY_MS)
        }

        /** Last `(fromId, toId)` drawn per widget id so refreshing the same direction keeps its times on screen. */
        private val shownEndpointByWidget = ConcurrentHashMap<Int, Pair<String, String>>()

        /** Redraws placed widgets ([targetIds], or all). Waits for the network, so call it off the main thread. */
        suspend fun update(
            context: Context,
            container: AppContainer,
            targetIds: IntArray? = null,
            force: Boolean = false,
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val allIds = manager.getAppWidgetIds(ComponentName(context, NextTripWidget::class.java))
            if (allIds.isEmpty()) return
            val idsToDraw = if (targetIds != null && targetIds.isNotEmpty()) {
                val active = allIds.toSet()
                targetIds.filter { it in active }.toIntArray().takeIf { it.isNotEmpty() } ?: allIds
            } else {
                allIds
            }

            val s = stringsFor(container.settings.language.value)
            val appAppearance = container.settings.appearanceMode.value
            val appGlassStyle = container.settings.glassThemeStyle.value
            val prefs = WidgetPreferences(context)
            val routes = container.savedRoutes.routes.first()
            val defaultRoute = routeOf(routes)
            val now = nlNow()
            val options = JourneyOptions(walkingSpeed = container.settings.defaultWalkingSpeed.value)

            if (force) container.transit.expireJourneys()

            data class EndpointKey(val fromId: String, val toId: String)
            data class EndpointResult(val primary: Journey?, val alternatives: List<Journey>, val offline: Boolean)

            val resolved = idsToDraw.map { id ->
                val cfg = prefs.tripConfig(id)
                val route = cfg.savedRouteId?.let { rid -> routes.firstOrNull { it.id == rid } } ?: defaultRoute
                Triple(id, cfg, route)
            }

            // Show immediate waiting skeleton only for widgets whose route/direction changed.
            resolved.forEach { (id, cfg, route) ->
                if (route == null) {
                    shownEndpointByWidget.remove(id)
                    val theme = WidgetTheme.of(
                        context = context,
                        appAppearance = appAppearance,
                        appGlassStyle = appGlassStyle,
                        appearanceOverride = cfg.appearanceOverride,
                        glassStyleOverride = cfg.glassStyleOverride,
                        useBlurGlass = cfg.useBlurGlass,
                        opacityPercent = cfg.opacityPercent,
                    )
                    manager.updateAppWidget(
                        id,
                        WidgetKit.responsive(NextTripViews.SIZES) { size ->
                            NextTripViews.render(context, s, theme, TripState.NoRoute, size, id)
                        },
                    )
                } else {
                    val (from, to) = effectiveEndpoints(route, cfg.reversed)
                    val endpointKey = from.id to to.id
                    if (shownEndpointByWidget[id] != endpointKey) {
                        val theme = WidgetTheme.of(
                            context = context,
                            appAppearance = appAppearance,
                            appGlassStyle = appGlassStyle,
                            appearanceOverride = cfg.appearanceOverride,
                            glassStyleOverride = cfg.glassStyleOverride,
                            useBlurGlass = cfg.useBlurGlass,
                            opacityPercent = cfg.opacityPercent,
                        )
                        manager.updateAppWidget(
                            id,
                            WidgetKit.responsive(NextTripViews.SIZES) { size ->
                                NextTripViews.render(context, s, theme, TripState.Waiting(route, cfg.reversed), size, id)
                            },
                        )
                    }
                    shownEndpointByWidget[id] = endpointKey
                }
            }

            val fetchedByEndpoint = HashMap<EndpointKey, EndpointResult>()
            var soonestDeparture: LocalDateTime? = null

            resolved.forEach { (id, cfg, route) ->
                if (route == null) return@forEach
                val (from, to) = effectiveEndpoints(route, cfg.reversed)
                val key = EndpointKey(from.id, to.id)
                val result = fetchedByEndpoint.getOrPut(key) {
                    if (container.transit.station(from.id) == null) container.transit.registerDynamicStation(from)
                    if (container.transit.station(to.id) == null) container.transit.registerDynamicStation(to)
                    val upcoming = runCatching {
                        container.planner.fetch(from.id, to.id, now, TimeMode.DEPART, options)
                            .filter { !it.isDeparted(now) }
                    }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                    if (upcoming == null) {
                        val offline = container.transit.dataSourceForRoute(from.id, to.id) == DataSourceStatus.OFFLINE
                        EndpointResult(null, emptyList(), offline)
                    } else {
                        val primary = upcoming.firstOrNull { !it.isCancelled && !it.hasMissedConnection }
                            ?: upcoming.firstOrNull()
                        if (primary == null) {
                            val offline = container.transit.dataSourceForRoute(from.id, to.id) == DataSourceStatus.OFFLINE
                            EndpointResult(null, emptyList(), offline)
                        } else {
                            val alternatives = upcoming.filterNot { it.id == primary.id }.take(MAX_ALTERNATIVES)
                            EndpointResult(primary, alternatives, offline = false)
                        }
                    }
                }

                val theme = WidgetTheme.of(
                    context = context,
                    appAppearance = appAppearance,
                    appGlassStyle = appGlassStyle,
                    appearanceOverride = cfg.appearanceOverride,
                    glassStyleOverride = cfg.glassStyleOverride,
                    useBlurGlass = cfg.useBlurGlass,
                    opacityPercent = cfg.opacityPercent,
                )
                val state = if (result.primary == null) {
                    TripState.Missing(route, result.offline, cfg.reversed)
                } else {
                    if (soonestDeparture == null || result.primary.departure.isBefore(soonestDeparture)) {
                        soonestDeparture = result.primary.departure
                    }
                    TripState.Ready(
                        route = route,
                        journey = result.primary,
                        alternatives = result.alternatives,
                        reversed = cfg.reversed,
                        showLeaveAt = cfg.showLeaveAt,
                    )
                }
                manager.updateAppWidget(
                    id,
                    WidgetKit.responsive(NextTripViews.SIZES) { size ->
                        NextTripViews.render(context, s, theme, state, size, id)
                    },
                )
            }

            val nextDeparture = soonestDeparture
            if (nextDeparture != null) {
                WidgetKit.scheduleRedraw(
                    context,
                    Widgets.REDRAW_TRIP,
                    nextRedrawAtMs(nextDeparture, now, System.currentTimeMillis()),
                )
            } else if (resolved.all { it.third == null }) {
                WidgetKit.cancelRedraw(context, Widgets.REDRAW_TRIP)
            }
        }
    }
}
