package nl.nanartravel.app.data.repository

import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.OvApiService
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousMappers

/** Owns live departure/arrival boards, OVapi/KV78 real-time merging, and all-mode vehicle route details. */
internal class LiveDepartureSource(
    private val nsApi: NsApiService,
    private val transitousApi: TransitousApiService?,
    private val ovApi: OvApiService?,
    private val stationDirectory: StationDirectory,
    private val apiKeyProvider: () -> String,
    private val failedRecently: (String, Long) -> Boolean,
    private val recordFailure: (String) -> Unit,
    private val clearFailure: (String) -> Unit,
    private val startOrJoin: (ConcurrentHashMap<String, Deferred<List<Departure>?>>, String, suspend () -> List<Departure>?) -> Deferred<List<Departure>?>,
    private val refreshDisruptionsIfNeeded: (Long) -> Unit,
    private val gpsCellOf: (Station) -> String?,
    private val onBoardUpdated: () -> Unit,
) {
    private data class CacheEntry<T>(val data: T, val fetchedAtMs: Long)

    /** The board of one station, worked out: which sources can answer, and the key its answer is kept under. */
    private class BoardQuery(val cacheKey: String, val statusKey: String, val nsCode: String?, val station: Station)

    private val departuresCache = ConcurrentHashMap<String, CacheEntry<List<Departure>>>()
    private val arrivalsCache = ConcurrentHashMap<String, CacheEntry<List<Departure>>>()
    private val tripDetailsCache = ConcurrentHashMap<String, CacheEntry<TrainDetails?>>()
    private val inFlightBoards = ConcurrentHashMap<String, Deferred<List<Departure>?>>()
    private val stationLiveState = ConcurrentHashMap<String, DataSourceStatus>()

    fun dataSourceForStation(stationId: String): DataSourceStatus {
        val code = stationDirectory.nsStationCode(stationId) ?: stationId.uppercase()
        return stationLiveState[code] ?: DataSourceStatus.LOADING
    }

    fun invalidateCaches() {
        departuresCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0L) }
        arrivalsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0L) }
    }

    fun departures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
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

    suspend fun fetchDepartures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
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

    fun arrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
        val st = stationDirectory.station(stationId) ?: return emptyList()
        // Only NS lists arrivals. Any other board shows its departures.
        val code = stationDirectory.nsStationCode(stationId) ?: return departures(stationId, now, limit)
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

    suspend fun fetchArrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        withContext(Dispatchers.IO) {
            val st = stationDirectory.station(stationId) ?: return@withContext emptyList()
            val code = stationDirectory.nsStationCode(stationId) ?: return@withContext fetchDepartures(stationId, now, limit)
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

    suspend fun departureRouteDetails(departure: Departure): TrainDetails? = withContext(Dispatchers.IO) {
        val rawTripId = departure.rawTripId ?: return@withContext null
        val nowMs = System.currentTimeMillis()
        tripDetailsCache[departure.tripId]
            ?.takeIf { nowMs - it.fetchedAtMs < TRIP_DETAILS_TTL_MS }
            ?.let { return@withContext it.data }
        val api = transitousApi ?: return@withContext null
        val itinerary = repoAttempt { api.trip(rawTripId) }.getOrNull() ?: return@withContext null
        val details = TransitousMappers.mapTripToDetails(itinerary, departure)
        if (tripDetailsCache.size > MAX_TRIP_DETAILS_CACHE) {
            tripDetailsCache.entries.removeIf { nowMs - it.value.fetchedAtMs > TRIP_DETAILS_TTL_MS }
        }
        tripDetailsCache[departure.tripId] = CacheEntry(details, nowMs)
        details
    }

    /** Null when no source can give this station's departures at all. */
    private fun boardQuery(stationId: String): BoardQuery? {
        val st = stationDirectory.station(stationId) ?: return null
        val code = stationDirectory.nsStationCode(stationId)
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

    private suspend fun fetchArrivalsRemote(nsCode: String, station: Station): List<Departure>? {
        val res = repoAttempt {
            nsApi.getArrivals(stationCode = nsCode, maxJourneys = 35)
                .payload?.arrivals.orEmpty()
                .mapNotNull { NsApiMappers.mapArrival(it, station) }
        }
        val list = res.getOrNull()
        stationLiveState[nsCode] = if (res.isSuccess) DataSourceStatus.LIVE_NS else DataSourceStatus.OFFLINE
        if (list != null) {
            arrivalsCache[nsCode] = CacheEntry(list, System.currentTimeMillis())
            clearFailure("arr:$nsCode")
        } else {
            recordFailure("arr:$nsCode")
        }
        onBoardUpdated()
        return list
    }

    private fun filterDepartures(list: List<Departure>, now: LocalDateTime, limit: Int): List<Departure> =
        list.filter { !it.actualTime.isBefore(now.minusMinutes(2)) }
            .sortedBy { it.actualTime }
            // The list on screen needs unique keys, and a duplicate row would crash it.
            .distinctBy { it.tripId }
            .take(limit)

    private fun triggerAsyncDeparturesFetch(board: BoardQuery) {
        startOrJoin(inFlightBoards, "dep:${board.cacheKey}") { fetchDeparturesRemote(board) }
    }

    private suspend fun fetchDeparturesRemote(board: BoardQuery): List<Departure>? {
        val nsCode = board.nsCode
        val station = board.station
        val nsResult = if (nsCode != null && apiKeyProvider().isNotBlank()) {
            repoAttempt {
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
            clearFailure("dep:${board.cacheKey}")
        } else {
            recordFailure("dep:${board.cacheKey}")
        }
        onBoardUpdated()
        return combined.takeIf { answered }
    }

    /** Departures from the regional sources: empty when there are none, null when none could be reached. */
    private suspend fun regionalDepartures(station: Station): List<Departure>? {
        if (station.isCurrentLocation) return nearbyDepartures(station)
        // A built-in train station is only known to NS, so here no regional source can answer at all.
        if (!station.isBusStop && station.stopCode == null) return null
        val stopCode = repoAttempt { stationDirectory.stopCodeFor(station) }.getOrElse { return null } ?: return emptyList()
        val fromMotis = transitousApi?.let { api ->
            repoAttempt {
                api.stoptimes(stopId = stopCode).stopTimes.orEmpty()
                    .mapNotNull { TransitousMappers.mapStoptime(it, station) }
            }
        }
        val motisDepartures = fromMotis?.getOrNull()
        if (!motisDepartures.isNullOrEmpty()) {
            return mergeOvApiRealTime(motisDepartures, stopCode, station)
        }
        val fromOvApi = ovApi?.let { api ->
            repoAttempt { OvApiService.parseStopDepartures(api.getTpcDepartures(ovApiTpc(stopCode)), station) }
        }
        return fromOvApi?.getOrNull() ?: emptyList<Departure>().takeIf { fromMotis?.isSuccess == true }
    }

    private suspend fun mergeOvApiRealTime(
        motisDepartures: List<Departure>,
        stopCode: String,
        station: Station,
    ): List<Departure> {
        val api = ovApi ?: return motisDepartures
        if (motisDepartures.none { !it.isRealTime }) return motisDepartures
        val ovDeps = repoAttempt {
            OvApiService.parseStopDepartures(api.getTpcDepartures(ovApiTpc(stopCode)), station)
        }.getOrNull().orEmpty()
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
        return repoAttempt {
            api.nearbyStoptimes("${at.lat},${at.lng}", NEARBY_RADIUS_METERS, NEARBY_COUNT).stopTimes.orEmpty().mapNotNull { dto ->
                TransitousMappers.mapStoptime(dto, station)?.let { departure ->
                    departure.copy(note = listOfNotNull(dto.place?.name?.trim(), departure.note).joinToString(" · "))
                }
            }
        }.getOrNull()
    }

    private companion object {
        const val CACHE_TTL_MS = 45_000L
        const val EVICT_AFTER_MS = 10 * 60_000L
        const val NEARBY_RADIUS_METERS = 400
        const val NEARBY_COUNT = 40
        const val MAX_BOARD_CACHE = 30
        const val MAX_TRIP_DETAILS_CACHE = 60
        const val TRIP_DETAILS_TTL_MS = 120_000L
    }
}
