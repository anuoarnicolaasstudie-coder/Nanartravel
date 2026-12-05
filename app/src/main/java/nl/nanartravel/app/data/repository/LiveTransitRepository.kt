package nl.nanartravel.app.data.repository

import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.model.stationNameKey
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.NsStationIndex
import nl.nanartravel.app.data.remote.OvApiService
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousMappers
import nl.nanartravel.app.data.remote.answersForTrainsOf
import nl.nanartravel.app.data.planning.withNsTrains

/**
 * Multimodal Dutch repository combining:
 * - Official NS Reisinformatie API (`api/v3/trips`, `api/v2/departures`, `api/v3/disruptions`)
 * - NDOV GTFS-RT via Transitous (`api/v1/plan`, `api/v1/geocode`, `api/v1/stoptimes`)
 * - OVapi (`http://v0.ovapi.nl/`) for regional stops
 *
 * Never shows made-up journeys: without an answer the lists stay empty and [dataSourceForRoute] tells why.
 * [catalog] only supplies the built-in list of stations.
 */
class LiveTransitRepository(
    private val nsApi: NsApiService = NsApiService.create(),
    private val transitousApi: TransitousApiService? = null,
    private val ovApi: OvApiService? = null,
    private val catalog: MockTransitRepository = MockTransitRepository(),
    private val apiKeyProvider: () -> String = { BuildConfig.NS_API_KEY },
    private val ioScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : TransitRepository {

    /** Stations the traveller actually chose. These show up in lists. */
    private val dynamicStations = ConcurrentHashMap<String, Station>()

    /** Everything a search returned, only so that [station] finds it again. */
    private val searchedStations = ConcurrentHashMap<String, Station>()

    override val stations: List<Station>
        get() = (catalog.stations + dynamicStations.values).distinctBy { it.id }

    override val boardStations: List<Station>
        get() = (catalog.boardStations + dynamicStations.values.filter { it.isTransitStop }.take(6)).distinctBy { it.id }

    private val _dataRefreshEvents = MutableStateFlow(0L)
    override val dataRefreshEvents: StateFlow<Long> = _dataRefreshEvents.asStateFlow()

    private data class CacheEntry<T>(val data: T, val fetchedAtMs: Long)
    private data class TripKey(
        val fromKey: String,
        val toKey: String,
        val minuteKey: String,
        val arrive: Boolean,
        val transferBufferMinutes: Int,
        val accessible: Boolean,
        val viaStationCode: String? = null,
        val travelClass: String? = null,
        val discount: String? = null,
        /**
         * Where the GPS position was, for a search from or to it. Its station id is always the same, so without this
         * a traveller who has moved would get the routes of where they were.
         */
        val gpsCell: String? = null,
        val stopsNearby: Boolean = false,
        val fewestTransfers: Boolean = false,
        val shortestTravelTime: Boolean = false,
        val leastWalking: Boolean = false,
    )

    /** A position rounded to about a hundred metres, so GPS jitter does not count as having moved. */
    private fun gpsCellOf(vararg ends: Station): String? =
        ends.filter { it.isCurrentLocation }
            .mapNotNull { it.location }
            .takeIf { it.isNotEmpty() }
            ?.joinToString("|") { "%.3f,%.3f".format(java.util.Locale.ROOT, it.lat, it.lng) }

    private val tripsCache = ConcurrentHashMap<TripKey, CacheEntry<List<Journey>>>()
    private val departuresCache = ConcurrentHashMap<String, CacheEntry<List<Departure>>>()
    private val arrivalsCache = ConcurrentHashMap<String, CacheEntry<List<Departure>>>()
    private val tripDetailsCache = ConcurrentHashMap<String, CacheEntry<TrainDetails?>>()
    private val inFlightTrips = ConcurrentHashMap<String, Deferred<List<Journey>?>>()
    private val inFlightBoards = ConcurrentHashMap<String, Deferred<List<Departure>?>>()
    private val inFlightDisruptions = ConcurrentHashMap<String, Deferred<Unit>>()
    private val inFlightNsIndex = AtomicReference<Deferred<NsStationIndex?>?>(null)
    private val routeLiveState = ConcurrentHashMap<String, DataSourceStatus>()
    private val stationLiveState = ConcurrentHashMap<String, DataSourceStatus>()

    @Volatile
    private var nsStationIndex: NsStationIndex? = null

    /** The last answer per search, whatever the minute: it bridges a refresh and a lost connection. */
    private val lastResults = ConcurrentHashMap<TripKey, RouteResults>()
    private data class RouteResults(val journeys: List<Journey>, val searchedFor: LocalDateTime)

    /** When a source last failed and consecutive failure count, for exponential backoff during outages. */
    private data class FailureState(val failedAtMs: Long, val attempts: Int)
    private val failures = ConcurrentHashMap<String, FailureState>()
    private val resolvedStopCodes = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedDisruptions: CacheEntry<List<Disruption>>? = null
    private val stationDisruptionsCache = ConcurrentHashMap<String, CacheEntry<List<Disruption>>>()

    override fun registerDynamicStation(station: Station) {
        val previous = dynamicStations[station.id]
        dynamicStations[station.id.lowercase()] = station
        dynamicStations[station.id] = station
        if (previous != station) _dataRefreshEvents.update { it + 1 }
    }

    override fun station(id: String): Station? =
        dynamicStations[id] ?: dynamicStations[id.lowercase()] ?: searchedStations[id.lowercase()] ?: catalog.station(id)

    internal fun nsStationCode(stationId: String): String? {
        val st = station(stationId) ?: return null
        st.nsCode?.let { return it }
        // Only the built-in stations go by their NS code. Search results carry another planner's id.
        if (st.isBusStop || !st.isTransitStop || st.stopCode != null) return null
        return st.id.uppercase()
    }

    override suspend fun searchStations(query: String): List<Station> = withContext(Dispatchers.IO) {
        val local = super.searchStations(query)
        val trimmed = query.trim()
        if (trimmed.length < 2 || transitousApi == null) return@withContext local
        val nearby = dynamicStations[Station.CURRENT_LOCATION_ID]?.location ?: CentreOfNetherlands
        val nsIndex = async { loadNsStationIndex() }
        val found = attempt {
            transitousApi.geocode(
                text = trimmed,
                language = "nl",
                place = "${nearby.lat},${nearby.lng}",
                placeBias = SEARCH_BIAS,
            )
                .filter(TransitousMappers::isInNetherlands)
                .mapNotNull(TransitousMappers::mapGeocodeMatch)
        }.getOrNull().orEmpty()
        val index = nsIndex.await()
        val remote = found.map { it.copy(nsCode = index?.codeFor(it)) }
        if (searchedStations.size > MAX_SEARCHED_STATIONS) searchedStations.clear()
        remote.forEach { searchedStations[it.id.lowercase()] = it }
        // Stops go before addresses and shops, and in this order a built-in station hides its own search
        // result, and the station of Dordrecht hides the city of the same name instead of the other way round.
        (local + remote)
            .sortedBy { it.isAddress }
            .distinctBy { it.name.stationNameKey() }
    }

    /** Downloaded once, coalesced across callers. A search does not wait long for it. */
    private suspend fun loadNsStationIndex(): NsStationIndex? {
        nsStationIndex?.let { return it }
        if (apiKeyProvider().isBlank()) return null
        val job = inFlightNsIndex.get() ?: run {
            val created = ioScope.async(start = CoroutineStart.LAZY) {
                attempt { NsStationIndex(nsApi.getStations().payload.orEmpty()) }
                    .getOrNull()
                    ?.also { nsStationIndex = it }
            }
            created.invokeOnCompletion { inFlightNsIndex.compareAndSet(created, null) }
            if (inFlightNsIndex.compareAndSet(null, created)) {
                created.start()
                created
            } else {
                created.cancel()
                inFlightNsIndex.get()
            }
        } ?: return nsStationIndex
        return withTimeoutOrNull(NS_INDEX_TIMEOUT_MS) { job.await() }
    }

    override fun expireJourneys() {
        // Kept for a minute as the fallback if the new request fails, then dropped by evictOldTrips.
        val staleAt = System.currentTimeMillis() - EVICT_AFTER_MS + 60_000L
        tripsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = minOf(entry.fetchedAtMs, staleAt)) }
        failures.keys.removeIf { it.startsWith("trip:") }
    }

    override suspend fun forceRefresh() = withContext(Dispatchers.IO) {
        // Expired, not removed: what is on screen stays there while refreshing or if the refresh fails.
        tripsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0L) }
        departuresCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0L) }
        arrivalsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0L) }
        stationDisruptionsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0L) }
        failures.clear()
        refreshDisruptionsSync()
        _dataRefreshEvents.update { it + 1 }
    }

    override fun dataSourceForRoute(fromId: String, toId: String): DataSourceStatus {
        val fromCode = nsStationCode(fromId) ?: fromId.uppercase()
        val toCode = nsStationCode(toId) ?: toId.uppercase()
        return routeLiveState["$fromCode->$toCode"] ?: DataSourceStatus.LOADING
    }

    override fun dataSourceForStation(stationId: String): DataSourceStatus {
        val code = nsStationCode(stationId) ?: stationId.uppercase()
        return stationLiveState[code] ?: DataSourceStatus.LOADING
    }

    private fun recordFailure(source: String, nowMs: Long = System.currentTimeMillis()) {
        failures.compute(source) { _, prev ->
            val attempts = if (prev != null && nowMs - prev.failedAtMs < FAILURE_RESET_MS) {
                (prev.attempts + 1).coerceAtMost(MAX_BACKOFF_STEPS)
            } else {
                1
            }
            FailureState(nowMs, attempts)
        }
    }

    private fun failedRecently(source: String, nowMs: Long): Boolean {
        val state = failures[source] ?: return false
        val backoffMs = (RETRY_AFTER_FAILURE_MS shl (state.attempts - 1)).coerceAtMost(MAX_RETRY_BACKOFF_MS)
        return nowMs - state.failedAtMs < backoffMs
    }

    private fun <T> startOrJoin(
        map: ConcurrentHashMap<String, Deferred<T>>,
        lockKey: String,
        block: suspend () -> T,
    ): Deferred<T> {
        map[lockKey]?.let { return it }
        val created = ioScope.async(start = CoroutineStart.LAZY) { block() }
        created.invokeOnCompletion { map.remove(lockKey, created) }
        val winner = map.putIfAbsent(lockKey, created)
        if (winner != null) {
            created.cancel()
            return winner
        }
        created.start()
        return created
    }

    /** One search, worked out: which sources can answer it, and the key its answer is kept under. */
    private class TripQuery(
        val key: TripKey,
        val from: Station,
        val to: Station,
        /** The moment that is asked for, which for a slow source is the start of its refresh window. */
        val time: LocalDateTime,
        val mode: TimeMode,
        val canCallNs: Boolean,
        val canCallTransitous: Boolean,
    ) {
        val route: String get() = "${key.fromKey}->${key.toKey}"
    }

    override fun planJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
    ): List<Journey> {
        val query = tripQuery(fromId, toId, time, mode, options) ?: return emptyList()
        val nowMs = System.currentTimeMillis()
        freshTrips(query, nowMs)?.let { return it }
        refreshDisruptionsIfNeeded(nowMs)
        if (!failedRecently("trip:${query.route}", nowMs)) triggerAsyncTripFetch(query)
        return knownTrips(query)
    }

    override fun isLoadingJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
    ): Boolean = tripQuery(fromId, toId, time, mode, options)?.let { inFlightTrips.containsKey("trip:${it.key}") } ?: false

    override suspend fun fetchJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
    ): List<Journey> = withContext(Dispatchers.IO) {
        val query = tripQuery(fromId, toId, time, mode, options) ?: return@withContext emptyList()
        val nowMs = System.currentTimeMillis()
        freshTrips(query, nowMs)?.let { return@withContext it }
        refreshDisruptionsIfNeeded(nowMs)
        val lockKey = "trip:${query.key}"
        val existing = inFlightTrips[lockKey]
        val fetched = when {
            existing != null -> existing.await()
            failedRecently("trip:${query.route}", nowMs) -> null
            else -> startOrJoin(inFlightTrips, lockKey) { fetchTripsRemote(query) }.await()
        }
        fetched?.let(::attachDisruptions) ?: knownTrips(query)
    }

    /** The answer in the cache, while it is young enough to show without asking again. */
    private fun freshTrips(query: TripQuery, nowMs: Long): List<Journey>? =
        tripsCache[query.key]
            ?.takeIf { nowMs - it.fetchedAtMs < tripTtlMs(query) }
            ?.let { attachDisruptions(it.data) }

    /** Whatever is known, however old: it stays on screen while a new answer loads, or when none comes. */
    private fun knownTrips(query: TripQuery): List<Journey> =
        attachDisruptions(tripsCache[query.key]?.data ?: recentResults(query.key, query.time).orEmpty())

    /**
     * Live NS times around now are worth a request a minute. A route only Transitous can plan is not, as it asks
     * apps to stay light, and neither is a search well away from now (another day, or a page of later journeys),
     * where little changes from one minute to the next.
     */
    private fun tripTtlMs(query: TripQuery): Long {
        val minutesAway = abs(Duration.between(LocalDateTime.now(), query.time).toMinutes())
        return if (!query.canCallNs || minutesAway > PLANNED_AHEAD_MINUTES) SLOW_CACHE_TTL_MS else CACHE_TTL_MS
    }

    /** Null when the search cannot be made at all. */
    private fun tripQuery(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
    ): TripQuery? {
        val fromStation = station(fromId) ?: return null
        val toStation = station(toId) ?: return null
        if (fromStation.id.equals(toStation.id, ignoreCase = true) && !fromStation.isCurrentLocation) {
            return null
        }
        val fromCode = nsStationCode(fromId) ?: fromStation.id.uppercase()
        val toCode = nsStationCode(toId) ?: toStation.id.uppercase()
        // NS only plans between its own stations: it answers 400 Bad Request to a GPS position or address.
        val canCallNs = apiKeyProvider().isNotBlank() && nsStationCode(fromId) != null && nsStationCode(toId) != null
        val canCallTransitous = transitousApi != null &&
            (fromStation.location != null || fromStation.stopCode != null) &&
            (toStation.location != null || toStation.stopCode != null)

        if (!canCallNs && !canCallTransitous) {
            routeLiveState["$fromCode->$toCode"] = DataSourceStatus.OFFLINE
            return null
        }

        // Transitous asks apps to stay light, so a route only it can plan refreshes every few minutes instead of every
        // minute. The planner still filters on the exact time, so an earlier query only adds trips that are then dropped.
        val exactMinute = time.withSecond(0).withNano(0)
        val minuteBucket = if (!canCallNs && mode == TimeMode.DEPART) {
            exactMinute.minusMinutes((exactMinute.minute % TRANSITOUS_REFRESH_MINUTES).toLong())
        } else {
            exactMinute
        }
        val key = TripKey(
            fromKey = fromCode,
            toKey = toCode,
            minuteKey = minuteBucket.toString(),
            arrive = mode == TimeMode.ARRIVE,
            transferBufferMinutes = options.transferBufferMinutes,
            accessible = options.accessibleJourney,
            viaStationCode = options.viaStation?.let { nsStationCode(it.id) ?: it.id.uppercase() },
            travelClass = options.travelClass.apiCode.takeIf { options.travelClass != nl.nanartravel.app.data.model.TravelClass.SECOND },
            discount = options.discount.apiCode,
            gpsCell = gpsCellOf(fromStation, toStation),
            stopsNearby = options.stopsNearby,
            fewestTransfers = options.fewestTransfers,
            shortestTravelTime = options.shortestTravelTime,
            leastWalking = options.leastWalking,
        )
        return TripQuery(key, fromStation, toStation, minuteBucket, mode, canCallNs, canCallTransitous)
    }

    /**
     * The last answer for this search, if it still fits: a new minute is a new search, and without this the
     * list would empty every minute while the new answer loads. Whatever has left is filtered out later on.
     */
    private fun recentResults(key: TripKey, time: LocalDateTime): List<Journey>? {
        val last = lastResults[key.copy(minuteKey = "")] ?: return null
        val minutesLater = Duration.between(last.searchedFor, time).toMinutes()
        return last.journeys.takeIf { minutesLater in -STALE_BEFORE_MINUTES..STALE_AFTER_MINUTES }
    }

    /** The board of one station, worked out: which sources can answer, and the key its answer is kept under. */
    private class BoardQuery(val cacheKey: String, val statusKey: String, val nsCode: String?, val station: Station)

    /** Null when no source can give this station's departures at all. */
    private fun boardQuery(stationId: String): BoardQuery? {
        val st = station(stationId) ?: return null
        val code = nsStationCode(stationId)
        val statusKey = code ?: st.id.uppercase()
        val cacheKey = if (st.isCurrentLocation) {
            gpsCellOf(st)?.let { "$statusKey@$it" } ?: statusKey
        } else {
            statusKey
        }
        val canCallNs = apiKeyProvider().isNotBlank() && code != null
        val nearMe = st.isCurrentLocation && st.location != null
        val canCallRegional = (st.isBusStop || st.stopCode != null || nearMe) && (transitousApi != null || ovApi != null)
        if (!canCallNs && !canCallRegional) {
            stationLiveState[statusKey] = DataSourceStatus.OFFLINE
            return null
        }
        return BoardQuery(cacheKey, statusKey, code, st)
    }

    private fun <T> CacheEntry<T>?.ifFresh(nowMs: Long): T? =
        this?.takeIf { nowMs - it.fetchedAtMs < CACHE_TTL_MS }?.data

    override fun departures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
        val board = boardQuery(stationId) ?: return emptyList()
        val nowMs = System.currentTimeMillis()
        val cached = departuresCache[board.cacheKey]
        cached.ifFresh(nowMs)?.let { return filterDepartures(it, now, limit) }
        refreshDisruptionsIfNeeded(nowMs)
        if (!failedRecently("dep:${board.cacheKey}", nowMs)) {
            triggerAsyncDeparturesFetch(board)
        }
        return cached?.data?.let { filterDepartures(it, now, limit) }.orEmpty()
    }

    override suspend fun fetchDepartures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        withContext(Dispatchers.IO) {
            val board = boardQuery(stationId) ?: return@withContext emptyList()
            val nowMs = System.currentTimeMillis()
            val cached = departuresCache[board.cacheKey]
            cached.ifFresh(nowMs)?.let { return@withContext filterDepartures(it, now, limit) }
            refreshDisruptionsIfNeeded(nowMs)
            val lockKey = "dep:${board.cacheKey}"
            val existing = inFlightBoards[lockKey]
            val fetched = when {
                existing != null -> existing.await()
                failedRecently(lockKey, nowMs) -> null
                else -> startOrJoin(inFlightBoards, lockKey) { fetchDeparturesRemote(board) }.await()
            }
            (fetched ?: cached?.data)?.let { filterDepartures(it, now, limit) }.orEmpty()
        }

    override fun arrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
        val st = station(stationId) ?: return emptyList()
        // Only NS lists arrivals. Any other board shows its departures.
        val code = nsStationCode(stationId) ?: return departures(stationId, now, limit)
        if (apiKeyProvider().isBlank()) return emptyList()
        val nowMs = System.currentTimeMillis()
        val cached = arrivalsCache[code]
        cached.ifFresh(nowMs)?.let { return filterDepartures(it, now, limit) }
        val lockKey = "arr:$code"
        if (!failedRecently(lockKey, nowMs)) {
            startOrJoin(inFlightBoards, lockKey) { fetchArrivalsRemote(code, st) }
        }
        return cached?.data?.let { filterDepartures(it, now, limit) }.orEmpty()
    }

    override suspend fun fetchArrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        withContext(Dispatchers.IO) {
            val st = station(stationId) ?: return@withContext emptyList()
            val code = nsStationCode(stationId) ?: return@withContext fetchDepartures(stationId, now, limit)
            if (apiKeyProvider().isBlank()) return@withContext emptyList()
            val nowMs = System.currentTimeMillis()
            val cached = arrivalsCache[code]
            cached.ifFresh(nowMs)?.let { return@withContext filterDepartures(it, now, limit) }
            val lockKey = "arr:$code"
            val existing = inFlightBoards[lockKey]
            val fetched = when {
                existing != null -> existing.await()
                failedRecently(lockKey, nowMs) -> null
                else -> startOrJoin(inFlightBoards, lockKey) { fetchArrivalsRemote(code, st) }.await()
            }
            (fetched ?: cached?.data)?.let { filterDepartures(it, now, limit) }.orEmpty()
        }

    private suspend fun fetchArrivalsRemote(nsCode: String, station: Station): List<Departure>? {
        val res = attempt {
            nsApi.getArrivals(stationCode = nsCode, maxJourneys = 35)
                .payload?.arrivals.orEmpty()
                .mapNotNull { NsApiMappers.mapArrival(it, station) }
        }
        val list = res.getOrNull()
        stationLiveState[nsCode] = if (res.isSuccess) DataSourceStatus.LIVE_NS else DataSourceStatus.OFFLINE
        if (list != null) {
            arrivalsCache[nsCode] = CacheEntry(list, System.currentTimeMillis())
            failures.remove("arr:$nsCode")
        } else {
            recordFailure("arr:$nsCode")
        }
        _dataRefreshEvents.update { it + 1 }
        return list
    }

    override fun activeDisruptionDetails(): List<Disruption> =
        cachedDisruptions?.data.orEmpty()

    override fun stationDisruptionDetails(station: Station): List<Disruption> {
        val globalMatches = activeDisruptionDetails().filter { it.affectsStation(station) }
        val code = nsStationCode(station.id) ?: return globalMatches
        val nowMs = System.currentTimeMillis()
        val cached = stationDisruptionsCache[code]
        if (cached != null && nowMs - cached.fetchedAtMs < DISRUPTION_TTL_MS) {
            return (cached.data + globalMatches).distinctBy { it.id }
        }
        if (apiKeyProvider().isNotBlank() && !failedRecently("stdis:$code", nowMs)) {
            val lockKey = "stdis:$code"
            startOrJoin(inFlightDisruptions, lockKey) {
                val res = attempt { nsApi.getStationDisruptions(code) }
                if (res.isSuccess) {
                    val mapped = res.getOrNull().orEmpty().mapNotNull(NsApiMappers::mapDisruption)
                    stationDisruptionsCache[code] = CacheEntry(mapped, System.currentTimeMillis())
                    failures.remove(lockKey)
                    _dataRefreshEvents.update { it + 1 }
                } else {
                    recordFailure(lockKey)
                }
            }
        }
        return (cached?.data.orEmpty() + globalMatches).distinctBy { it.id }
    }

    private fun attachDisruptions(journeys: List<Journey>): List<Journey> {
        val active = cachedDisruptions?.data.orEmpty()
        if (active.isEmpty()) return journeys
        return journeys.map { journey ->
            val matching = active.filter { it.affectsJourney(journey) }
            if (matching.isEmpty()) journey else journey.copy(disruptions = matching)
        }
    }

    private fun filterDepartures(list: List<Departure>, now: LocalDateTime, limit: Int): List<Departure> =
        list.filter { !it.actualTime.isBefore(now.minusMinutes(2)) }
            .sortedBy { it.actualTime }
            // The list on screen needs unique keys, and a duplicate row would crash it.
            .distinctBy { it.tripId }
            .take(limit)

    /**
     * Like runCatching, but a cancelled caller stays cancelled. Otherwise a notification that stopped waiting would
     * be counted as a source that failed, and mark the route offline.
     */
    private inline fun <T> attempt(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun triggerAsyncTripFetch(query: TripQuery) {
        startOrJoin(inFlightTrips, "trip:${query.key}") { fetchTripsRemote(query) }
    }

    private suspend fun fetchTripsRemote(query: TripQuery): List<Journey>? = fetchTripsRemote(
        query.key, query.from, query.to, query.time, query.mode, query.canCallNs, query.canCallTransitous,
    )

    /** Every minute of every search leaves an answer behind. Those nobody can ask for again are dropped. */
    private fun evictOldTrips(nowMs: Long) {
        tripsCache.entries.removeIf { nowMs - it.value.fetchedAtMs > EVICT_AFTER_MS }
        if (lastResults.size > MAX_LAST_RESULTS) {
            val oldest = lastResults.entries.sortedBy { it.value.searchedFor }.take(lastResults.size - MAX_LAST_RESULTS)
            oldest.forEach { lastResults.remove(it.key) }
        }
    }

    private suspend fun fetchTripsRemote(
        key: TripKey,
        fromStation: Station,
        toStation: Station,
        time: LocalDateTime,
        mode: TimeMode,
        canCallNs: Boolean,
        canCallTransitous: Boolean,
    ): List<Journey>? {
        val nsResult = if (canCallNs) {
            attempt {
                val response = nsApi.getTripsWithOptions(
                    fromCode = nsStationCode(fromStation.id),
                    toCode = nsStationCode(toStation.id),
                    dateTime = NsApiMappers.formatQueryDateTime(time),
                    searchForArrival = mode == TimeMode.ARRIVE,
                    addChangeTime = key.transferBufferMinutes.takeIf { it > 0 },
                    searchForAccessibleTrip = key.accessible.takeIf { it },
                    viaStation = key.viaStationCode,
                    travelClass = key.travelClass,
                    discount = key.discount,
                )
                response.trips.orEmpty()
                    .mapNotNull { NsApiMappers.mapTrip(it, fromStation, toStation, ::station) }
            }
        } else {
            null
        }
        val nsJourneys = nsResult?.getOrNull().orEmpty()

        val needsTransitous = nsJourneys.isEmpty() ||
            nsJourneys.none { !it.hasMissedConnection && !it.isCancelled } ||
            fromStation.isBusStop || toStation.isBusStop ||
            fromStation.isCurrentLocation || toStation.isCurrentLocation
        val needsExtendedPool = key.fewestTransfers || key.shortestTravelTime || key.leastWalking
        val tightenWalk = key.stopsNearby || key.leastWalking
        val motisResult = if (transitousApi != null && canCallTransitous && needsTransitous) {
            attempt {
                val maxAccessSeconds = when {
                    tightenWalk -> TRANSITOUS_NEARBY_ACCESS_SECONDS
                    key.accessible -> null
                    else -> TRANSITOUS_DEFAULT_ACCESS_SECONDS
                }
                val numItineraries = if (needsExtendedPool) TRANSITOUS_FEWEST_TRANSFERS_ITINERARIES else null
                val primary = transitousApi.plan(
                    fromPlace = TransitousMappers.formatPlaceParam(fromStation),
                    toPlace = TransitousMappers.formatPlaceParam(toStation),
                    time = NsApiMappers.formatQueryDateTime(time),
                    arriveBy = mode == TimeMode.ARRIVE,
                    additionalTransferTime = TRANSITOUS_TRANSFER_MARGIN_MINUTES + key.transferBufferMinutes,
                    pedestrianProfile = if (key.accessible) "WHEELCHAIR" else null,
                    maxPreTransitTime = maxAccessSeconds,
                    maxPostTransitTime = maxAccessSeconds,
                    numItineraries = numItineraries,
                )
                val response = if (tightenWalk && primary.itineraries.isNullOrEmpty()) {
                    transitousApi.plan(
                        fromPlace = TransitousMappers.formatPlaceParam(fromStation),
                        toPlace = TransitousMappers.formatPlaceParam(toStation),
                        time = NsApiMappers.formatQueryDateTime(time),
                        arriveBy = mode == TimeMode.ARRIVE,
                        additionalTransferTime = TRANSITOUS_TRANSFER_MARGIN_MINUTES + key.transferBufferMinutes,
                        pedestrianProfile = if (key.accessible) "WHEELCHAIR" else null,
                        numItineraries = numItineraries,
                    )
                } else {
                    primary
                }
                response.itineraries.orEmpty()
                    .mapNotNull { TransitousMappers.mapItinerary(it, fromStation, toStation, ::station) }
            }
        } else {
            null
        }
        val motisJourneys = motisResult?.getOrNull().orEmpty()

        val maxMerged = if (needsExtendedPool) MAX_MERGED_FEWEST_TRANSFERS else MAX_MERGED_JOURNEYS
        val merged = mergeJourneys(nsJourneys, motisJourneys, time, mode, maxMerged)

        val route = "${key.fromKey}->${key.toKey}"
        // A source that answers "no journeys" is live data too. Only silence from all of them is offline.
        val answered = nsResult?.isSuccess == true || motisResult?.isSuccess == true
        routeLiveState[route] = when {
            !answered -> DataSourceStatus.OFFLINE
            nsJourneys.isNotEmpty() || (nsResult?.isSuccess == true && motisJourneys.isEmpty()) -> DataSourceStatus.LIVE_NS
            else -> DataSourceStatus.LIVE_OTHER
        }
        if (answered) {
            val nowMs = System.currentTimeMillis()
            evictOldTrips(nowMs)
            tripsCache[key] = CacheEntry(merged, nowMs)
            lastResults[key.copy(minuteKey = "")] = RouteResults(merged, time)
            failures.remove("trip:$route")
        } else {
            recordFailure("trip:$route")
        }
        _dataRefreshEvents.update { it + 1 }
        if (!answered) return null
        return withNsTrainDetails(key, merged, motisJourneys, time)
    }

    private fun mergeJourneys(
        nsJourneys: List<Journey>,
        motisJourneys: List<Journey>,
        time: LocalDateTime,
        mode: TimeMode,
        maxMerged: Int,
    ): List<Journey> {
        val deduped = (nsJourneys + motisJourneys)
            .sortedWith(
                compareBy<Journey> { it.isCancelled || it.hasMissedConnection }
                    .thenBy { it.fareIsEstimate }
                    .thenBy { it.departure }
                    .thenBy { it.arrival }
                    .thenBy { it.transfers },
            )
            .distinctBy(::mergeSignature)
        val (onSide, otherSide) = deduped.partition { journey ->
            when (mode) {
                TimeMode.DEPART -> !journey.departure.isBefore(time.minusMinutes(1))
                TimeMode.ARRIVE -> !journey.arrival.isAfter(time)
            }
        }
        val selected = if (mode == TimeMode.ARRIVE) {
            onSide.sortedWith(
                compareBy<Journey> { it.isCancelled || it.hasMissedConnection }
                    .thenByDescending { it.arrival }
                    .thenBy { it.transfers },
            ).take(maxMerged)
        } else {
            onSide.sortedWith(
                compareBy<Journey> { it.isCancelled || it.hasMissedConnection }
                    .thenBy { it.departure }
                    .thenBy { it.arrival }
                    .thenBy { it.transfers },
            ).take(maxMerged)
        }
        val filled = if (selected.size < maxMerged) {
            val fallbackOther = otherSide.sortedWith(
                compareBy<Journey> { it.isCancelled || it.hasMissedConnection }.thenBy { it.departure },
            )
            selected + fallbackOther.take(maxMerged - selected.size)
        } else {
            selected
        }
        return filled.sortedWith(compareBy<Journey> { it.departure }.thenBy { it.arrival }.thenBy { it.transfers })
    }

    private fun mergeSignature(journey: Journey): String {
        val rides = journey.transitLegs
        if (rides.isEmpty()) return journey.id
        return rides.joinToString("|") { leg ->
            val trainNorm = leg.trainNumber?.let { if (it.length == 6 && it.startsWith("30")) it.drop(2) else it }
            val vehicleKey = trainNorm ?: leg.lineName.lowercase()
            "${leg.mode.code}:$vehicleKey:${leg.plannedDeparture}:${leg.plannedArrival}"
        }
    }

    /**
     * NS refuses a GPS position or address, but knows every train on the way. The routes are on screen by now,
     * and fill in with crowd, platforms and fare once NS has answered, so waiting for NS never delays them.
     */
    private suspend fun withNsTrainDetails(
        key: TripKey,
        merged: List<Journey>,
        motisJourneys: List<Journey>,
        time: LocalDateTime,
    ): List<Journey> {
        val planned = merged.filter { it in motisJourneys }
        if (planned.isEmpty()) return merged
        val index = loadNsStationIndex() ?: return merged
        val answers = nsApi.answersForTrainsOf(
            journeys = planned,
            index = index,
            stationLookup = ::station,
            travelClass = key.travelClass,
            discount = key.discount,
        )
        val detailed = merged.mapNotNull { journey -> if (journey in planned) journey.withNsTrains(answers) else journey }
        if (detailed == merged) return merged
        tripsCache[key] = CacheEntry(detailed, System.currentTimeMillis())
        lastResults[key.copy(minuteKey = "")] = RouteResults(detailed, time)
        _dataRefreshEvents.update { it + 1 }
        return detailed
    }

    private fun triggerAsyncDeparturesFetch(board: BoardQuery) {
        startOrJoin(inFlightBoards, "dep:${board.cacheKey}") { fetchDeparturesRemote(board) }
    }

    private suspend fun fetchDeparturesRemote(board: BoardQuery): List<Departure>? {
        val nsCode = board.nsCode
        val station = board.station
        val nsResult = if (nsCode != null && apiKeyProvider().isNotBlank()) {
            attempt {
                nsApi.getDepartures(stationCode = nsCode, maxJourneys = 35)
                    .payload?.departures.orEmpty()
                    .mapNotNull { NsApiMappers.mapDeparture(it, station) }
            }
        } else {
            null
        }
        val nsDeps = nsResult?.getOrNull().orEmpty()
        val regionalDeps = if (nsDeps.isEmpty()) regionalDepartures(station) else null

        val answered = nsResult?.isSuccess == true || regionalDeps != null
        val combined = (nsDeps + regionalDeps.orEmpty()).sortedBy { it.actualTime }
        stationLiveState[board.statusKey] = when {
            !answered -> DataSourceStatus.OFFLINE
            nsDeps.isNotEmpty() || (nsResult?.isSuccess == true && regionalDeps.isNullOrEmpty()) -> DataSourceStatus.LIVE_NS
            else -> DataSourceStatus.LIVE_OTHER
        }
        if (answered) {
            if (departuresCache.size > MAX_BOARD_CACHE) {
                val now = System.currentTimeMillis()
                departuresCache.entries.removeIf { now - it.value.fetchedAtMs > EVICT_AFTER_MS }
            }
            departuresCache[board.cacheKey] = CacheEntry(combined, System.currentTimeMillis())
            failures.remove("dep:${board.cacheKey}")
        } else {
            recordFailure("dep:${board.cacheKey}")
        }
        _dataRefreshEvents.update { it + 1 }
        return combined.takeIf { answered }
    }

    /** Departures from the regional sources: empty when there are none, null when none could be reached. */
    private suspend fun regionalDepartures(station: Station): List<Departure>? {
        if (station.isCurrentLocation) return nearbyDepartures(station)
        // A built-in train station is only known to NS, so here no regional source can answer at all.
        if (!station.isBusStop && station.stopCode == null) return null
        val stopCode = attempt { stopCodeFor(station) }.getOrElse { return null } ?: return emptyList()
        val fromMotis = transitousApi?.let { api ->
            attempt {
                api.stoptimes(stopId = stopCode).stopTimes.orEmpty()
                    .mapNotNull { TransitousMappers.mapStoptime(it, station) }
            }
        }
        val motisDepartures = fromMotis?.getOrNull()
        if (!motisDepartures.isNullOrEmpty()) {
            return mergeOvApiRealTime(motisDepartures, stopCode, station)
        }
        val fromOvApi = ovApi?.let { api ->
            attempt { OvApiService.parseStopDepartures(api.getTpcDepartures(ovApiTpc(stopCode)), station) }
        }
        return fromOvApi?.getOrNull() ?: emptyList<Departure>().takeIf { fromMotis?.isSuccess == true }
    }

    override suspend fun departureRouteDetails(departure: Departure): TrainDetails? = withContext(Dispatchers.IO) {
        val rawTripId = departure.rawTripId ?: return@withContext null
        val nowMs = System.currentTimeMillis()
        tripDetailsCache[departure.tripId]
            ?.takeIf { nowMs - it.fetchedAtMs < TRIP_DETAILS_TTL_MS }
            ?.let { return@withContext it.data }
        val api = transitousApi ?: return@withContext null
        val itinerary = attempt { api.trip(rawTripId) }.getOrNull() ?: return@withContext null
        val details = TransitousMappers.mapTripToDetails(itinerary, departure)
        if (tripDetailsCache.size > MAX_TRIP_DETAILS_CACHE) {
            tripDetailsCache.entries.removeIf { nowMs - it.value.fetchedAtMs > TRIP_DETAILS_TTL_MS }
        }
        tripDetailsCache[departure.tripId] = CacheEntry(details, nowMs)
        details
    }

    private suspend fun mergeOvApiRealTime(
        motisDepartures: List<Departure>,
        stopCode: String,
        station: Station,
    ): List<Departure> {
        val api = ovApi ?: return motisDepartures
        if (motisDepartures.none { !it.isRealTime }) return motisDepartures
        val ovDeps = attempt {
            OvApiService.parseStopDepartures(api.getTpcDepartures(ovApiTpc(stopCode)), station)
        }?.getOrNull().orEmpty()
        if (ovDeps.isEmpty()) return motisDepartures
        return motisDepartures.map { dep ->
            if (dep.isRealTime) {
                dep
            } else {
                val match = ovDeps.firstOrNull { ov ->
                    ov.badgeLabel.equals(dep.badgeLabel, ignoreCase = true) &&
                        abs(Duration.between(dep.plannedTime, ov.plannedTime).toMinutes()) <= 1
                }
                if (match == null) {
                    dep
                } else {
                    dep.copy(
                        delayMin = match.delayMin,
                        cancelled = match.cancelled,
                        isRealTime = true,
                        platform = match.platform.takeUnless { it == "—" } ?: dep.platform,
                    )
                }
            }
        }
    }

    private fun ovApiTpc(stopCode: String): String {
        if (stopCode.all { it.isDigit() }) return stopCode
        val tail = stopCode.substringAfterLast('_').substringAfterLast(':')
        return if (tail.length >= 6 && tail.all { it.isDigit() }) tail else stopCode
    }

    /**
     * "Near me": departures from every stop around the GPS position in one list. Each row says which stop it leaves
     * from, because the board itself is no stop. Null when Transitous cannot be reached.
     */
    private suspend fun nearbyDepartures(station: Station): List<Departure>? {
        val api = transitousApi ?: return null
        val at = station.location ?: return null
        return attempt {
            api.nearbyStoptimes("${at.lat},${at.lng}", NEARBY_RADIUS_METERS, NEARBY_COUNT).stopTimes.orEmpty().mapNotNull { dto ->
                TransitousMappers.mapStoptime(dto, station)?.let { departure ->
                    departure.copy(note = listOfNotNull(dto.place?.name?.trim(), departure.note).joinToString(" · "))
                }
            }
        }.getOrNull()
    }

    /** Search results know their stop id. A built-in stop is looked up once, and has to be near its position. */
    private suspend fun stopCodeFor(station: Station): String? {
        station.stopCode?.let { return it }
        if (!station.isBusStop) return null
        resolvedStopCodes[station.id]?.let { return it }
        val api = transitousApi ?: return null
        val position = station.location ?: return null
        val match = api.geocode(
            text = station.name,
            language = "nl",
            place = "${position.lat},${position.lng}",
            placeBias = SEARCH_BIAS,
        ).firstOrNull { result ->
            val modes = result.modes.orEmpty().map { it.uppercase() }
            val lat = result.lat
            val lon = result.lon
            result.type.equals("STOP", ignoreCase = true) && !result.id.isNullOrBlank() &&
                modes.any { it == "BUS" || it == "TRAM" || it == "COACH" } &&
                lat != null && lon != null && position.distanceMetersTo(GeoPoint(lat, lon)) <= SAME_STOP_METERS
        }
        return match?.id?.also { resolvedStopCodes[station.id] = it }
    }

    private fun refreshDisruptionsIfNeeded(nowMs: Long) {
        val current = cachedDisruptions
        if (current != null && nowMs - current.fetchedAtMs < DISRUPTION_TTL_MS) return
        if (failedRecently(DISRUPTIONS_KEY, nowMs)) return
        startOrJoin(inFlightDisruptions, DISRUPTIONS_KEY) { refreshDisruptionsSync() }
    }

    /**
     * No answer is not "no disruptions": what was known stays, and the next search asks again after a short wait.
     * Before, one failed request showed a network without disruptions for two minutes.
     */
    private suspend fun refreshDisruptionsSync() {
        if (apiKeyProvider().isBlank()) return
        val answer = attempt {
            nsApi.getDisruptions(isActive = true).mapNotNull(NsApiMappers::mapDisruption)
        }.getOrNull()
        if (answer == null) {
            recordFailure(DISRUPTIONS_KEY)
            return
        }
        failures.remove(DISRUPTIONS_KEY)
        cachedDisruptions = CacheEntry(answer, System.currentTimeMillis())
        _dataRefreshEvents.update { it + 1 }
    }

    companion object {
        private const val DISRUPTIONS_KEY = "disruptions"
        private const val CACHE_TTL_MS = 45_000L

        /** For searches that need no minute-by-minute refresh, see [tripTtlMs]. One Transitous refresh window. */
        private const val SLOW_CACHE_TTL_MS = 175_000L
        private const val PLANNED_AHEAD_MINUTES = 15L
        private const val EVICT_AFTER_MS = 10 * 60_000L
        private const val TRANSITOUS_REFRESH_MINUTES = 3

        /** Minimum margin reserved on top of every transfer's walk in Transitous. */
        private const val TRANSITOUS_TRANSFER_MARGIN_MINUTES = 2

        /** Allow direct walks up to 25 min so Transitous does not insert a short bus hop + long walk. */
        private const val TRANSITOUS_DEFAULT_ACCESS_SECONDS = 1_500

        /** Keep walks short when "Haltes dichtbij" is enabled. */
        private const val TRANSITOUS_NEARBY_ACCESS_SECONDS = 600
        private const val TRANSITOUS_FEWEST_TRANSFERS_ITINERARIES = 12
        private const val MAX_MERGED_JOURNEYS = 14
        private const val MAX_MERGED_FEWEST_TRANSFERS = 18
        private const val NEARBY_RADIUS_METERS = 400
        private const val NEARBY_COUNT = 40
        private const val DISRUPTION_TTL_MS = 120_000L
        private const val RETRY_AFTER_FAILURE_MS = 15_000L
        private const val MAX_RETRY_BACKOFF_MS = 60_000L
        private const val FAILURE_RESET_MS = 5 * 60_000L
        private const val MAX_BACKOFF_STEPS = 3
        private const val MAX_LAST_RESULTS = 40
        private const val MAX_BOARD_CACHE = 30
        private const val MAX_TRIP_DETAILS_CACHE = 60
        private const val TRIP_DETAILS_TTL_MS = 120_000L
        private const val MAX_SEARCHED_STATIONS = 200
        private const val NS_INDEX_TIMEOUT_MS = 4_000L
        private const val STALE_BEFORE_MINUTES = 5L
        private const val STALE_AFTER_MINUTES = 60L

        /** A built-in stop is only matched to a search result this close, as names repeat across the world. */
        private const val SAME_STOP_METERS = 1_500.0

        /** Strong enough to keep other countries out of the ten results, too strong buries an exact match. */
        private const val SEARCH_BIAS = 5.0
        private val CentreOfNetherlands = GeoPoint(52.2, 5.3)
    }
}
