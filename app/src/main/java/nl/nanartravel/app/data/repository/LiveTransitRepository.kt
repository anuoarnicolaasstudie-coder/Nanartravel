package nl.nanartravel.app.data.repository

import android.os.Looper
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
    )

    private val tripsCache = ConcurrentHashMap<TripKey, CacheEntry<List<Journey>>>()
    private val departuresCache = ConcurrentHashMap<String, CacheEntry<List<Departure>>>()
    private val arrivalsCache = ConcurrentHashMap<String, CacheEntry<List<Departure>>>()
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val routeLiveState = ConcurrentHashMap<String, DataSourceStatus>()
    private val stationLiveState = ConcurrentHashMap<String, DataSourceStatus>()

    @Volatile
    private var nsStationIndex: NsStationIndex? = null

    /** The last answer per search, whatever the minute: it bridges a refresh and a lost connection. */
    private val lastResults = ConcurrentHashMap<TripKey, RouteResults>()
    private data class RouteResults(val journeys: List<Journey>, val searchedFor: LocalDateTime)

    /** When a source last failed, so a lost connection does not mean a new request every second. */
    private val failedAtMs = ConcurrentHashMap<String, Long>()
    private val resolvedStopCodes = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedDisruptions: CacheEntry<List<Disruption>>? = null
    private val stationDisruptionsCache = ConcurrentHashMap<String, CacheEntry<List<Disruption>>>()

    override fun registerDynamicStation(station: Station) {
        dynamicStations[station.id.lowercase()] = station
        dynamicStations[station.id] = station
        _dataRefreshEvents.update { it + 1 }
    }

    override fun station(id: String): Station? =
        dynamicStations[id] ?: dynamicStations[id.lowercase()] ?: searchedStations[id.lowercase()] ?: catalog.station(id)

    internal fun nsStationCode(stationId: String): String? {
        val st = station(stationId.lowercase()) ?: return null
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
        val found = runCatching {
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
        remote.forEach { searchedStations[it.id.lowercase()] = it }
        // Stops go before addresses and shops, and in this order a built-in station hides its own search
        // result, and the station of Dordrecht hides the city of the same name instead of the other way round.
        (local + remote)
            .sortedBy { it.isAddress }
            .distinctBy { it.name.stationNameKey() }
    }

    /** Downloaded once. A search does not wait long for it: the station then just stays on the other source. */
    private suspend fun loadNsStationIndex(): NsStationIndex? {
        nsStationIndex?.let { return it }
        if (apiKeyProvider().isBlank()) return null
        return withTimeoutOrNull(NS_INDEX_TIMEOUT_MS) {
            runCatching { NsStationIndex(nsApi.getStations().payload.orEmpty()) }.getOrNull()
        }?.also { nsStationIndex = it }
    }

    override suspend fun forceRefresh() = withContext(Dispatchers.IO) {
        tripsCache.clear()
        // Expired, not removed: what is on screen stays there if the refresh fails.
        departuresCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0) }
        arrivalsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0) }
        failedAtMs.clear()
        cachedDisruptions = null
        stationDisruptionsCache.clear()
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

    private fun failedRecently(source: String, nowMs: Long): Boolean =
        failedAtMs[source]?.let { nowMs - it < RETRY_AFTER_FAILURE_MS } == true

    override fun planJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
    ): List<Journey> {
        val fromStation = station(fromId) ?: return emptyList()
        val toStation = station(toId) ?: return emptyList()
        if (fromStation.id.equals(toStation.id, ignoreCase = true) && !fromStation.isCurrentLocation) {
            return emptyList()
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
            return emptyList()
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
        )
        val nowMs = System.currentTimeMillis()
        val cached = tripsCache[key]
        if (cached != null && nowMs - cached.fetchedAtMs < CACHE_TTL_MS) {
            return attachDisruptions(cached.data)
        }

        refreshDisruptionsIfNeeded(nowMs)
        if (!failedRecently("trip:$fromCode->$toCode", nowMs)) {
            if (!isMainThread()) {
                val fetched = runBlocking(Dispatchers.IO) {
                    fetchTripsRemote(key, fromStation, toStation, minuteBucket, mode, canCallNs, canCallTransitous)
                }
                if (fetched != null) return attachDisruptions(fetched)
            } else {
                triggerAsyncTripFetch(key, fromStation, toStation, minuteBucket, mode, canCallNs, canCallTransitous)
            }
        }
        return attachDisruptions(cached?.data ?: recentResults(key, minuteBucket).orEmpty())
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

    override fun departures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
        val st = station(stationId) ?: return emptyList()
        val code = nsStationCode(stationId)
        val cacheKey = code ?: st.id.uppercase()
        val canCallNs = apiKeyProvider().isNotBlank() && code != null
        val nearMe = st.isCurrentLocation && st.location != null
        val canCallRegional = (st.isBusStop || st.stopCode != null || nearMe) && (transitousApi != null || ovApi != null)
        if (!canCallNs && !canCallRegional) {
            stationLiveState[cacheKey] = DataSourceStatus.OFFLINE
            return emptyList()
        }

        val nowMs = System.currentTimeMillis()
        val cached = departuresCache[cacheKey]
        if (cached != null && nowMs - cached.fetchedAtMs < CACHE_TTL_MS) {
            return filterDepartures(cached.data, now, limit)
        }

        refreshDisruptionsIfNeeded(nowMs)
        if (!failedRecently("dep:$cacheKey", nowMs)) {
            if (!isMainThread()) {
                val fetched = runBlocking(Dispatchers.IO) { fetchDeparturesRemote(cacheKey, code, st) }
                if (fetched != null) return filterDepartures(fetched, now, limit)
            } else {
                triggerAsyncDeparturesFetch(cacheKey, code, st)
            }
        }
        return cached?.data?.let { filterDepartures(it, now, limit) }.orEmpty()
    }

    override fun arrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
        val st = station(stationId) ?: return emptyList()
        val code = nsStationCode(stationId) ?: return departures(stationId, now, limit)
        if (apiKeyProvider().isBlank()) return emptyList()
        val nowMs = System.currentTimeMillis()
        val cached = arrivalsCache[code]
        if (cached != null && nowMs - cached.fetchedAtMs < CACHE_TTL_MS) {
            return filterDepartures(cached.data, now, limit)
        }
        val lockKey = "arr:$code"
        if (!failedRecently(lockKey, nowMs)) {
            if (!isMainThread()) {
                val fetched = runBlocking(Dispatchers.IO) { fetchArrivalsRemote(code, st) }
                if (fetched != null) return filterDepartures(fetched, now, limit)
            } else if (inFlightKeys.add(lockKey)) {
                ioScope.launch {
                    try {
                        fetchArrivalsRemote(code, st)
                    } finally {
                        inFlightKeys.remove(lockKey)
                    }
                }
            }
        }
        return cached?.data?.let { filterDepartures(it, now, limit) }.orEmpty()
    }

    private suspend fun fetchArrivalsRemote(nsCode: String, station: Station): List<Departure>? {
        val res = runCatching {
            nsApi.getArrivals(stationCode = nsCode, maxJourneys = 35)
                .payload?.arrivals.orEmpty()
                .mapNotNull { NsApiMappers.mapArrival(it, station) }
        }
        val list = res.getOrNull()
        stationLiveState[nsCode] = if (res.isSuccess) DataSourceStatus.LIVE_NS else DataSourceStatus.OFFLINE
        if (list != null) {
            arrivalsCache[nsCode] = CacheEntry(list, System.currentTimeMillis())
            failedAtMs.remove("arr:$nsCode")
        } else {
            failedAtMs["arr:$nsCode"] = System.currentTimeMillis()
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
            if (inFlightKeys.add(lockKey)) {
                ioScope.launch {
                    try {
                        val res = runCatching { nsApi.getStationDisruptions(code) }
                        if (res.isSuccess) {
                            val mapped = res.getOrNull().orEmpty().mapNotNull(NsApiMappers::mapDisruption)
                            stationDisruptionsCache[code] = CacheEntry(mapped, System.currentTimeMillis())
                            failedAtMs.remove(lockKey)
                            _dataRefreshEvents.update { it + 1 }
                        } else {
                            failedAtMs[lockKey] = System.currentTimeMillis()
                        }
                    } finally {
                        inFlightKeys.remove(lockKey)
                    }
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

    private fun triggerAsyncTripFetch(
        key: TripKey,
        fromStation: Station,
        toStation: Station,
        time: LocalDateTime,
        mode: TimeMode,
        canCallNs: Boolean,
        canCallTransitous: Boolean,
    ) {
        val lockKey = "trip:$key"
        if (!inFlightKeys.add(lockKey)) return
        ioScope.launch {
            try {
                fetchTripsRemote(key, fromStation, toStation, time, mode, canCallNs, canCallTransitous)
            } finally {
                inFlightKeys.remove(lockKey)
            }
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
            runCatching {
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

        val motisResult = if (canCallTransitous && (nsJourneys.isEmpty() || fromStation.isBusStop || toStation.isBusStop || fromStation.isCurrentLocation || toStation.isCurrentLocation)) {
            runCatching {
                val response = transitousApi!!.plan(
                    fromPlace = TransitousMappers.formatPlaceParam(fromStation),
                    toPlace = TransitousMappers.formatPlaceParam(toStation),
                    time = NsApiMappers.formatQueryDateTime(time),
                    arriveBy = mode == TimeMode.ARRIVE,
                    minTransferTime = key.transferBufferMinutes.takeIf { it > 0 },
                    pedestrianProfile = if (key.accessible) "WHEELCHAIR" else null,
                )
                response.itineraries.orEmpty()
                    .mapNotNull { TransitousMappers.mapItinerary(it, fromStation, toStation, ::station) }
            }
        } else {
            null
        }
        val motisJourneys = motisResult?.getOrNull().orEmpty()

        val merged = (nsJourneys + motisJourneys)
            .distinctBy { "${it.departure}-${it.arrival}-${it.transitLegs.firstOrNull()?.lineName}" }
            .sortedBy { it.departure }
            .take(8)

        val route = "${key.fromKey}->${key.toKey}"
        // A source that answers "no journeys" is live data too. Only silence from all of them is offline.
        val answered = nsResult?.isSuccess == true || motisResult?.isSuccess == true
        routeLiveState[route] = when {
            !answered -> DataSourceStatus.OFFLINE
            nsJourneys.isNotEmpty() || (nsResult?.isSuccess == true && motisJourneys.isEmpty()) -> DataSourceStatus.LIVE_NS
            else -> DataSourceStatus.LIVE_OTHER
        }
        if (answered) {
            tripsCache[key] = CacheEntry(merged, System.currentTimeMillis())
            lastResults[key.copy(minuteKey = "")] = RouteResults(merged, time)
            failedAtMs.remove("trip:$route")
        } else {
            failedAtMs["trip:$route"] = System.currentTimeMillis()
        }
        _dataRefreshEvents.update { it + 1 }
        if (!answered) return null
        return withNsTrainDetails(key, merged, motisJourneys, time)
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
        val answers = nsApi.answersForTrainsOf(planned, index, ::station)
        val detailed = merged.mapNotNull { journey -> if (journey in planned) journey.withNsTrains(answers) else journey }
        if (detailed == merged) return merged
        tripsCache[key] = CacheEntry(detailed, System.currentTimeMillis())
        lastResults[key.copy(minuteKey = "")] = RouteResults(detailed, time)
        _dataRefreshEvents.update { it + 1 }
        return detailed
    }

    private fun triggerAsyncDeparturesFetch(cacheKey: String, nsCode: String?, station: Station) {
        val lockKey = "dep:$cacheKey"
        if (!inFlightKeys.add(lockKey)) return
        ioScope.launch {
            try {
                fetchDeparturesRemote(cacheKey, nsCode, station)
            } finally {
                inFlightKeys.remove(lockKey)
            }
        }
    }

    private suspend fun fetchDeparturesRemote(
        cacheKey: String,
        nsCode: String?,
        station: Station,
    ): List<Departure>? {
        val nsResult = if (nsCode != null && apiKeyProvider().isNotBlank()) {
            runCatching {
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
        stationLiveState[cacheKey] = when {
            !answered -> DataSourceStatus.OFFLINE
            nsDeps.isNotEmpty() || (nsResult?.isSuccess == true && regionalDeps.isNullOrEmpty()) -> DataSourceStatus.LIVE_NS
            else -> DataSourceStatus.LIVE_OTHER
        }
        if (answered) {
            departuresCache[cacheKey] = CacheEntry(combined, System.currentTimeMillis())
            failedAtMs.remove("dep:$cacheKey")
        } else {
            failedAtMs["dep:$cacheKey"] = System.currentTimeMillis()
        }
        _dataRefreshEvents.update { it + 1 }
        return combined.takeIf { answered }
    }

    /** Departures from the regional sources: empty when there are none, null when none could be reached. */
    private suspend fun regionalDepartures(station: Station): List<Departure>? {
        if (station.isCurrentLocation) return nearbyDepartures(station)
        // A built-in train station is only known to NS, so here no regional source can answer at all.
        if (!station.isBusStop && station.stopCode == null) return null
        val stopCode = runCatching { stopCodeFor(station) }.getOrElse { return null } ?: return emptyList()
        val fromMotis = transitousApi?.let { api ->
            runCatching {
                api.stoptimes(stopId = stopCode).stopTimes.orEmpty()
                    .mapNotNull { TransitousMappers.mapStoptime(it, station) }
            }
        }
        val motisDepartures = fromMotis?.getOrNull()
        if (!motisDepartures.isNullOrEmpty()) return motisDepartures
        val fromOvApi = ovApi?.let { api ->
            runCatching { OvApiService.parseStopDepartures(api.getTpcDepartures(stopCode), station) }
        }
        return fromOvApi?.getOrNull() ?: emptyList<Departure>().takeIf { fromMotis?.isSuccess == true }
    }

    /**
     * "Near me": departures from every stop around the GPS position in one list. Each row says which stop it leaves
     * from, because the board itself is no stop. Null when Transitous cannot be reached.
     */
    private suspend fun nearbyDepartures(station: Station): List<Departure>? {
        val api = transitousApi ?: return null
        val at = station.location ?: return null
        return runCatching {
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
        if (!inFlightKeys.add("disruptions")) return
        ioScope.launch {
            try {
                refreshDisruptionsSync()
            } finally {
                inFlightKeys.remove("disruptions")
            }
        }
    }

    private suspend fun refreshDisruptionsSync() {
        if (apiKeyProvider().isBlank()) return
        val list = runCatching { nsApi.getDisruptions(isActive = true) }.getOrNull().orEmpty()
        val mapped = list.mapNotNull(NsApiMappers::mapDisruption)
        cachedDisruptions = CacheEntry(mapped, System.currentTimeMillis())
        _dataRefreshEvents.update { it + 1 }
    }

    private fun isMainThread(): Boolean =
        runCatching { Looper.getMainLooper()?.thread == Thread.currentThread() }.getOrDefault(false)

    companion object {
        private const val CACHE_TTL_MS = 45_000L
        private const val TRANSITOUS_REFRESH_MINUTES = 3
        private const val NEARBY_RADIUS_METERS = 400
        private const val NEARBY_COUNT = 40
        private const val DISRUPTION_TTL_MS = 120_000L
        private const val RETRY_AFTER_FAILURE_MS = 15_000L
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
