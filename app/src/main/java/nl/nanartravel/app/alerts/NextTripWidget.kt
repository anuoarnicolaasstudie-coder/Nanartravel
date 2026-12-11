package nl.nanartravel.app.alerts

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.toNlEpochMillis
import nl.nanartravel.app.widget.NextTripViews
import nl.nanartravel.app.widget.TripState
import nl.nanartravel.app.widget.WidgetKit
import nl.nanartravel.app.widget.WidgetTheme
import nl.nanartravel.app.widget.Widgets

/**
 * Home screen widget: the next connection on the pinned route. Times, not a countdown, so it stays right between
 * redraws. It lives in `alerts` because placed widgets are bound to this class name.
 */
class NextTripWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        Widgets.async(this, context) { update(context, it) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        Widgets.async(this, context) { update(context, it) }

    override fun onDisabled(context: Context) = WidgetKit.cancelRedraw(context, Widgets.REDRAW_TRIP)

    companion object {
        private const val NEAR_DEPARTURE_MINUTES = 15L
        private const val NEAR_DEPARTURE_POLL_MS = 2 * 60_000L
        private const val AFTER_DEPARTURE_GRACE_MS = 30_000L
        private const val MIN_REDRAW_DELAY_MS = 60_000L

        /** The route the widget shows: the pinned one, else the first. */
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

        /** The route drawn last, so a refresh of the same route keeps its times on screen while it loads. */
        @Volatile
        private var shownRouteId: Long? = null

        /** Redraws every placed widget. Waits for the network, so call it off the main thread. */
        suspend fun update(context: Context, container: AppContainer) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextTripWidget::class.java))
            if (ids.isEmpty()) return
            val s = stringsFor(container.settings.language.value)
            val theme = WidgetTheme.of(context, container.settings.appearanceMode.value)
            fun draw(state: TripState) = ids.forEach { id ->
                manager.updateAppWidget(
                    id,
                    WidgetKit.responsive(listOf(NextTripViews.SMALL, NextTripViews.LARGE)) { size ->
                        NextTripViews.render(context, s, theme, state, size)
                    },
                )
            }
            val route = routeOf(container.savedRoutes.routes.first())
            if (route == null) {
                shownRouteId = null
                WidgetKit.cancelRedraw(context, Widgets.REDRAW_TRIP)
                return draw(TripState.NoRoute)
            }
            if (shownRouteId != route.id) draw(TripState.Waiting(route))
            shownRouteId = route.id
            val now = nlNow()
            val options = JourneyOptions(walkingSpeed = container.settings.defaultWalkingSpeed.value)
            val journey = runCatching { container.planner.fetchNext(route.from.id, route.to.id, now, options) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrNull()
            if (journey == null) {
                val offline = container.transit.dataSourceForRoute(route.from.id, route.to.id) == DataSourceStatus.OFFLINE
                return draw(TripState.Missing(route, offline))
            }
            draw(TripState.Ready(route, journey))
            WidgetKit.scheduleRedraw(
                context,
                Widgets.REDRAW_TRIP,
                nextRedrawAtMs(journey.departure, now, System.currentTimeMillis()),
            )
        }
    }
}
