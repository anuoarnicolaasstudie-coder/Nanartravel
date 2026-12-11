package nl.nanartravel.app.data.repository

import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TrainDetails

enum class DataSourceStatus(val labelNl: String, val isLive: Boolean) {
    LIVE_NS("Live NS", true),

    /** Live data from another source than NS, such as Transitous for regional buses. */
    LIVE_OTHER("Live", true),

    /** No answer yet for this route or station. */
    LOADING("", false),

    /** The sources could not be reached. Any results are from before the connection was lost. */
    OFFLINE("", false),
}

/**
 * Source of transit data. [LiveTransitRepository] in the app. [nl.nanartravel.app.data.mock.MockTransitRepository]
 * is sample data for tests and previews only, and must never reach a traveller.
 */
interface TransitRepository {
    val stations: List<Station>
    val boardStations: List<Station>
    val dataRefreshEvents: StateFlow<Long>
        get() = DefaultRefreshEvents

    fun station(id: String): Station?

    /** Searches Dutch train stations and regional bus/tram/metro stops across the Netherlands. */
    suspend fun searchStations(query: String): List<Station> =
        if (query.isBlank()) {
            stations
        } else {
            stations.filter {
                it.name.contains(query, ignoreCase = true) ||
                    it.shortName.contains(query, ignoreCase = true)
            }
        }

    fun planJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions = JourneyOptions.Default,
    ): List<Journey>

    fun departures(stationId: String, now: LocalDateTime, limit: Int = 25): List<Departure>

    fun arrivals(stationId: String, now: LocalDateTime, limit: Int = 25): List<Departure> =
        departures(stationId, now, limit)

    /** The first viable journey still to leave (preferring non-cancelled, non-missed connections). */
    fun nextJourney(fromId: String, toId: String, now: LocalDateTime): Journey? {
        val upcoming = planJourneys(fromId, toId, now, TimeMode.DEPART).filter { !it.isDeparted(now) }
        return upcoming.firstOrNull { !it.isCancelled && !it.hasMissedConnection } ?: upcoming.firstOrNull()
    }

    /**
     * [planJourneys], [departures], [arrivals] and [nextJourney] never wait: they give what is known now, on any
     * thread, and a live source starts loading in the background and says so through [dataRefreshEvents]. That is
     * what a screen wants. The `fetch` functions below wait for the answer instead, for work that has no screen to
     * update later: a notification, the widget, a background check. Same results, same cache.
     */
    suspend fun fetchJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions = JourneyOptions.Default,
    ): List<Journey> = planJourneys(fromId, toId, time, mode, options)

    /**
     * Fresh-network journey fetch used when refreshing a specific displayed/active journey:
     * includes cancelled journeys and bypasses past-time bucketing so early-departed or newly
     * cancelled rides can still be matched and updated.
     */
    suspend fun fetchJourneysForRefresh(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions = JourneyOptions.Default,
    ): List<Journey> = fetchJourneys(fromId, toId, time, mode, options)

    suspend fun fetchDepartures(stationId: String, now: LocalDateTime, limit: Int = 25): List<Departure> =
        departures(stationId, now, limit)

    suspend fun fetchArrivals(stationId: String, now: LocalDateTime, limit: Int = 25): List<Departure> =
        arrivals(stationId, now, limit)

    /** The first viable journey still to leave, with fresh times. */
    suspend fun fetchNextJourney(fromId: String, toId: String, now: LocalDateTime): Journey? {
        val upcoming = fetchJourneys(fromId, toId, now, TimeMode.DEPART).filter { !it.isDeparted(now) }
        return upcoming.firstOrNull { !it.isCancelled && !it.hasMissedConnection } ?: upcoming.firstOrNull()
    }

    /**
     * True while the answer to exactly this search is on its way. An empty [planJourneys] then means "not known
     * yet" and not "nothing runs", so a caller should wait for [dataRefreshEvents] instead of searching further.
     */
    fun isLoadingJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions = JourneyOptions.Default,
    ): Boolean = false

    fun dataSourceForRoute(fromId: String, toId: String): DataSourceStatus = DataSourceStatus.OFFLINE
    fun dataSourceForStation(stationId: String): DataSourceStatus = DataSourceStatus.OFFLINE
    fun activeDisruptionDetails(): List<Disruption> = emptyList()
    fun stationDisruptionDetails(station: Station): List<Disruption> =
        activeDisruptionDetails().filter { it.affectsStation(station) }

    /** Forces a fresh network reload of cached trips, departures, and disruptions. */
    suspend fun forceRefresh() {}

    /**
     * Makes the next journey search ask its source again instead of answering from the cache: for a refresh the
     * traveller asked for by hand. What was known stays until the new answer is in.
     */
    fun expireJourneys() {}

    /** Makes the next departure/arrival board lookup ask its source again instead of answering from the cache. */
    fun expireDepartures() {}

    /** Registers a dynamically discovered stop or GPS station so `station(id)` resolves it. */
    fun registerDynamicStation(station: Station) {}

    /** Loads upcoming stops (and carriage info when available) for a tapped departure. */
    suspend fun departureRouteDetails(departure: Departure): TrainDetails? = null
}

private val DefaultRefreshEvents = MutableStateFlow(0L)
