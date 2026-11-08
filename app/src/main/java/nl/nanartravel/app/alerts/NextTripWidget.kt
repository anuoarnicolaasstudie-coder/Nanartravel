package nl.nanartravel.app.alerts

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.R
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
        /** Redraws every placed widget. Needs the network, so call it off the main thread. */
        suspend fun update(context: Context, container: AppContainer) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextTripWidget::class.java))
            if (ids.isEmpty()) return
            val s = stringsFor(container.settings.language.value)
            val routes = container.savedRoutes.routes.first()
            val route = routes.firstOrNull { it.pinned } ?: routes.firstOrNull()
            val journey = route?.let { r ->
                withContext(Dispatchers.IO) { container.transit.nextJourney(r.from.id, r.to.id, LocalDateTime.now()) }
            }
            val views = RemoteViews(context.packageName, R.layout.widget_next_trip)
            views.setTextViewText(R.id.widget_route, route?.label ?: s.noSavedRoutesTitle)
            val first = journey?.transitLegs?.firstOrNull()
            views.setTextViewText(
                R.id.widget_times,
                journey?.let { "${it.departure.hhmm()} → ${it.arrival.hhmm()}" } ?: "—",
            )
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
            manager.updateAppWidget(ids, views)
        }
    }
}
