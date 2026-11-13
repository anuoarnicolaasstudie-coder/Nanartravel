package nl.nanartravel.app.widget

import android.content.Context
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.widget
import nl.nanartravel.app.util.hhmm

/** What the Departures widget knows. [updatedAt] is when the times were fetched, shown so old times look old. */
internal sealed interface BoardState {
    data object NoStation : BoardState
    data class Ready(
        val station: Station,
        val departures: List<Departure>,
        val updatedAt: String,
        val offline: Boolean,
    ) : BoardState
}

internal object BoardViews {
    private const val CHROME_DP = 56f
    private const val ROW_DP = 36f

    /** One size class per number of rows that fits, from one to six. */
    val SIZES: List<SizeF> = (1..6).map { rows -> SizeF(180f, CHROME_DP + rows * ROW_DP) }

    private fun rowsFor(size: SizeF): Int = ((size.height - CHROME_DP) / ROW_DP).toInt().coerceIn(1, 6)

    fun render(context: Context, s: AppStrings, theme: WidgetTheme, state: BoardState, size: SizeF): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_board)
        theme.card(views)
        theme.text(views, R.id.board_station) { it.primary }
        theme.text(views, R.id.board_updated) { it.tertiary }
        theme.text(views, R.id.board_empty) { it.secondary }
        theme.tint(views, R.id.board_icon) { it.accent }
        theme.tint(views, R.id.board_refresh) { it.secondary }
        views.setContentDescription(R.id.board_refresh, s.widget.refresh)
        WidgetKit.setClick(views, R.id.board_refresh, WidgetKit.redrawIntent(context, Widgets.REFRESH_BOARD))
        WidgetKit.setClick(
            views,
            android.R.id.background,
            WidgetKit.openApp(context, 12) { putExtra(MainActivity.EXTRA_TAB, "DEPARTURES") },
        )
        views.removeAllViews(R.id.board_rows)
        if (state !is BoardState.Ready) {
            views.setTextViewText(R.id.board_station, s.tabDepartures)
            views.setViewVisibility(R.id.board_refresh, View.GONE)
            return empty(views, s.widget.chooseStationHint)
        }
        views.setTextViewText(R.id.board_station, state.station.shortName)
        views.setTextViewText(R.id.board_updated, state.updatedAt)
        val mode = state.departures.firstOrNull()?.mode ?: TransitMode.INTERCITY
        views.setImageViewResource(R.id.board_icon, WidgetKit.modeIcon(mode))
        val shown = state.departures.take(rowsFor(size))
        shown.forEach { views.addView(R.id.board_rows, BoardRow.render(context, s, theme, it)) }
        if (shown.isEmpty()) return empty(views, if (state.offline) s.widget.offline else s.noDeparturesTitle)
        return views
    }

    private fun empty(views: RemoteViews, text: String): RemoteViews {
        views.setViewVisibility(R.id.board_empty, View.VISIBLE)
        views.setTextViewText(R.id.board_empty, text)
        return views
    }
}

internal fun departureTime(departure: Departure): String = departure.plannedTime.hhmm()
