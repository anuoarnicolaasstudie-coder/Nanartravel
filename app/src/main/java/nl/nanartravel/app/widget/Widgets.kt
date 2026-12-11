package nl.nanartravel.app.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.alerts.NextTripWidget

/**
 * When the widgets are redrawn. None has a timer of its own (`updatePeriodMillis` is 0):
 * - the app redraws them when what they show changes: the pinned route, the board station, theme or language
 *   (`NanartravelApplication`), and at every app start;
 * - `TripCheckWorker` every 15 minutes with network, the only background refresh;
 * - a non-waking alarm when the shown trip or top departure has left ([WidgetKit.scheduleRedraw]);
 * - the on-widget refresh and return-trip flip buttons.
 */
object Widgets {
    const val REDRAW_TRIP = "nl.nanartravel.app.widget.REDRAW_TRIP"
    const val REDRAW_BOARD = "nl.nanartravel.app.widget.REDRAW_BOARD"
    const val REFRESH_TRIP = "nl.nanartravel.app.widget.REFRESH_TRIP"
    const val FLIP_TRIP = "nl.nanartravel.app.widget.FLIP_TRIP"
    const val REFRESH_BOARD = "nl.nanartravel.app.widget.REFRESH_BOARD"

    suspend fun updateAll(context: Context, container: AppContainer) {
        updateTrip(context, container)
        updateBoard(context, container)
    }

    suspend fun updateTrip(context: Context, container: AppContainer) =
        guarded("next trip") { NextTripWidget.update(context, container) }

    suspend fun updateBoard(context: Context, container: AppContainer) =
        guarded("departures") { DeparturesWidget.update(context, container) }

    /** Runs [block] for a broadcast, which then stays alive until the widget is drawn. */
    fun async(receiver: BroadcastReceiver, context: Context, block: suspend (AppContainer) -> Unit) {
        val container = (context.applicationContext as NanartravelApplication).container
        val pending = receiver.goAsync()
        container.appScope.launch {
            try {
                guarded("broadcast") { block(container) }
            } finally {
                pending.finish()
            }
        }
    }

    /** One widget failing must not keep the other from drawing. */
    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Widgets", "Could not draw the $what widget", e)
        }
    }
}

/** The widgets' alarms and on-widget action buttons (refresh & direction flip). */
class WidgetRedrawReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val targetIds = widgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }?.let { intArrayOf(it) }
        when (intent.action) {
            Widgets.REDRAW_TRIP -> Widgets.async(this, context) { NextTripWidget.update(context, it) }
            Widgets.REFRESH_TRIP -> Widgets.async(this, context) {
                NextTripWidget.update(context, it, targetIds = targetIds, force = true)
            }
            Widgets.FLIP_TRIP -> Widgets.async(this, context) { container ->
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    WidgetPreferences(context).toggleTripReversed(widgetId)
                    NextTripWidget.update(context, container, targetIds = intArrayOf(widgetId))
                } else {
                    NextTripWidget.update(context, container)
                }
            }
            Widgets.REDRAW_BOARD -> Widgets.async(this, context) { DeparturesWidget.update(context, it) }
            Widgets.REFRESH_BOARD -> Widgets.async(this, context) {
                DeparturesWidget.update(context, it, targetIds = targetIds, force = true)
            }
        }
    }
}
