package nl.nanartravel.app.widget

import android.appwidget.AppWidgetManager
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
        val modeFilter: BoardModeFilter = BoardModeFilter.ALL,
        val pinnedStationJson: String? = null,
    ) : BoardState
}

internal object BoardViews {
    private const val CHROME_DP = 56f
    private const val ROW_DP = 36f

    val COMPACT_2X2 = SizeF(140f, 110f)
    val COMPACT_4X1 = SizeF(250f, 48f)

    /** 2D responsive size classes: 2x2 square, 4x1 bar, plus 4x2..4x5 row-matched boards. */
    val SIZES: List<SizeF> = listOf(COMPACT_2X2, COMPACT_4X1) +
        (2..7).map { rows -> SizeF(250f, CHROME_DP + rows * ROW_DP) }

    private fun isCompact(size: SizeF): Boolean = size == COMPACT_2X2 || size == COMPACT_4X1

    private fun rowsFor(size: SizeF): Int = when (size) {
        COMPACT_4X1 -> 1
        COMPACT_2X2 -> 2
        else -> ((size.height - CHROME_DP) / ROW_DP).toInt().coerceIn(2, 7)
    }

    fun render(
        context: Context,
        s: AppStrings,
        theme: WidgetTheme,
        state: BoardState,
        size: SizeF,
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    ): RemoteViews {
        val compact = isCompact(size)
        val layoutRes = if (compact) R.layout.widget_board_compact else R.layout.widget_board
        val views = RemoteViews(context.packageName, layoutRes)
        theme.card(views)
        theme.text(views, R.id.board_station) { it.primary }
        if (!compact) theme.text(views, R.id.board_updated) { it.tertiary }
        theme.text(views, R.id.board_empty) { it.secondary }
        theme.tint(views, R.id.board_icon) { it.accent }
        theme.tint(views, R.id.board_refresh) { it.secondary }
        views.setContentDescription(R.id.board_refresh, s.widget.refresh)
        WidgetKit.setClick(
            views,
            R.id.board_refresh,
            WidgetKit.widgetActionIntent(context, Widgets.REFRESH_BOARD, appWidgetId),
        )

        val pinnedJson = (state as? BoardState.Ready)?.pinnedStationJson
        WidgetKit.setClick(
            views,
            android.R.id.background,
            WidgetKit.openApp(context, appWidgetId, slot = 2) {
                putExtra(MainActivity.EXTRA_TAB, "DEPARTURES")
                if (!pinnedJson.isNullOrBlank()) putExtra(MainActivity.EXTRA_BOARD_STATION, pinnedJson)
            },
        )

        views.removeAllViews(R.id.board_rows)
        if (state !is BoardState.Ready) {
            views.setTextViewText(R.id.board_station, s.tabDepartures)
            views.setViewVisibility(R.id.board_refresh, View.GONE)
            views.setViewVisibility(R.id.board_mode_pill, View.GONE)
            return empty(views, s.widget.chooseStationHint)
        }

        views.setViewVisibility(R.id.board_refresh, View.VISIBLE)
        views.setTextViewText(R.id.board_station, state.station.shortName)
        if (!compact) views.setTextViewText(R.id.board_updated, state.updatedAt)

        val filterLabel = when (state.modeFilter) {
            BoardModeFilter.ALL -> null
            BoardModeFilter.TRAIN_ONLY -> s.widget.modeTrainOnly
            BoardModeFilter.LOCAL_TRANSIT -> s.widget.modeLocalOnly
        }
        if (filterLabel != null) {
            views.setViewVisibility(R.id.board_mode_pill, View.VISIBLE)
            views.setTextViewText(R.id.board_mode_pill, filterLabel)
            theme.chip(views, R.id.board_mode_pill)
            theme.text(views, R.id.board_mode_pill) { it.secondary }
        } else {
            views.setViewVisibility(R.id.board_mode_pill, View.GONE)
        }

        val mode = state.departures.firstOrNull()?.mode ?: when (state.modeFilter) {
            BoardModeFilter.LOCAL_TRANSIT -> TransitMode.BUS
            else -> TransitMode.INTERCITY
        }
        views.setImageViewResource(R.id.board_icon, WidgetKit.modeIcon(mode))

        val shown = state.departures.take(rowsFor(size))
        shown.forEach { views.addView(R.id.board_rows, BoardRow.render(context, s, theme, it)) }
        if (shown.isEmpty()) {
            return empty(views, if (state.offline) s.widget.offline else s.noDeparturesTitle)
        }
        views.setViewVisibility(R.id.board_empty, View.GONE)
        return views
    }

    private fun empty(views: RemoteViews, text: String): RemoteViews {
        views.setViewVisibility(R.id.board_empty, View.VISIBLE)
        views.setTextViewText(R.id.board_empty, text)
        return views
    }
}

internal fun departureTime(departure: Departure): String = departure.actualTime.hhmm()
