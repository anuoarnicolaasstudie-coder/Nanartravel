package nl.nanartravel.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.hhmm
import nl.nanartravel.app.util.nlDateTimeFromEpochMillis
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.toNlEpochMillis

/** Home screen widget: live departures from a pinned station or the station last opened in Departures. */
class DeparturesWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        Widgets.async(this, context) { update(context, it, targetIds = ids) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        Widgets.async(this, context) { update(context, it, targetIds = intArrayOf(id)) }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = WidgetPreferences(context)
        appWidgetIds.forEach(prefs::remove)
        val remainingIds = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, DeparturesWidget::class.java))
        if (remainingIds.isEmpty()) {
            memoryByStation.clear()
        }
    }

    override fun onDisabled(context: Context) {
        WidgetKit.cancelRedraw(context, Widgets.REDRAW_BOARD)
        memoryByStation.clear()
    }

    companion object {
        /** The last answer per station, so rows that leave are dropped without re-querying immediately. */
        private class Memory(val fetchedAtMs: Long, val departures: List<Departure>)

        private val memoryByStation = ConcurrentHashMap<String, Memory>()

        /** How long a board is reused for while rows leave, capped at 2 min so live delays stay fresh. */
        internal const val REUSE_MS = 2 * 60_000L
        private const val NEAR_DEPARTURE_WINDOW_MS = 15 * 60_000L
        private const val MIN_ROWS_LEFT = 3
        private const val FETCH_LIMIT = 20

        internal fun nextBoardRedrawAtMs(nextDeparture: LocalDateTime, nowMs: Long): Long {
            val leavesMs = nextDeparture.toNlEpochMillis()
            val targetMs = if (leavesMs - nowMs > NEAR_DEPARTURE_WINDOW_MS) {
                leavesMs - NEAR_DEPARTURE_WINDOW_MS
            } else {
                minOf(leavesMs + 30_000L, nowMs + REUSE_MS)
            }
            return maxOf(targetMs, nowMs + 60_000L)
        }

        /** Redraws placed widgets ([targetIds], or all). [force] skips widget memory and expires departure cache. */
        suspend fun update(
            context: Context,
            container: AppContainer,
            targetIds: IntArray? = null,
            force: Boolean = false,
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val allIds = manager.getAppWidgetIds(ComponentName(context, DeparturesWidget::class.java))
            if (allIds.isEmpty()) return
            val idsToDraw = if (targetIds != null && targetIds.isNotEmpty()) {
                val active = allIds.toSet()
                targetIds.filter { it in active }.toIntArray().takeIf { it.isNotEmpty() } ?: allIds
            } else {
                allIds
            }

            val s = stringsFor(container.settings.language.value)
            val appAppearance = container.settings.appearanceMode.value
            val appGlassStyle = container.settings.glassThemeStyle.value
            val prefs = WidgetPreferences(context)
            val defaultStation: Station? = container.settings.boardStationJson.value?.let(JourneyCodec::decodeStation)
                ?: container.transit.boardStations.firstOrNull()

            if (force) container.transit.expireDepartures()

            val now = nlNow()
            val nowMs = System.currentTimeMillis()
            data class FetchedBoard(val departures: List<Departure>, val fetchedAtMs: Long, val offline: Boolean)
            val fetchedByStation = HashMap<String, FetchedBoard>()
            var soonestDeparture: LocalDateTime? = null
            var anyStationResolved = false

            idsToDraw.forEach { id ->
                val cfg = prefs.boardConfig(id)
                val pinnedJson = cfg.stationJson
                val station = pinnedJson?.let(JourneyCodec::decodeStation) ?: defaultStation
                val theme = WidgetTheme.of(
                    context = context,
                    appAppearance = appAppearance,
                    appGlassStyle = appGlassStyle,
                    appearanceOverride = cfg.appearanceOverride,
                    glassStyleOverride = cfg.glassStyleOverride,
                    useBlurGlass = cfg.useBlurGlass,
                    opacityPercent = cfg.opacityPercent,
                )

                if (station == null) {
                    manager.updateAppWidget(
                        id,
                        WidgetKit.responsive(BoardViews.SIZES) { size ->
                            BoardViews.render(context, s, theme, BoardState.NoStation, size, id)
                        },
                    )
                    return@forEach
                }

                anyStationResolved = true
                val board = fetchedByStation.getOrPut(station.id) {
                    if (container.transit.station(station.id) == null) container.transit.registerDynamicStation(station)
                    val kept = memoryByStation[station.id]?.takeIf { !force && nowMs - it.fetchedAtMs < REUSE_MS }
                    val left = kept?.departures?.filterNot { it.departed || it.actualTime.isBefore(now) }
                    val (departures, fetchedAtMs) = if (left != null && left.size >= MIN_ROWS_LEFT) {
                        left to kept.fetchedAtMs
                    } else {
                        val fetched = container.transit.fetchDepartures(station.id, now, FETCH_LIMIT)
                            .filterNot { it.departed || it.actualTime.isBefore(now) }
                        if (fetched.isNotEmpty()) memoryByStation[station.id] = Memory(nowMs, fetched)
                        fetched to nowMs
                    }
                    val offline = departures.isEmpty() &&
                        container.transit.dataSourceForStation(station.id) == DataSourceStatus.OFFLINE
                    FetchedBoard(departures, fetchedAtMs, offline)
                }

                val filtered = board.departures.filter { cfg.modeFilter.matches(it.mode) }
                val updatedAt = nlDateTimeFromEpochMillis(board.fetchedAtMs).hhmm()
                val topDeparture = filtered.firstOrNull()?.actualTime
                if (topDeparture != null && (soonestDeparture == null || topDeparture.isBefore(soonestDeparture))) {
                    soonestDeparture = topDeparture
                }

                val state = BoardState.Ready(
                    station = station,
                    departures = filtered,
                    updatedAt = updatedAt,
                    offline = board.offline && filtered.isEmpty(),
                    modeFilter = cfg.modeFilter,
                    pinnedStationJson = pinnedJson,
                )
                manager.updateAppWidget(
                    id,
                    WidgetKit.responsive(BoardViews.SIZES) { size ->
                        BoardViews.render(context, s, theme, state, size, id)
                    },
                )
            }

            val nextDeparture = soonestDeparture
            if (nextDeparture != null) {
                WidgetKit.scheduleRedraw(context, Widgets.REDRAW_BOARD, nextBoardRedrawAtMs(nextDeparture, nowMs))
            } else if (!anyStationResolved) {
                WidgetKit.cancelRedraw(context, Widgets.REDRAW_BOARD)
            }
        }
    }
}
