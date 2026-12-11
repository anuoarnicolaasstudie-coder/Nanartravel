package nl.nanartravel.app.widget

import android.content.Context
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.lineName
import nl.nanartravel.app.ui.i18n.liquid
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.i18n.relativeDate
import nl.nanartravel.app.ui.i18n.widget
import nl.nanartravel.app.util.hhmm
import nl.nanartravel.app.util.nlNow

internal data class NextTripStatusDisplay(
    val text: String,
    val tone: WidgetTone,
    val showWhenSmall: Boolean,
)

internal fun nextTripStatus(journey: Journey, s: AppStrings): NextTripStatusDisplay {
    val delay = journey.effectiveDelayMin
    val cancelled = journey.isCancelled
    val missed = journey.hasMissedConnection
    val hasRealTime = journey.hasRealTime
    return when {
        cancelled -> NextTripStatusDisplay(s.cancelledLabel, WidgetTone.RED, showWhenSmall = true)
        missed -> NextTripStatusDisplay(s.missedConnection, WidgetTone.RED, showWhenSmall = true)
        delay < 0 -> NextTripStatusDisplay(s.widget.delay(delay), WidgetTone.RED, showWhenSmall = true)
        delay > MINOR_DELAY_MINUTES -> NextTripStatusDisplay(s.widget.delay(delay), WidgetTone.RED, showWhenSmall = true)
        delay > 0 -> NextTripStatusDisplay(s.widget.delay(delay), WidgetTone.AMBER, showWhenSmall = true)
        !hasRealTime -> NextTripStatusDisplay(s.liquid.scheduledOnlyLabel, WidgetTone.SECONDARY, showWhenSmall = true)
        else -> NextTripStatusDisplay(s.onTime, WidgetTone.GREEN, showWhenSmall = false)
    }
}

/** What the Next trip widget knows. */
internal sealed interface TripState {
    data object NoRoute : TripState
    data class Waiting(val route: SavedRoute) : TripState
    data class Missing(val route: SavedRoute, val offline: Boolean) : TripState
    data class Ready(val route: SavedRoute, val journey: Journey) : TripState
}

internal object NextTripViews {
    val SMALL = SizeF(110f, 40f)
    val LARGE = SizeF(200f, 100f)

    fun render(context: Context, s: AppStrings, theme: WidgetTheme, state: TripState, size: SizeF): RemoteViews {
        val large = size == LARGE
        val views = RemoteViews(context.packageName, if (large) R.layout.widget_trip_large else R.layout.widget_trip_small)
        theme.card(views)
        theme.text(views, R.id.trip_route) { it.secondary }
        theme.text(views, R.id.trip_times) { it.primary }
        theme.text(views, R.id.trip_detail) { it.accent }
        if (large) theme.text(views, R.id.trip_duration) { it.tertiary }
        val route = when (state) {
            TripState.NoRoute -> null
            is TripState.Waiting -> state.route
            is TripState.Missing -> state.route
            is TripState.Ready -> state.route
        }
        views.setTextViewText(R.id.trip_route, route?.label ?: s.widget.saveRouteHint)
        views.setTextViewText(R.id.trip_times, "—")
        views.setTextViewText(R.id.trip_detail, "")
        when (state) {
            is TripState.Ready -> fill(context, s, theme, views, state.journey, large)
            is TripState.Missing ->
                views.setTextViewText(R.id.trip_detail, if (state.offline) s.widget.offline else s.widget.noJourney)
            else -> Unit
        }
        WidgetKit.setClick(
            views,
            android.R.id.background,
            if (route == null) WidgetKit.openApp(context, 10) { putExtra(MainActivity.EXTRA_TAB, "SAVED") }
            else WidgetKit.openApp(context, 11) { putExtra(MainActivity.EXTRA_SAVED_ROUTE_ID, route.id) },
        )
        return views
    }

    private fun fill(context: Context, s: AppStrings, theme: WidgetTheme, views: RemoteViews, journey: Journey, large: Boolean) {
        val first = journey.transitLegs.firstOrNull()
        val today = nlNow().toLocalDate()
        val day = journey.departure.toLocalDate().takeIf { it != today }?.let { s.relativeDate(it, today) }
        views.setTextViewText(
            R.id.trip_times,
            if (large) "${journey.departure.hhmm()} → ${journey.arrival.hhmm()}" else journey.departure.hhmm(),
        )
        val status = nextTripStatus(journey, s)
        if (status.showWhenSmall || large) {
            views.setViewVisibility(R.id.trip_status, View.VISIBLE)
            views.setTextViewText(R.id.trip_status, status.text)
            theme.text(views, R.id.trip_status) { it.colorFor(status.tone) }
            if (large) theme.chip(views, R.id.trip_status)
        } else {
            views.setViewVisibility(R.id.trip_status, View.GONE)
        }
        val platform = first?.departurePlatform?.let { s.platformLabel(first.mode, it) }
        val leave = journey.firstMile?.let { s.widget.leaveAt(journey.departure.hhmm()) }
        val detail = if (large) listOfNotNull(day, platform, leave) else listOfNotNull(day, first?.let(s::lineName), platform)
        views.setTextViewText(R.id.trip_detail, detail.joinToString(" · "))
        if (first?.departurePlatformChanged == true) theme.text(views, R.id.trip_detail) { it.amber }
        if (!large) return
        NextTripLegs.fill(context, s, theme, views, journey)
        views.setTextViewText(R.id.trip_duration, s.duration(journey.durationMin))
    }
}
