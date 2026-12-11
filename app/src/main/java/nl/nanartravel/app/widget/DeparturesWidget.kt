package nl.nanartravel.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import java.time.LocalDateTime
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.hhmm
import nl.nanartravel.app.util.nlDateTimeFromEpochMillis
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.toNlEpochMillis

/** Home screen widget: the next departures from the station last opened on the Departures tab. */
class DeparturesWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        Widgets.async(this, context) { update(context, it) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        Widgets.async(this, context) { update(context, it) }

    override fun onDisabled(context: Context) {
        WidgetKit.cancelRedraw(context, Widgets.REDRAW_BOARD)
        memory = null
    }

    companion object {
        /** The last answer, so a row that leaves is dropped without asking the network again. */
        private class Memory(val stationId: String, val fetchedAtMs: Long, val departures: List<Departure>)

        @Volatile
        private var memory: Memory? = null

        /** How long a board is reused for while rows leave, capped at 2 min so live delays stay fresh. */
        internal const val REUSE_MS = 2 * 60_000L
        private const val NEAR_DEPARTURE_WINDOW_MS = 15 * 60_000L
        private const val MIN_ROWS_LEFT = 3
        private const val FETCH_LIMIT = 12

        internal fun nextBoardRedrawAtMs(nextDeparture: LocalDateTime, nowMs: Long): Long {
            val leavesMs = nextDeparture.toNlEpochMillis()
            val targetMs = if (leavesMs - nowMs > NEAR_DEPARTURE_WINDOW_MS) {
                leavesMs - NEAR_DEPARTURE_WINDOW_MS
            } else {
                minOf(leavesMs + 30_000L, nowMs + REUSE_MS)
            }
            return maxOf(targetMs, nowMs + 60_000L)
        }

        /** Redraws every placed widget. [force] is the refresh button: it skips the widget's own memory. */
        suspend fun update(context: Context, container: AppContainer, force: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DeparturesWidget::class.java))
            if (ids.isEmpty()) return
            val s = stringsFor(container.settings.language.value)
            val theme = WidgetTheme.of(context, container.settings.appearanceMode.value)
            fun draw(state: BoardState) = ids.forEach { id ->
                manager.updateAppWidget(
                    id,
                    WidgetKit.responsive(BoardViews.SIZES) { size -> BoardViews.render(context, s, theme, state, size) },
                )
            }
            // The board Departures opens on: the last one chosen, else its first built-in station.
            val station = container.settings.boardStationJson.value?.let(JourneyCodec::decodeStation)
                ?: container.transit.boardStations.firstOrNull()
            if (station == null) {
                WidgetKit.cancelRedraw(context, Widgets.REDRAW_BOARD)
                return draw(BoardState.NoStation)
            }
            if (container.transit.station(station.id) == null) container.transit.registerDynamicStation(station)
            val now = nlNow()
            val nowMs = System.currentTimeMillis()
            val kept = memory?.takeIf { !force && it.stationId == station.id && nowMs - it.fetchedAtMs < REUSE_MS }
            val left = kept?.departures?.filterNot { it.departed || it.actualTime.isBefore(now) }
            val (departures, fetchedAtMs) = if (left != null && left.size >= MIN_ROWS_LEFT) {
                left to kept.fetchedAtMs
            } else {
                if (force) container.transit.expireDepartures()
                val fetched = container.transit.fetchDepartures(station.id, now, FETCH_LIMIT)
                    .filterNot { it.departed || it.actualTime.isBefore(now) }
                if (fetched.isNotEmpty()) memory = Memory(station.id, nowMs, fetched)
                fetched to nowMs
            }
            val offline = departures.isEmpty() &&
                container.transit.dataSourceForStation(station.id) == DataSourceStatus.OFFLINE
            val updatedAt = nlDateTimeFromEpochMillis(fetchedAtMs).hhmm()
            draw(BoardState.Ready(station, departures, updatedAt, offline))
            // Redraw when the top row has left or every 2 min while a departure is imminent.
            val nextDeparture = departures.firstOrNull()?.actualTime
            if (nextDeparture != null) {
                WidgetKit.scheduleRedraw(context, Widgets.REDRAW_BOARD, nextBoardRedrawAtMs(nextDeparture, nowMs))
            }
        }
    }
}
