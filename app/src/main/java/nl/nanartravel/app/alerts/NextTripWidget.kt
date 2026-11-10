package nl.nanartravel.app.alerts

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.i18n.stringsFor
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
        /** The route the widget shows: the pinned one, else the first. */
        fun routeOf(routes: List<SavedRoute>): SavedRoute? = routes.firstOrNull { it.pinned } ?: routes.firstOrNull()

        /** The route drawn last, so a refresh of the same route keeps its times on screen while it loads. */
        @Volatile
        private var shownRouteId: Long? = null

        /** Redraws every placed widget. Waits for the network, so call it off the main thread. */
        suspend fun update(context: Context, container: AppContainer) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextTripWidget::class.java))
            if (ids.isEmpty()) return
            val s = stringsFor(container.settings.language.value)
            val theme = WidgetTheme.of(context, container.settings.themeMode.value)
            fun draw(state: TripState) = ids.forEach { id ->
                manager.updateAppWidget(
                    id,
                    WidgetKit.responsive(manager, id, listOf(NextTripViews.SMALL, NextTripViews.LARGE)) { size ->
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
            val now = LocalDateTime.now()
            val journey = runCatching { container.transit.fetchNextJourney(route.from.id, route.to.id, now) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrNull()
            if (journey == null) {
                val offline = container.transit.dataSourceForRoute(route.from.id, route.to.id) == DataSourceStatus.OFFLINE
                return draw(TripState.Missing(route, offline))
            }
            draw(TripState.Ready(route, journey))
            // When it has left, the next one takes its place.
            val leaves = journey.departure.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            WidgetKit.scheduleRedraw(context, Widgets.REDRAW_TRIP, leaves + 30_000L)
        }
    }
}
