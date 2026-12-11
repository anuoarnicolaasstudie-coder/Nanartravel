package nl.nanartravel.app.data.repository

import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.model.stationNameKey
import nl.nanartravel.app.data.remote.GtfsRtSource
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.OvApiService
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousMappers
import nl.nanartravel.app.util.delayMinutesBetween
import nl.nanartravel.app.util.nlNow

/** Owns live departure/arrival boards, OpenOV GTFS-RT & OVapi/KV78 real-time merging, and all-mode vehicle route details. */
internal class LiveDepartureSource(
    private val nsApi: NsApiService,
    private val transitousApi: TransitousApiService?,
    private val ovApi: OvApiService?,
    private val gtfsRt: GtfsRtSource? = null,
    private val stationDirectory: StationDirectory,
    private val apiKeyProvider: () -> String,
    private val failedRecently: (String, Long) -> Boolean,
    private val recordFailure: (String) -> Unit,
    private val clearFailure: (String) -> Unit,
    private val clearFailuresByPrefix: (String) -> Unit = {},
    private val startOrJoin: (ConcurrentHashMap<String, Deferred<List<Departure>?>>, String, suspend () -> List<Departure>?) -> Deferred<List<Departure>?>,
    private val refreshDisruptionsIfNeeded: (Long) -> Unit,
    private val gpsCellOf: (Station) -> String?,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val nowDateTime: () -> LocalDateTime = ::nlNow,
    private val onBoardUpdated: () -> Unit,
) {
    private data class CacheEntry<T>(
        val data: T,
        val fetchedAtMs: Long,
        val ttlMs: Long = CACHE_TTL_MS,
    )

    /** The board of one station, worked out: which sources can answer, and the key its answer is kept under. */
    private class BoardQuery(
        val cacheKey: String,
        val statusKey: String,
        val nsCode: String?,
        val station: Station,
        val queryTime: LocalDateTime?,
        val canCallRegional: Boolean,
    )

    private data class RegionalBoardResult(
        val departures: List<Departure>,
        val rtDegraded: Boolean,
    )

    private val departuresCache = ConcurrentHashMap<String, CacheEntry<List<Departure>>>()
    private val arrivalsCache = ConcurrentHashMap<String, CacheEntry<List<Departure>>>()
    private val tripDetailsCache = ConcurrentHashMap<String, CacheEntry<TrainDetails?>>()
    private val inFlightBoards = ConcurrentHashMap<String, Deferred<List<Departure>?>>()
    private val stationLiveState = ConcurrentHashMap<String, DataSourceStatus>()
    private val boardGeneration = AtomicLong(0L)

    fun dataSourceForStation(stationId: String): DataSourceStatus {
        val st = stationDirectory.station(stationId)
        val code = stationDirectory.nsStationCode(stationId)
        val key = if (st != null) statusKeyFor(st, code) else (code ?: stationId.uppercase())
        return stationLiveState[key] ?: DataSourceStatus.LOADING
    }

    fun invalidateCaches() = expireAll()

    fun expireAll() {
        boardGeneration.incrementAndGet()
        val staleAt = nowMs() - EVICT_AFTER_MS + 60_000L
        departuresCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = minOf(entry.fetchedAtMs, staleAt)) }
        arrivalsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = minOf(entry.fetchedAtMs, staleAt)) }
        inFlightBoards.clear()
        tripDetailsCache.clear()
        clearFailuresByPrefix("dep:")
        clearFailuresByPrefix("arr:")
    }

    fun departures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
        val board = boardQuery(stationId, now) ?: return emptyList()
        val nowMillis = nowMs()
        val cached = departuresCache[board.cacheKey]
        cached.ifFresh(nowMillis)?.let { return filterDepartures(it, now, limit, board.queryTime != null) }
        refreshDisruptionsIfNeeded(nowMillis)
        if (!failedRecently("dep:${board.cacheKey}", nowMillis)) {
            triggerAsyncDeparturesFetch(board)
        }
        return cached?.data?.let { filterDepartures(it, now, limit, board.queryTime != null) }.orEmpty()
    }

    suspend fun fetchDepartures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        withContext(Dispatchers.IO) {
            val board = boardQuery(stationId, now) ?: return@withContext emptyList()
            val nowMillis = nowMs()
            val cached = departuresCache[board.cacheKey]
            cached.ifFresh(nowMillis)?.let { return@withContext filterDepartures(it, now, limit, board.queryTime != null) }
            refreshDisruptionsIfNeeded(nowMillis)
            val lockKey = "dep:${board.cacheKey}"
            val existing = inFlightBoards[lockKey]
            val fetched = when {
                existing != null -> existing.await()
                failedRecently(lockKey, nowMillis) -> null
                else -> {
                    val gen = boardGeneration.get()
                    startOrJoin(inFlightBoards, lockKey) { fetchDeparturesRemote(board, gen) }.await()
                }
            }
            (fetched ?: cached?.data)?.let { filterDepartures(it, now, limit, board.queryTime != null) }.orEmpty()
        }

    fun arrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
        val st = stationDirectory.station(stationId) ?: return emptyList()
        // Only NS lists arrivals. Any other board shows its departures.
        val code = stationDirectory.nsStationCode(stationId) ?: return departures(stationId, now, limit)
        if (apiKeyProvider().isBlank()) return emptyList()
        val nowMillis = nowMs()
        val cached = arrivalsCache[code]
        cached.ifFresh(nowMillis)?.let { return filterDepartures(it, now, limit, explicitWindow = false) }
        val lockKey = "arr:$code"
        if (!failedRecently(lockKey, nowMillis)) {
            val gen = boardGeneration.get()
            startOrJoin(inFlightBoards, lockKey) { fetchArrivalsRemote(code, st, gen) }
        }
        return cached?.data?.let { filterDepartures(it, now, limit, explicitWindow = false) }.orEmpty()
    }

    suspend fun fetchArrivals(stationId: String, now: LocalDateTime, limit: Int): List<Departure> =
        withContext(Dispatchers.IO) {
            val st = stationDirectory.station(stationId) ?: return@withContext emptyList()
            val code = stationDirectory.nsStationCode(stationId) ?: return@withContext fetchDepartures(stationId, now, limit)
            if (apiKeyProvider().isBlank()) return@withContext emptyList()
            val nowMillis = nowMs()
            val cached = arrivalsCache[code]
            cached.ifFresh(nowMillis)?.let { return@withContext filterDepartures(it, now, limit, explicitWindow = false) }
            val lockKey = "arr:$code"
            val existing = inFlightBoards[lockKey]
            val fetched = when {
                existing != null -> existing.await()
                failedRecently(lockKey, nowMillis) -> null
                else -> {
                    val gen = boardGeneration.get()
                    startOrJoin(inFlightBoards, lockKey) { fetchArrivalsRemote(code, st, gen) }.await()
                }
            }
            (fetched ?: cached?.data)?.let { filterDepartures(it, now, limit, explicitWindow = false) }.orEmpty()
        }

    suspend fun departureRouteDetails(departure: Departure): TrainDetails? = withContext(Dispatchers.IO) {
        val rawTripId = departure.rawTripId ?: return@withContext null
        val nowMillis = nowMs()
        tripDetailsCache[departure.tripId]
            ?.takeIf { nowMillis - it.fetchedAtMs < TRIP_DETAILS_TTL_MS }
            ?.let { return@withContext it.data }
        val api = transitousApi ?: return@withContext null
        val itinerary = repoAttempt { api.trip(rawTripId) }.getOrNull() ?: return@withContext null
        val details = TransitousMappers.mapTripToDetails(itinerary, departure)
        if (tripDetailsCache.size > MAX_TRIP_DETAILS_CACHE) {
            tripDetailsCache.entries.removeIf { nowMillis - it.value.fetchedAtMs > TRIP_DETAILS_TTL_MS }
        }
        tripDetailsCache[departure.tripId] = CacheEntry(details, nowMillis, TRIP_DETAILS_TTL_MS)
        details
    }

    private fun statusKeyFor(station: Station, nsCode: String?): String {
        val base = nsCode ?: station.id.uppercase()
        return if (station.isCurrentLocation) {
            gpsCellOf(station)?.let { "$base@$it" } ?: base
        } else {
            base
        }
    }

    /** Null when no source can give this station's departures at all. */
    private fun boardQuery(stationId: String, now: LocalDateTime): BoardQuery? {
        val st = stationDirectory.station(stationId) ?: return null
        val code = stationDirectory.nsStationCode(stationId)
        val statusKey = statusKeyFor(st, code)
        val canCallNs = apiKeyProvider().isNotBlank() && code != null
        val nearMe = st.isCurrentLocation && st.location != null
        val canCallRegional = (st.isBusStop || st.stopCode != null || nearMe) && (transitousApi != null || ovApi != null)
        if (!canCallNs && !canCallRegional) {
            stationLiveState[statusKey] = DataSourceStatus.OFFLINE
            return null
        }
        val currentNow = nowDateTime()
        // Only regional stoptimes accepts a time query parameter; NS departures always returns the live board.
        val queryTime = if (canCallRegional && (now.isBefore(currentNow.minusMinutes(1)) || now.isAfter(currentNow.plusMinutes(EXPLICIT_WINDOW_FUTURE_MINUTES)))) {
            now.withSecond(0).withNano(0)
        } else {
            null
        }
        val cacheKey = if (queryTime != null) "$statusKey@t:$queryTime" else statusKey
        return BoardQuery(cacheKey, statusKey, code, st, queryTime, canCallRegional)
    }

    private fun <T> CacheEntry<T>?.ifFresh(nowMillis: Long): T? =
        this?.takeIf { nowMillis - it.fetchedAtMs < it.ttlMs }?.data

    private suspend fun fetchArrivalsRemote(nsCode: String, station: Station, requestGen: Long): List<Departure>? {
        val res = repoAttempt {
            val mapped = nsApi.getArrivals(stationCode = nsCode, maxJourneys = 35)
                .payload?.arrivals.orEmpty()
                .mapNotNull { NsApiMappers.mapArrival(it, station) }
            if (gtfsRt != null && mapped.any { !it.rawTripId.isNullOrBlank() }) {
                repoAttempt { gtfsRt.enrichDepartures(mapped, stopCode = station.stopCode) }.getOrNull() ?: mapped
            } else {
                mapped
            }
        }
        val list = res.getOrNull()
        if (boardGeneration.get() == requestGen) {
            stationLiveState[nsCode] = if (res.isSuccess) DataSourceStatus.LIVE_NS else DataSourceStatus.OFFLINE
            if (list != null) {
                arrivalsCache[nsCode] = CacheEntry(list, nowMs(), CACHE_TTL_MS)
                clearFailure("arr:$nsCode")
            } else {
                recordFailure("arr:$nsCode")
            }
            onBoardUpdated()
        }
        return list
    }

    private fun filterDepartures(
        list: List<Departure>,
        now: LocalDateTime,
        limit: Int,
        explicitWindow: Boolean,
    ): List<Departure> {
        val filtered = if (explicitWindow) {
            // Explicit time-window leg check: keep early-departed rides (>2 min early) so live refresh can match them.
            list.filter { !it.actualTime.isBefore(now.minusMinutes(10)) || !it.plannedTime.isBefore(now.minusMinutes(5)) }
        } else {
            // Live board: also keep rides whose planned departure is still upcoming even if they departed >2 min early.
            list.filter {
                !it.actualTime.isBefore(now.minusMinutes(2)) ||
                    (!it.plannedTime.isBefore(now.minusMinutes(2)) && it.delayMin < 0)
            }
        }
        return filtered
            .sortedBy { it.actualTime }
            // The list on screen needs unique keys, and a duplicate row would crash it.
            .distinctBy { it.tripId }
            .take(limit)
    }

    private fun triggerAsyncDeparturesFetch(board: BoardQuery) {
        val gen = boardGeneration.get()
        startOrJoin(inFlightBoards, "dep:${board.cacheKey}") { fetchDeparturesRemote(board, gen) }
    }

    private suspend fun fetchDeparturesRemote(board: BoardQuery, requestGen: Long): List<Departure>? {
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
        val shouldQueryRegional = nsDeps.isEmpty() && board.canCallRegional
        val regionalResult = if (shouldQueryRegional) regionalDepartures(station, board.queryTime) else null

        // Partial-failure guard (C1): if NS returned empty and the required regional fallback failed, do not poison cache.
        val answered = when {
            nsResult?.isSuccess == true && nsDeps.isEmpty() && shouldQueryRegional && regionalResult == null -> false
            else -> nsResult?.isSuccess == true || regionalResult != null
        }
        val regionalDeps = regionalResult?.departures.orEmpty()
        val combined = (nsDeps + regionalDeps).sortedBy { it.actualTime }
        val ttlMs = if (regionalResult?.rtDegraded == true) DEGRADED_RT_TTL_MS else CACHE_TTL_MS

        if (boardGeneration.get() == requestGen) {
            if (!board.canCallRegional || board.queryTime == null || answered || stationLiveState[board.statusKey] == null) {
                stationLiveState[board.statusKey] = when {
                    !answered -> DataSourceStatus.OFFLINE
                    nsDeps.isNotEmpty() || (nsResult?.isSuccess == true && regionalDeps.isEmpty()) -> DataSourceStatus.LIVE_NS
                    else -> DataSourceStatus.LIVE_OTHER
                }
            }
            if (answered) {
                val nowMillis = nowMs()
                if (departuresCache.size > MAX_BOARD_CACHE) {
                    departuresCache.entries.removeIf { nowMillis - it.value.fetchedAtMs > EVICT_AFTER_MS }
                }
                departuresCache[board.cacheKey] = CacheEntry(combined, nowMillis, ttlMs)
                clearFailure("dep:${board.cacheKey}")
            } else {
                recordFailure("dep:${board.cacheKey}")
            }
            onBoardUpdated()
        }
        return combined.takeIf { answered }
    }

    /** Departures from regional sources: empty when there are none, null when unreachable. */
    private suspend fun regionalDepartures(station: Station, queryTime: LocalDateTime?): RegionalBoardResult? {
        if (station.isCurrentLocation) return nearbyDepartures(station)
        // A built-in train station is only known to NS, so here no regional source can answer at all.
        if (!station.isBusStop && station.stopCode == null) return null
        val stopCode = repoAttempt { stationDirectory.stopCodeFor(station) }.getOrElse { return null }
            ?: return RegionalBoardResult(emptyList(), rtDegraded = false)
        val timeParam = queryTime?.let(NsApiMappers::formatQueryDateTime)
        val fromMotis = transitousApi?.let { api ->
            repoAttempt {
                api.stoptimes(stopId = stopCode, time = timeParam).stopTimes.orEmpty()
                    .mapNotNull { TransitousMappers.mapStoptime(it, station) }
            }
        }
        val motisDepartures = fromMotis?.getOrNull()
        if (!motisDepartures.isNullOrEmpty()) {
            var rtFailed = false
            val afterGtfsRt = if (gtfsRt != null) {
                val res = repoAttempt { gtfsRt.enrichDepartures(motisDepartures, stopCode = stopCode) }
                if (res.isFailure) rtFailed = true
                res.getOrNull() ?: motisDepartures
            } else {
                motisDepartures
            }
            val gtfsRtUpdatedIds = motisDepartures.zip(afterGtfsRt)
                .mapNotNull { (before, after) -> after.tripId.takeIf { before != after } }
                .toSet()
            val (merged, ovFailed) = mergeOvApiRealTime(afterGtfsRt, stopCode, station, gtfsRtUpdatedIds)
            if (ovFailed) rtFailed = true
            return RegionalBoardResult(merged, rtDegraded = rtFailed && merged.any { !it.isRealTime })
        }
        val fromOvApi = ovApi?.let { api ->
            ovApiTpc(stopCode)?.let { tpc ->
                repoAttempt { OvApiService.parseStopDepartures(api.getTpcDepartures(tpc), station) }
            }
        }
        val ovDeps = fromOvApi?.getOrNull()
        return when {
            ovDeps != null -> RegionalBoardResult(ovDeps, rtDegraded = false)
            fromMotis?.isSuccess == true -> RegionalBoardResult(emptyList(), rtDegraded = false)
            else -> null
        }
    }

    private suspend fun mergeOvApiRealTime(
        motisDepartures: List<Departure>,
        stopCode: String,
        station: Station,
        gtfsRtUpdatedIds: Set<String> = emptySet(),
    ): Pair<List<Departure>, Boolean> {
        val api = ovApi ?: return motisDepartures to false
        val tpc = ovApiTpc(stopCode) ?: return motisDepartures to false
        // Query KV6 when any row was not freshly enriched by direct OpenOV GTFS-RT (Transitous realTime=true can be
        // stale PROPAGATED 0-diff telemetry that live KV78 should override).
        if (motisDepartures.all { it.tripId in gtfsRtUpdatedIds }) return motisDepartures to false
        val ovRes = repoAttempt {
            OvApiService.parseStopPasses(api.getTpcDepartures(tpc), station)
        }
        if (ovRes.isFailure) return motisDepartures to true
        val ovPasses = ovRes.getOrNull().orEmpty().filter { it.departure.isRealTime }
        if (ovPasses.isEmpty()) return motisDepartures to false
        val merged = motisDepartures.map { dep ->
            if (dep.tripId in gtfsRtUpdatedIds) return@map dep
            // Live Dutch GTFS-vs-KV78 timetables can differ by ~2 min (e.g. +1m43s..+2m08s on U-OV buses),
            // so match within <= 3 min picking the closest (mode, line, direction) pass and compute delay
            // directly from MOTIS plannedTime -> KV78 expectedTime.
            val match = ovPasses
                .filter { pass ->
                    val ov = pass.departure
                    ov.mode == dep.mode &&
                        ov.badgeLabel.equals(dep.badgeLabel, ignoreCase = true) &&
                        abs(Duration.between(dep.plannedTime, ov.plannedTime).seconds) <= KV78_MATCH_WINDOW_SECONDS &&
                        directionsCompatible(dep.destination, ov.destination)
                }
                .minByOrNull { pass -> abs(Duration.between(dep.plannedTime, pass.departure.plannedTime).seconds) }
            if (match == null) {
                dep
            } else {
                val ov = match.departure
                val delayFromMotisPlanned = delayMinutesBetween(dep.plannedTime, match.expectedTime)
                dep.copy(
                    delayMin = delayFromMotisPlanned,
                    cancelled = dep.cancelled || ov.cancelled,
                    isRealTime = true,
                    departed = dep.departed || ov.departed,
                    platform = ov.platform.takeUnless { it == "—" } ?: dep.platform,
                    operator = if (dep.operator == Operator.OTHER && ov.operator != Operator.OTHER) ov.operator else dep.operator,
                )
            }
        }
        return merged to false
    }

    /**
     * "Near me": departures from every stop around the GPS position in one list. Each row says which stop it leaves
     * from, because the board itself is no stop. Null when Transitous cannot be reached.
     */
    private suspend fun nearbyDepartures(station: Station): RegionalBoardResult? {
        val api = transitousApi ?: return null
        val at = station.location ?: return null
        val stopCodesByTripId = HashMap<String, String>()
        val motisDeps = repoAttempt {
            api.nearbyStoptimes("${at.lat},${at.lng}", NEARBY_RADIUS_METERS, NEARBY_COUNT).stopTimes.orEmpty().mapNotNull { dto ->
                TransitousMappers.mapStoptime(dto, station)?.let { departure ->
                    dto.place?.stopId?.trim()?.takeIf { it.isNotEmpty() }?.let { stopCodesByTripId[departure.tripId] = it }
                    departure.copy(note = listOfNotNull(dto.place?.name?.trim(), departure.note).joinToString(" · "))
                }
            }
        }.getOrNull() ?: return null
        if (motisDeps.isEmpty() || gtfsRt == null) {
            return RegionalBoardResult(motisDeps, rtDegraded = false)
        }
        val rtRes = repoAttempt {
            gtfsRt.enrichDepartures(motisDeps, stopCode = null, stopCodesByTripId = stopCodesByTripId)
        }
        val enriched = rtRes.getOrNull() ?: motisDeps
        return RegionalBoardResult(enriched, rtDegraded = rtRes.isFailure && enriched.any { !it.isRealTime })
    }

    internal companion object {
        const val CACHE_TTL_MS = 45_000L
        const val DEGRADED_RT_TTL_MS = 15_000L
        const val EVICT_AFTER_MS = 10 * 60_000L
        const val NEARBY_RADIUS_METERS = 400
        const val NEARBY_COUNT = 40
        const val MAX_BOARD_CACHE = 30
        const val MAX_TRIP_DETAILS_CACHE = 60
        const val TRIP_DETAILS_TTL_MS = 120_000L
        const val EXPLICIT_WINDOW_FUTURE_MINUTES = 5L
        const val KV78_MATCH_WINDOW_SECONDS = 180L

        private val HEADSIGN_STOP_WORDS = setOf("station", "centraal", "via", "naar", "bij", "het", "den", "van", "der")

        /**
         * Returns a verified 8-digit BISON TimingPointCode for OVapi `/tpc/`, or null for 7-digit OpenOV
         * internal stop_ids, `NL:S:` StopPlace IDs, or `stoparea:` IDs that would produce 404 or wrong stops.
         */
        internal fun ovApiTpc(stopCode: String): String? {
            val trimmed = stopCode.trim()
            if (trimmed.length == 8 && trimmed.all { it.isDigit() }) return trimmed
            if (trimmed.contains("NL:S:", ignoreCase = true) || trimmed.contains("stoparea:", ignoreCase = true)) {
                return null
            }
            val tail = trimmed.substringAfterLast('_').substringAfterLast(':')
            return tail.takeIf { it.length == 8 && it.all { ch -> ch.isDigit() } }
        }

        /** Verifies MOTIS headsign and OVapi `DestinationName50` refer to the same direction of travel. */
        internal fun directionsCompatible(a: String, b: String): Boolean {
            val rawA = a.trim()
            val rawB = b.trim()
            if (rawA.isEmpty() || rawB.isEmpty()) return true
            val keyA = rawA.stationNameKey()
            val keyB = rawB.stationNameKey()
            if (keyA.isEmpty() || keyB.isEmpty()) return true
            if (keyA == keyB) return true
            val tailA = rawA.substringAfter(',', rawA).stationNameKey()
            val tailB = rawB.substringAfter(',', rawB).stationNameKey()
            if (tailA.length >= 4 && tailB.length >= 4 && (tailA in tailB || tailB in tailA)) return true
            val noCommaA = ',' !in rawA
            val noCommaB = ',' !in rawB
            if ((noCommaA || noCommaB) && minOf(keyA.length, keyB.length) >= 4 && (keyA in keyB || keyB in keyA)) {
                return true
            }
            val tokensA = rawA.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length >= 3 && it !in HEADSIGN_STOP_WORDS }.toSet()
            val tokensB = rawB.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length >= 3 && it !in HEADSIGN_STOP_WORDS }.toSet()
            if (tokensA.isEmpty() || tokensB.isEmpty()) return keyA in keyB || keyB in keyA
            val shared = tokensA.intersect(tokensB)
            if (shared.isEmpty()) return false
            if (!noCommaA && !noCommaB) {
                val townA = rawA.substringBefore(',').stationNameKey()
                val townB = rawB.substringBefore(',').stationNameKey()
                if (townA == townB && shared.all { it == townA }) return false
            }
            val smaller = minOf(tokensA.size, tokensB.size)
            return shared.size * 2 >= smaller
        }
    }
}
