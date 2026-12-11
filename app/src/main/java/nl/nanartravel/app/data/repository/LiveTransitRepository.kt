package nl.nanartravel.app.data.repository

import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.model.TravelClass
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.planning.withNsTrains
import nl.nanartravel.app.data.remote.GtfsRtSource
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.OvApiService
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousMappers
import nl.nanartravel.app.data.remote.answersForTrainsOf
import nl.nanartravel.app.util.nlNow

/**
 * Multimodal Dutch repository combining:
 * - Official NS Reisinformatie API (`api/v3/trips`, `api/v2/departures`, `api/v3/disruptions`)
 * - NDOV GTFS-RT via Transitous (`api/v1/plan`, `api/v1/geocode`, `api/v1/stoptimes`)
 * - Direct OpenOV GTFS-RT (`https://gtfs.ovapi.nl/nl/tripUpdates.pb`) for live bus/tram/metro delays & cancellations
 * - OVapi (`http://v0.ovapi.nl/`) for verified 8-digit BISON TPCs
 *
 * Never shows made-up journeys: without an answer the lists stay empty and [dataSourceForRoute] tells why.
 * [catalog] only supplies the built-in list of stations.
 */
class LiveTransitRepository(
    private val nsApi: NsApiService = NsApiService.create(),
    private val transitousApi: TransitousApiService? = null,
    private val ovApi: OvApiService? = null,
    private val gtfsRt: GtfsRtSource? = null,
    private val catalog: MockTransitRepository = MockTransitRepository(),
    private val apiKeyProvider: () -> String = { BuildConfig.NS_API_KEY },
    private val ioScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val nowDateTime: () -> LocalDateTime = ::nlNow,
    private val onExpireTrainInfo: () -> Unit = {},
) : TransitRepository {

    private val _dataRefreshEvents = MutableStateFlow(0L)
    override val dataRefreshEvents: StateFlow<Long> = _dataRefreshEvents.asStateFlow()

    private val refreshGeneration = AtomicLong(0L)

    private val stationDirectory = StationDirectory(
        catalog = catalog,
        nsApi = nsApi,
        transitousApi = transitousApi,
        apiKeyProvider = apiKeyProvider,
        ioScope = ioScope,
        onDynamicStationChanged = { _dataRefreshEvents.update { it + 1 } },
    )

    override val stations: List<Station>
        get() = stationDirectory.stations

    override val boardStations: List<Station>
        get() = stationDirectory.boardStations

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
        val firstMile: AccessMode = AccessMode.WALK,
        val lastMile: AccessMode = AccessMode.WALK,
        val walkingSpeed: WalkingSpeed = WalkingSpeed.NORMAL,
    )

    /** A position rounded to about a hundred metres, so GPS jitter does not count as having moved. */
    private fun gpsCellOf(vararg ends: Station): String? =
        ends.filter { it.isCurrentLocation }
            .mapNotNull { it.location }
            .takeIf { it.isNotEmpty() }
            ?.joinToString("|") { "%.3f,%.3f".format(java.util.Locale.ROOT, it.lat, it.lng) }

    private fun routeKeyFor(fromCode: String, toCode: String, gpsCell: String?): String =
        if (gpsCell != null) "$fromCode->$toCode@$gpsCell" else "$fromCode->$toCode"

    private val tripsCache = ConcurrentHashMap<TripKey, CacheEntry<List<Journey>>>()
    private val inFlightTrips = ConcurrentHashMap<String, Deferred<List<Journey>?>>()
    private val routeLiveState = ConcurrentHashMap<String, DataSourceStatus>()

    /** The last answer per search, whatever the minute: it bridges a refresh and a lost connection. */
    private val lastResults = ConcurrentHashMap<TripKey, RouteResults>()
    private data class RouteResults(val journeys: List<Journey>, val searchedFor: LocalDateTime)

    /** When a source last failed and consecutive failure count, for exponential backoff during outages. */
    private data class FailureState(val failedAtMs: Long, val attempts: Int)
    private val failures = ConcurrentHashMap<String, FailureState>()

    private val disruptionFeed = DisruptionFeed(
        nsApi = nsApi,
        apiKeyProvider = apiKeyProvider,
        nsStationCode = ::nsStationCode,
        failedRecently = ::failedRecently,
        recordFailure = { source -> recordFailure(source) },
        clearFailure = { failures.remove(it) },
        startOrJoin = ::startOrJoin,
        onDisruptionsUpdated = { _dataRefreshEvents.update { it + 1 } },
    )

    private val departureSource = LiveDepartureSource(
        nsApi = nsApi,
        transitousApi = transitousApi,
        ovApi = ovApi,
        gtfsRt = gtfsRt,
        stationDirectory = stationDirectory,
        apiKeyProvider = apiKeyProvider,
        failedRecently = ::failedRecently,
        recordFailure = { source -> recordFailure(source) },
        clearFailure = { failures.remove(it) },
        clearFailuresByPrefix = { prefix -> failures.keys.removeIf { it.startsWith(prefix) } },
        startOrJoin = ::startOrJoin,
        refreshDisruptionsIfNeeded = ::refreshDisruptionsIfNeeded,
        gpsCellOf = { gpsCellOf(it) },
        nowMs = nowMs,
        nowDateTime = nowDateTime,
        onBoardUpdated = { _dataRefreshEvents.update { it + 1 } },
    )

    override fun registerDynamicStation(station: Station) = stationDirectory.registerDynamicStation(station)

    override fun station(id: String): Station? = stationDirectory.station(id)

    internal fun nsStationCode(stationId: String): String? = stationDirectory.nsStationCode(stationId)

    override suspend fun searchStations(query: String): List<Station> =
        stationDirectory.searchStations(query, super.searchStations(query))

    override fun expireDepartures() {
        departureSource.expireAll()
        gtfsRt?.requestSoftRefresh()
    }

    override fun expireJourneys() {
        refreshGeneration.incrementAndGet()
        // Stamp just past the longest TTL (never 0L) so freshTrips misses while evictOldTrips keeps offline fallback.
        val staleAt = nowMs() - SLOW_CACHE_TTL_MS - 1L
        tripsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = minOf(entry.fetchedAtMs, staleAt)) }
        inFlightTrips.clear()
        departureSource.expireAll()
        onExpireTrainInfo()
        gtfsRt?.requestSoftRefresh()
        failures.keys.removeIf { it.startsWith("trip:") || it.startsWith("dep:") || it.startsWith("arr:") }
    }

    override suspend fun forceRefresh() = withContext(Dispatchers.IO) {
        refreshGeneration.incrementAndGet()
        // Expired, not removed: what is on screen stays there while refreshing or if the refresh fails.
        val staleAt = nowMs() - SLOW_CACHE_TTL_MS - 1L
        tripsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = minOf(entry.fetchedAtMs, staleAt)) }
        inFlightTrips.clear()
        departureSource.expireAll()
        disruptionFeed.invalidateStationCache()
        onExpireTrainInfo()
        gtfsRt?.requestSoftRefresh()
        failures.clear()
        // Run disruption refresh in parallel so slow /disruptions responses never delay trip/departure reloads.
        disruptionFeed.refreshInBackground()
        _dataRefreshEvents.update { it + 1 }
    }

    override fun dataSourceForRoute(fromId: String, toId: String): DataSourceStatus {
        val fromStation = station(fromId)
        val toStation = station(toId)
        val fromCode = nsStationCode(fromId) ?: fromId.uppercase()
        val toCode = nsStationCode(toId) ?: toId.uppercase()
        val gpsCell = if (fromStation != null && toStation != null) gpsCellOf(fromStation, toStation) else null
        return routeLiveState[routeKeyFor(fromCode, toCode, gpsCell)] ?: DataSourceStatus.LOADING
    }

    override fun dataSourceForStation(stationId: String): DataSourceStatus =
        departureSource.dataSourceForStation(stationId)

    private fun recordFailure(source: String, nowMillis: Long = nowMs()) {
        failures.compute(source) { _, prev ->
            val attempts = if (prev != null && nowMillis - prev.failedAtMs < FAILURE_RESET_MS) {
                (prev.attempts + 1).coerceAtMost(MAX_BACKOFF_STEPS)
            } else {
                1
            }
            FailureState(nowMillis, attempts)
        }
    }

    private fun failedRecently(source: String, nowMillis: Long): Boolean {
        val state = failures[source] ?: return false
        val backoffMs = (RETRY_AFTER_FAILURE_MS shl (state.attempts - 1)).coerceAtMost(MAX_RETRY_BACKOFF_MS)
        return nowMillis - state.failedAtMs < backoffMs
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
        val viaStation: Station?,
        /** The moment that is asked for, which for a slow source is the start of its refresh window. */
        val time: LocalDateTime,
        val mode: TimeMode,
        val canCallNs: Boolean,
        val canCallTransitous: Boolean,
        val route: String,
    )

    override fun planJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
    ): List<Journey> {
        val query = tripQuery(fromId, toId, time, mode, options) ?: return emptyList()
        val nowMillis = nowMs()
        freshTrips(query, nowMillis)?.let { return it }
        refreshDisruptionsIfNeeded(nowMillis)
        if (!failedRecently("trip:${query.route}", nowMillis)) triggerAsyncTripFetch(query)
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
        val nowMillis = nowMs()
        freshTrips(query, nowMillis)?.let { return@withContext it }
        refreshDisruptionsIfNeeded(nowMillis)
        val lockKey = "trip:${query.key}"
        val existing = inFlightTrips[lockKey]
        val fetched = when {
            existing != null -> existing.await()
            failedRecently("trip:${query.route}", nowMillis) -> null
            else -> {
                val gen = refreshGeneration.get()
                startOrJoin(inFlightTrips, lockKey) {
                    fetchTripsRemote(query, requestGen = gen, includeCancelled = false, isRefresh = false, saveToCache = true)
                }.await()
            }
        }
        fetched?.let(::attachDisruptions) ?: knownTrips(query)
    }

    override suspend fun fetchJourneysForRefresh(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
    ): List<Journey> = withContext(Dispatchers.IO) {
        val query = tripQuery(fromId, toId, time, mode, options, bypassBucketing = true) ?: return@withContext emptyList()
        refreshDisruptionsIfNeeded(nowMs())
        val gen = refreshGeneration.get()
        val lockKey = "refresh:${query.key}"
        val fetched = startOrJoin(inFlightTrips, lockKey) {
            fetchTripsRemote(query, requestGen = gen, includeCancelled = true, isRefresh = true, saveToCache = false)
        }.await()
        fetched?.let(::attachDisruptions) ?: knownTrips(query)
    }

    /** The answer in the cache, while it is young enough to show without asking again. */
    private fun freshTrips(query: TripQuery, nowMillis: Long): List<Journey>? =
        tripsCache[query.key]
            ?.takeIf { nowMillis - it.fetchedAtMs < tripTtlMs(query) }
            ?.let { attachDisruptions(it.data) }

    /** Whatever is known, however old: it stays on screen while a new answer loads, or when none comes. */
    private fun knownTrips(query: TripQuery): List<Journey> =
        attachDisruptions(tripsCache[query.key]?.data ?: recentResults(query.key, query.time).orEmpty())

    /**
     * Near-now searches (within 15 min of current Dutch time) expire after 45 s across both NS and Transitous
     * so live early/delayed buses update promptly; planned-ahead searches keep a 3-minute cache window.
     */
    private fun tripTtlMs(query: TripQuery): Long {
        val minutesAway = abs(Duration.between(nowDateTime(), query.time).toMinutes())
        return if (minutesAway > PLANNED_AHEAD_MINUTES) SLOW_CACHE_TTL_MS else CACHE_TTL_MS
    }

    /** Null when the search cannot be made at all. */
    private fun tripQuery(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
        bypassBucketing: Boolean = false,
    ): TripQuery? {
        val fromStation = station(fromId) ?: return null
        val toStation = station(toId) ?: return null
        if (fromStation.id.equals(toStation.id, ignoreCase = true) && !fromStation.isCurrentLocation) {
            return null
        }
        val fromCode = nsStationCode(fromId) ?: fromStation.id.uppercase()
        val toCode = nsStationCode(toId) ?: toStation.id.uppercase()
        val gpsCell = gpsCellOf(fromStation, toStation)
        val route = routeKeyFor(fromCode, toCode, gpsCell)
        val viaStation = options.viaStation
        val viaNsCode = viaStation?.let { nsStationCode(it.id) }
        // NS only plans between its own stations: it answers 400 Bad Request to a GPS position, address, or bus-stop via.
        val canCallNs = apiKeyProvider().isNotBlank() &&
            nsStationCode(fromId) != null &&
            nsStationCode(toId) != null &&
            (viaStation == null || viaNsCode != null)
        val canCallTransitous = transitousApi != null &&
            (fromStation.location != null || fromStation.stopCode != null) &&
            (toStation.location != null || toStation.stopCode != null)

        if (!canCallNs && !canCallTransitous) {
            routeLiveState[route] = DataSourceStatus.OFFLINE
            return null
        }

        // Near-now Transitous queries use exact minute (never flooring backward into already-departed rides);
        // far-future non-NS queries still bucket by 3 min to stay polite to Transitous.
        val exactMinute = time.withSecond(0).withNano(0)
        val minutesAway = abs(Duration.between(nowDateTime(), exactMinute).toMinutes())
        val minuteBucket = if (!bypassBucketing && !canCallNs && mode == TimeMode.DEPART && minutesAway > PLANNED_AHEAD_MINUTES) {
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
            viaStationCode = viaStation?.let { viaNsCode ?: it.stopCode ?: it.id.uppercase() },
            travelClass = options.travelClass.apiCode.takeIf { options.travelClass != TravelClass.SECOND },
            discount = options.discount.apiCode,
            gpsCell = gpsCell,
            stopsNearby = options.stopsNearby,
            fewestTransfers = options.fewestTransfers,
            shortestTravelTime = options.shortestTravelTime,
            leastWalking = options.leastWalking,
            firstMile = options.firstMile,
            lastMile = options.lastMile,
            walkingSpeed = options.walkingSpeed,
        )
        return TripQuery(key, fromStation, toStation, viaStation, minuteBucket, mode, canCallNs, canCallTransitous, route)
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

    override fun departures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        departureSource.departures(stationId, now, limit)

    override suspend fun fetchDepartures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        departureSource.fetchDepartures(stationId, now, limit)

    override fun arrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        departureSource.arrivals(stationId, now, limit)

    override suspend fun fetchArrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        departureSource.fetchArrivals(stationId, now, limit)

    override fun activeDisruptionDetails(): List<Disruption> = disruptionFeed.activeDisruptionDetails()

    override fun stationDisruptionDetails(station: Station): List<Disruption> = disruptionFeed.stationDisruptionDetails(station)

    private fun attachDisruptions(journeys: List<Journey>): List<Journey> = disruptionFeed.attachDisruptions(journeys)

    private inline fun <T> attempt(block: () -> T): Result<T> = repoAttempt(block)

    private fun triggerAsyncTripFetch(query: TripQuery) {
        val gen = refreshGeneration.get()
        startOrJoin(inFlightTrips, "trip:${query.key}") {
            fetchTripsRemote(query, requestGen = gen, includeCancelled = false, isRefresh = false, saveToCache = true)
        }
    }

    /** Every minute of every search leaves an answer behind. Those nobody can ask for again are dropped. */
    private fun evictOldTrips(nowMillis: Long) {
        tripsCache.entries.removeIf { nowMillis - it.value.fetchedAtMs > EVICT_AFTER_MS }
        if (lastResults.size > MAX_LAST_RESULTS) {
            val oldest = lastResults.entries.sortedBy { it.value.searchedFor }.take(lastResults.size - MAX_LAST_RESULTS)
            oldest.forEach { lastResults.remove(it.key) }
        }
    }

    private suspend fun resolveTransitousPlaceParam(station: Station): String {
        val resolvedStopCode = if (station.isBusStop && station.stopCode == null) {
            repoAttempt { stationDirectory.stopCodeFor(station) }.getOrNull()
        } else {
            null
        }
        return resolvedStopCode ?: TransitousMappers.formatPlaceParam(station)
    }

    private fun bikeAccessModeParam(mode: AccessMode): String? =
        if (mode == AccessMode.BIKE || mode == AccessMode.OV_FIETS) "BIKE" else null

    private fun pedestrianSpeedParam(key: TripKey): Double? =
        if (key.accessible) {
            null
        } else {
            when (key.walkingSpeed) {
                WalkingSpeed.SLOW -> 0.92
                WalkingSpeed.FAST -> 1.47
                WalkingSpeed.NORMAL -> null
            }
        }

    private suspend fun fetchTripsRemote(
        query: TripQuery,
        requestGen: Long,
        includeCancelled: Boolean,
        isRefresh: Boolean,
        saveToCache: Boolean,
    ): List<Journey>? {
        val key = query.key
        val fromStation = query.from
        val toStation = query.to
        val time = query.time
        val mode = query.mode

        val nsResult = if (query.canCallNs) {
            attempt {
                val response = nsApi.getTripsWithOptions(
                    fromCode = nsStationCode(fromStation.id),
                    toCode = nsStationCode(toStation.id),
                    dateTime = NsApiMappers.formatQueryDateTime(time),
                    searchForArrival = mode == TimeMode.ARRIVE,
                    addChangeTime = key.transferBufferMinutes.takeIf { it > 0 },
                    searchForAccessibleTrip = key.accessible.takeIf { it },
                    viaStation = query.viaStation?.let { nsStationCode(it.id) },
                    travelClass = key.travelClass,
                    discount = key.discount,
                )
                response.trips.orEmpty()
                    .mapNotNull { NsApiMappers.mapTrip(it, fromStation, toStation, ::station, includeCancelled = includeCancelled) }
            }
        } else {
            null
        }
        val nsJourneys = nsResult?.getOrNull().orEmpty()

        val hasSevereRouteDisruption = disruptionFeed.activeDisruptionDetails().any { disruption ->
            disruption.type.isSevere && (
                disruption.affectsStation(fromStation) ||
                    disruption.affectsStation(toStation) ||
                    nsJourneys.any { disruption.affectsJourney(it) }
                )
        }
        val needsTransitous = nsJourneys.isEmpty() ||
            nsJourneys.none { !it.hasMissedConnection && !it.isCancelled } ||
            hasSevereRouteDisruption ||
            fromStation.isBusStop || toStation.isBusStop ||
            fromStation.isCurrentLocation || toStation.isCurrentLocation ||
            (query.viaStation != null && nsStationCode(query.viaStation.id) == null)
        val needsExtendedPool = key.fewestTransfers || key.shortestTravelTime || key.leastWalking
        val tightenWalk = key.stopsNearby || key.leastWalking

        val motisResult = if (transitousApi != null && query.canCallTransitous && needsTransitous) {
            attempt {
                val fromParam = resolveTransitousPlaceParam(fromStation)
                val toParam = resolveTransitousPlaceParam(toStation)
                val viaParams = query.viaStation?.let { listOf(resolveTransitousPlaceParam(it)) }
                val preModes = bikeAccessModeParam(key.firstMile)
                val postModes = bikeAccessModeParam(key.lastMile)
                val pedSpeed = pedestrianSpeedParam(key)
                val maxAccessSeconds = when {
                    tightenWalk -> TRANSITOUS_NEARBY_ACCESS_SECONDS
                    key.accessible -> null
                    else -> TRANSITOUS_DEFAULT_ACCESS_SECONDS
                }
                val numItineraries = if (needsExtendedPool) {
                    TRANSITOUS_FEWEST_TRANSFERS_ITINERARIES
                } else {
                    TRANSITOUS_DEFAULT_ITINERARIES
                }
                val primary = transitousApi.plan(
                    fromPlace = fromParam,
                    toPlace = toParam,
                    time = NsApiMappers.formatQueryDateTime(time),
                    arriveBy = mode == TimeMode.ARRIVE,
                    additionalTransferTime = TRANSITOUS_TRANSFER_MARGIN_MINUTES + key.transferBufferMinutes,
                    pedestrianProfile = if (key.accessible) "WHEELCHAIR" else null,
                    maxPreTransitTime = maxAccessSeconds,
                    maxPostTransitTime = maxAccessSeconds,
                    numItineraries = numItineraries,
                    useRoutedTransfers = true,
                    preTransitModes = preModes,
                    postTransitModes = postModes,
                    pedestrianSpeed = pedSpeed,
                    via = viaParams,
                )
                val response = if (tightenWalk && primary.itineraries.isNullOrEmpty() && primary.direct.isNullOrEmpty()) {
                    transitousApi.plan(
                        fromPlace = fromParam,
                        toPlace = toParam,
                        time = NsApiMappers.formatQueryDateTime(time),
                        arriveBy = mode == TimeMode.ARRIVE,
                        additionalTransferTime = TRANSITOUS_TRANSFER_MARGIN_MINUTES + key.transferBufferMinutes,
                        pedestrianProfile = if (key.accessible) "WHEELCHAIR" else null,
                        numItineraries = numItineraries,
                        useRoutedTransfers = true,
                        preTransitModes = preModes,
                        postTransitModes = postModes,
                        pedestrianSpeed = pedSpeed,
                        via = viaParams,
                    )
                } else {
                    primary
                }
                TransitousMappers.mapPlanResponse(
                    response = response,
                    fallbackFrom = fromStation,
                    fallbackTo = toStation,
                    stationLookup = ::station,
                    includeCancelled = includeCancelled,
                )
            }
        } else {
            null
        }
        val rawMotisJourneys = motisResult?.getOrNull().orEmpty()
        val motisJourneys = if (gtfsRt != null && rawMotisJourneys.isNotEmpty()) {
            repoAttempt {
                withTimeoutOrNull(GTFS_RT_TIMEOUT_MS) {
                    gtfsRt.enrichJourneys(rawMotisJourneys, forceRefresh = isRefresh)
                }
            }.getOrNull() ?: rawMotisJourneys
        } else {
            rawMotisJourneys
        }

        val maxMerged = if (needsExtendedPool) MAX_MERGED_FEWEST_TRANSFERS else MAX_MERGED_JOURNEYS
        val merged = mergeJourneys(nsJourneys, motisJourneys, time, mode, maxMerged, isRefresh = isRefresh)

        // Partial-failure guard (C1): if NS returned empty and required Transitous fallback failed, report OFFLINE
        // and preserve lastResults rather than poisoning cache with emptyList().
        val answered = when {
            nsResult?.isSuccess == true && nsJourneys.isEmpty() && motisResult != null && motisResult.isFailure -> false
            else -> nsResult?.isSuccess == true || motisResult?.isSuccess == true
        }
        if (saveToCache && refreshGeneration.get() == requestGen) {
            routeLiveState[query.route] = when {
                !answered -> DataSourceStatus.OFFLINE
                nsJourneys.isNotEmpty() || (nsResult?.isSuccess == true && motisJourneys.isEmpty()) -> DataSourceStatus.LIVE_NS
                else -> DataSourceStatus.LIVE_OTHER
            }
            if (answered) {
                val nowMillis = nowMs()
                evictOldTrips(nowMillis)
                tripsCache[key] = CacheEntry(merged, nowMillis)
                lastResults[key.copy(minuteKey = "")] = RouteResults(merged, time)
                failures.remove("trip:${query.route}")
            } else {
                recordFailure("trip:${query.route}")
            }
            _dataRefreshEvents.update { it + 1 }
        }
        if (!answered) return null
        return withNsTrainDetails(key, merged, motisJourneys, time, requestGen, includeCancelled, saveToCache)
    }

    private fun mergeJourneys(
        nsJourneys: List<Journey>,
        motisJourneys: List<Journey>,
        time: LocalDateTime,
        mode: TimeMode,
        maxMerged: Int,
        isRefresh: Boolean = false,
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
        if (isRefresh) {
            return deduped.sortedWith(compareBy<Journey> { it.departure }.thenBy { it.arrival }.thenBy { it.transfers })
        }
        val (onSide, otherSide) = deduped.partition { journey ->
            when (mode) {
                TimeMode.DEPART -> !journey.departure.isBefore(time.minusMinutes(1)) ||
                    (!journey.plannedDeparture.isBefore(time.minusMinutes(1)) && journey.firstTransitDepartureDelayMin < 0)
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
            if (trainNorm != null && leg.mode.isTrain) {
                "TRAIN:$trainNorm:${leg.plannedDeparture}:${leg.plannedArrival}"
            } else {
                "${leg.mode.code}:${leg.lineName.lowercase()}:${leg.plannedDeparture}:${leg.plannedArrival}"
            }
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
        requestGen: Long,
        includeCancelled: Boolean,
        saveToCache: Boolean,
    ): List<Journey> {
        val planned = merged.filter { it in motisJourneys }
        if (planned.isEmpty()) return merged
        val index = stationDirectory.loadNsStationIndex() ?: return merged
        val answers = withTimeoutOrNull(NS_TRAIN_DETAILS_TIMEOUT_MS) {
            nsApi.answersForTrainsOf(
                journeys = planned,
                index = index,
                stationLookup = ::station,
                travelClass = key.travelClass,
                discount = key.discount,
            )
        } ?: return merged
        val detailed = merged.mapNotNull { journey ->
            if (journey in planned) journey.withNsTrains(answers, keepCancelled = includeCancelled) else journey
        }
        if (detailed == merged) return merged
        if (saveToCache && refreshGeneration.get() == requestGen) {
            tripsCache[key] = CacheEntry(detailed, nowMs())
            lastResults[key.copy(minuteKey = "")] = RouteResults(detailed, time)
            _dataRefreshEvents.update { it + 1 }
        }
        return detailed
    }

    override suspend fun departureRouteDetails(departure: Departure): TrainDetails? =
        departureSource.departureRouteDetails(departure)

    private fun refreshDisruptionsIfNeeded(nowMillis: Long) = disruptionFeed.refreshIfNeeded(nowMillis)

    companion object {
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
        private const val TRANSITOUS_DEFAULT_ITINERARIES = 8
        private const val TRANSITOUS_FEWEST_TRANSFERS_ITINERARIES = 12
        private const val MAX_MERGED_JOURNEYS = 14
        private const val MAX_MERGED_FEWEST_TRANSFERS = 18
        private const val GTFS_RT_TIMEOUT_MS = 6_000L
        private const val NS_TRAIN_DETAILS_TIMEOUT_MS = 6_000L
        private const val RETRY_AFTER_FAILURE_MS = 15_000L
        private const val MAX_RETRY_BACKOFF_MS = 60_000L
        private const val FAILURE_RESET_MS = 5 * 60_000L
        private const val MAX_BACKOFF_STEPS = 3
        private const val MAX_LAST_RESULTS = 40
        private const val STALE_BEFORE_MINUTES = 5L
        private const val STALE_AFTER_MINUTES = 60L
    }
}
