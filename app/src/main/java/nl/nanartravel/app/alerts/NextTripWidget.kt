package nl.nanartravel.app.alerts

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.hhmm

/** Home screen widget: the next connection on the pinned route. Times, not a countdown, so it stays right between updates. */
class NextTripWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val container = (context.applicationContext as NanartravelApplication).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                update(context, container)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** The route the widget shows: the pinned one, else the first. */
        fun routeOf(routes: List<SavedRoute>): SavedRoute? = routes.firstOrNull { it.pinned } ?: routes.firstOrNull()

        /**
         * Redraws every placed widget. The route shows at once, the times follow when the planner answers. A failed
         * request keeps the route on screen. Needs the network, so call it off the main thread.
         */
        suspend fun update(context: Context, container: AppContainer) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextTripWidget::class.java))
            if (ids.isEmpty()) return
            val s = stringsFor(container.settings.language.value)
            val route = routeOf(container.savedRoutes.routes.first())
            manager.updateAppWidget(ids, views(context, s, route, null))
            if (route == null) return
            val journey = try {
                container.transit.fetchNextJourney(route.from.id, route.to.id, LocalDateTime.now())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NextTripWidget", "No journey for the widget", e)
                null
            }
            if (journey != null) manager.updateAppWidget(ids, views(context, s, route, journey))
        }

        private fun views(context: Context, s: AppStrings, route: SavedRoute?, journey: Journey?): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_next_trip)
            views.setTextViewText(R.id.widget_route, route?.label ?: s.noSavedRoutesTitle)
            views.setTextViewText(
                R.id.widget_times,
                journey?.let { "${it.departure.hhmm()} → ${it.arrival.hhmm()}" } ?: "—",
            )
            val first = journey?.transitLegs?.firstOrNull()
            views.setTextViewText(
                R.id.widget_detail,
                listOfNotNull(
                    first?.lineName,
                    first?.departurePlatform?.let { s.platformLabel(first.mode, it) },
                    journey?.maxDelayMin?.takeIf { it > 0 }?.let { "+$it min" },
                ).joinToString(" · "),
            )
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            return views
        }
    }
}
