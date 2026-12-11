package nl.nanartravel.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.R
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.SavedRoute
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
        delay > nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES -> NextTripStatusDisplay(s.widget.delay(delay), WidgetTone.RED, showWhenSmall = true)
        delay > 0 -> NextTripStatusDisplay(s.widget.delay(delay), WidgetTone.AMBER, showWhenSmall = true)
        !hasRealTime -> NextTripStatusDisplay(s.liquid.scheduledOnlyLabel, WidgetTone.SECONDARY, showWhenSmall = true)
        else -> NextTripStatusDisplay(s.onTime, WidgetTone.GREEN, showWhenSmall = false)
    }
}

/** 5-tier One UI responsive size buckets for [nl.nanartravel.app.alerts.NextTripWidget]. */
internal enum class TripSizeClass(val size: SizeF, val layoutRes: Int) {
    PILL_2X1(SizeF(110f, 40f), R.layout.widget_trip_pill),
    SQUARE_2X2(SizeF(140f, 110f), R.layout.widget_trip_small),
    BAR_4X1(SizeF(250f, 48f), R.layout.widget_trip_bar),
    CARD_4X2(SizeF(250f, 110f), R.layout.widget_trip_large),
    EXPANDED_4X4(SizeF(250f, 220f), R.layout.widget_trip_expanded),
    ;

    val hasLegs: Boolean get() = this == CARD_4X2 || this == EXPANDED_4X4
    val hasSwapButton: Boolean get() = this != PILL_2X1
    val hasRefreshButton: Boolean get() = this == BAR_4X1 || this == CARD_4X2 || this == EXPANDED_4X4
    val showRangeTimes: Boolean get() = this == BAR_4X1 || this == CARD_4X2 || this == EXPANDED_4X4
    val showStatusChip: Boolean get() = this == CARD_4X2 || this == EXPANDED_4X4

    companion object {
        fun from(size: SizeF): TripSizeClass = entries.firstOrNull { it.size == size } ?: CARD_4X2
    }
}

/** What the Next trip widget knows. */
internal sealed interface TripState {
    data object NoRoute : TripState
    data class Waiting(val route: SavedRoute, val reversed: Boolean = false) : TripState
    data class Missing(val route: SavedRoute, val offline: Boolean, val reversed: Boolean = false) : TripState
    data class Ready(
        val route: SavedRoute,
        val journey: Journey,
        val alternatives: List<Journey> = emptyList(),
        val reversed: Boolean = false,
        val showLeaveAt: Boolean = true,
    ) : TripState
}

internal object NextTripViews {
    val SMALL = TripSizeClass.PILL_2X1.size
    val LARGE = TripSizeClass.CARD_4X2.size
    val SIZES: List<SizeF> = TripSizeClass.entries.map { it.size }

    fun render(
        context: Context,
        s: AppStrings,
        theme: WidgetTheme,
        state: TripState,
        size: SizeF,
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    ): RemoteViews {
        val tier = TripSizeClass.from(size)
        val views = RemoteViews(context.packageName, tier.layoutRes)
        theme.card(views)
        theme.text(views, R.id.trip_route) { it.secondary }
        theme.text(views, R.id.trip_times) { it.primary }
        theme.text(views, R.id.trip_detail) { it.accent }
        if (tier.hasLegs) theme.text(views, R.id.trip_duration) { it.tertiary }

        val (route, reversed) = when (state) {
            TripState.NoRoute -> null to false
            is TripState.Waiting -> state.route to state.reversed
            is TripState.Missing -> state.route to state.reversed
            is TripState.Ready -> state.route to state.reversed
        }

        views.setTextViewText(
            R.id.trip_route,
            route?.let { effectiveRouteLabel(it, reversed) } ?: s.widget.saveRouteHint,
        )
        views.setTextViewText(R.id.trip_times, "—")
        views.setTextViewText(R.id.trip_detail, "")

        if (tier.hasSwapButton) {
            if (route != null) {
                views.setViewVisibility(R.id.trip_swap, View.VISIBLE)
                theme.tint(views, R.id.trip_swap) { it.secondary }
                views.setContentDescription(R.id.trip_swap, s.widget.swapDirection)
                WidgetKit.setClick(
                    views,
                    R.id.trip_swap,
                    WidgetKit.widgetActionIntent(context, Widgets.FLIP_TRIP, appWidgetId),
                )
            } else {
                views.setViewVisibility(R.id.trip_swap, View.GONE)
            }
        }
        if (tier.hasRefreshButton) {
            if (route != null) {
                views.setViewVisibility(R.id.trip_refresh, View.VISIBLE)
                theme.tint(views, R.id.trip_refresh) { it.secondary }
                views.setContentDescription(R.id.trip_refresh, s.widget.refresh)
                WidgetKit.setClick(
                    views,
                    R.id.trip_refresh,
                    WidgetKit.widgetActionIntent(context, Widgets.REFRESH_TRIP, appWidgetId),
                )
            } else {
                views.setViewVisibility(R.id.trip_refresh, View.GONE)
            }
        }

        when (state) {
            is TripState.Ready -> fill(context, s, theme, views, state, tier)
            is TripState.Missing ->
                views.setTextViewText(R.id.trip_detail, if (state.offline) s.widget.offline else s.widget.noJourney)
            else -> Unit
        }

        val rootIntent = when {
            route == null -> WidgetKit.openApp(context, appWidgetId, slot = 0) {
                putExtra(MainActivity.EXTRA_TAB, "SAVED")
            }
            reversed -> WidgetKit.openApp(context, appWidgetId, slot = 1) {
                putExtra(MainActivity.EXTRA_PLAN_FROM, JourneyCodec.encodeStation(route.to))
                putExtra(MainActivity.EXTRA_PLAN_TO, JourneyCodec.encodeStation(route.from))
            }
            else -> WidgetKit.openApp(context, appWidgetId, slot = 1) {
                putExtra(MainActivity.EXTRA_SAVED_ROUTE_ID, route.id)
            }
        }
        WidgetKit.setClick(views, android.R.id.background, rootIntent)
        return views
    }

    private fun fill(
        context: Context,
        s: AppStrings,
        theme: WidgetTheme,
        views: RemoteViews,
        state: TripState.Ready,
        tier: TripSizeClass,
    ) {
        val journey = state.journey
        val first = journey.transitLegs.firstOrNull()
        val today = nlNow().toLocalDate()
        val day = journey.departure.toLocalDate().takeIf { it != today }?.let { s.relativeDate(it, today) }
        views.setTextViewText(
            R.id.trip_times,
            if (tier.showRangeTimes) "${journey.departure.hhmm()} → ${journey.arrival.hhmm()}" else journey.departure.hhmm(),
        )
        val status = nextTripStatus(journey, s)
        if (status.showWhenSmall || tier.showStatusChip) {
            views.setViewVisibility(R.id.trip_status, View.VISIBLE)
            views.setTextViewText(R.id.trip_status, status.text)
            theme.text(views, R.id.trip_status) { it.colorFor(status.tone) }
            if (tier.showStatusChip) theme.chip(views, R.id.trip_status)
        } else {
            views.setViewVisibility(R.id.trip_status, View.GONE)
        }
        val platform = first?.departurePlatform?.let { s.platformLabel(first.mode, it) }
        val leave = if (state.showLeaveAt) {
            journey.firstMile?.let { s.widget.leaveAt(journey.departure.hhmm()) }
        } else {
            null
        }
        val detail = when (tier) {
            TripSizeClass.CARD_4X2, TripSizeClass.EXPANDED_4X4 -> listOfNotNull(day, platform, leave)
            TripSizeClass.BAR_4X1 -> listOfNotNull(day, first?.let(s::lineName), platform, leave)
            TripSizeClass.SQUARE_2X2, TripSizeClass.PILL_2X1 -> listOfNotNull(day, first?.let(s::lineName), platform)
        }
        views.setTextViewText(R.id.trip_detail, detail.joinToString(" · "))
        if (first?.departurePlatformChanged == true) theme.text(views, R.id.trip_detail) { it.amber }

        if (tier.hasLegs) {
            NextTripLegs.fill(context, s, theme, views, journey)
            views.setTextViewText(R.id.trip_duration, s.duration(journey.durationMin))
        }
        if (tier == TripSizeClass.EXPANDED_4X4) {
            fillAlternatives(context, s, theme, views, state.alternatives)
        }
    }

    private fun fillAlternatives(
        context: Context,
        s: AppStrings,
        theme: WidgetTheme,
        views: RemoteViews,
        alternatives: List<Journey>,
    ) {
        views.removeAllViews(R.id.trip_alternatives)
        if (alternatives.isEmpty()) {
            views.setViewVisibility(R.id.trip_alt_divider, View.GONE)
            views.setViewVisibility(R.id.trip_alt_header, View.GONE)
            return
        }
        views.setViewVisibility(R.id.trip_alt_divider, View.VISIBLE)
        views.setViewVisibility(R.id.trip_alt_header, View.VISIBLE)
        views.setTextViewText(R.id.trip_alt_header, s.widget.nextDepartures)
        theme.text(views, R.id.trip_alt_header) { it.tertiary }

        alternatives.take(MAX_ALTERNATIVES).forEach { alt ->
            val row = RemoteViews(context.packageName, R.layout.widget_trip_alt_row)
            row.setTextViewText(R.id.alt_times, "${alt.departure.hhmm()} → ${alt.arrival.hhmm()}")
            theme.text(row, R.id.alt_times) { it.primary }

            val legsText = alt.transitLegs.joinToString(" › ") { s.lineName(it) }
                .ifBlank { s.duration(alt.durationMin) }
            row.setTextViewText(R.id.alt_legs, legsText)
            theme.text(row, R.id.alt_legs) { it.secondary }

            val altStatus = nextTripStatus(alt, s)
            if (altStatus.showWhenSmall) {
                row.setViewVisibility(R.id.alt_status, View.VISIBLE)
                row.setTextViewText(R.id.alt_status, altStatus.text)
                theme.text(row, R.id.alt_status) { it.colorFor(altStatus.tone) }
            } else {
                row.setViewVisibility(R.id.alt_status, View.GONE)
            }

            val platform = alt.transitLegs.firstOrNull()?.departurePlatform?.takeIf { it.isNotBlank() && it != "—" }
            if (platform != null) {
                row.setViewVisibility(R.id.alt_platform, View.VISIBLE)
                row.setTextViewText(R.id.alt_platform, platform)
                theme.chip(row, R.id.alt_platform)
                theme.text(row, R.id.alt_platform) { it.secondary }
            } else {
                row.setViewVisibility(R.id.alt_platform, View.GONE)
            }
            views.addView(R.id.trip_alternatives, row)
        }
    }

    private const val MAX_ALTERNATIVES = 2
}
