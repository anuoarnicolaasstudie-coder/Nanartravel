package nl.nanartravel.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.hhmm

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

        /** How long a board is reused for while rows leave, as long as enough are left. */
        private const val REUSE_MS = 10 * 60_000L
        private const val MIN_ROWS_LEFT = 3
        private const val FETCH_LIMIT = 12

        /** Redraws every placed widget. [force] is the refresh button: it skips the widget's own memory. */
        suspend fun update(context: Context, container: AppContainer, force: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DeparturesWidget::class.java))
            if (ids.isEmpty()) return
            val s = stringsFor(container.settings.language.value)
            val theme = WidgetTheme.of(context, container.settings.themeMode.value)
            fun draw(state: BoardState) = ids.forEach { id ->
                manager.updateAppWidget(
                    id,
                    WidgetKit.responsive(manager, id, BoardViews.SIZES) { size -> BoardViews.render(context, s, theme, state, size) },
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
            val now = LocalDateTime.now()
            val nowMs = System.currentTimeMillis()
            val kept = memory?.takeIf { !force && it.stationId == station.id && nowMs - it.fetchedAtMs < REUSE_MS }
            val left = kept?.departures?.filterNot { it.actualTime.isBefore(now) }
            val (departures, fetchedAtMs) = if (left != null && left.size >= MIN_ROWS_LEFT) {
                left to kept.fetchedAtMs
            } else {
                val fetched = container.transit.fetchDepartures(station.id, now, FETCH_LIMIT)
                if (fetched.isNotEmpty()) memory = Memory(station.id, nowMs, fetched)
                fetched to nowMs
            }
            val offline = departures.isEmpty() &&
                container.transit.dataSourceForStation(station.id) == DataSourceStatus.OFFLINE
            val updatedAt = Instant.ofEpochMilli(fetchedAtMs).atZone(ZoneId.systemDefault()).toLocalDateTime().hhmm()
            draw(BoardState.Ready(station, departures, updatedAt, offline))
            // Redraw when the top row has left, but not more than once a minute.
            val next = departures.firstOrNull()?.actualTime?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
            if (next != null) WidgetKit.scheduleRedraw(context, Widgets.REDRAW_BOARD, maxOf(next + 30_000L, nowMs + 60_000L))
        }
    }
}
