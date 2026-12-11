package nl.nanartravel.app.data.remote

import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.util.delayMinutesBetween
import nl.nanartravel.app.util.nlDateTimeFromEpochMillis
import nl.nanartravel.app.util.nlNow
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Direct GTFS-RT TripUpdates enrichment source (e.g. OpenOV NDOV feed).
 * Abstracted behind an interface for deterministic unit testing.
 */
interface GtfsRtSource {
    suspend fun enrichJourneys(journeys: List<Journey>, forceRefresh: Boolean = false): List<Journey>

    suspend fun enrichDepartures(
        departures: List<Departure>,
        stopCode: String? = null,
        stopCodesByTripId: Map<String, String> = emptyMap(),
        forceRefresh: Boolean = false,
    ): List<Departure>

    /** Hints that the next enrichment call should allow a shorter forced-refresh interval. */
    fun requestSoftRefresh()
}

internal data class GtfsRtEvent(
    val delaySec: Int? = null,
    val timeEpochSec: Long? = null,
)

internal data class GtfsRtStopTimeUpdate(
    val stopSequence: Int? = null,
    val stopId: String? = null,
    val arrival: GtfsRtEvent? = null,
    val departure: GtfsRtEvent? = null,
    val scheduleRelationship: Int = STOP_SCHEDULED,
)

internal data class GtfsRtTripUpdate(
    val tripId: String,
    val startDate: String? = null,
    val scheduleRelationship: Int = TRIP_SCHEDULED,
    val delaySec: Int? = null,
    val stopTimeUpdates: List<GtfsRtStopTimeUpdate> = emptyList(),
)

internal data class GtfsRtSnapshot(
    val tripsById: Map<String, List<GtfsRtTripUpdate>>,
)

internal const val TRIP_SCHEDULED = 0
internal const val TRIP_CANCELED = 3
internal const val STOP_SCHEDULED = 0
internal const val STOP_SKIPPED = 1
internal const val STOP_NO_DATA = 2

/**
 * Direct OpenOV NDOV GTFS-RT client (`https://gtfs.ovapi.nl/nl/tripUpdates.pb`).
 *
 * Uses a streaming protobuf wire reader over [BufferedInputStream] with conditional HTTP caching
 * (`ETag` / `If-Modified-Since` -> 304), coalesced single in-flight fetch, 45 s normal / 20 s forced
 * minimum fetch intervals, and HTTP 429 exponential backoff respecting `Retry-After`.
 *
 * Note: intentionally omits an explicit `Accept-Encoding: gzip` header so OkHttp transparently
 * negotiates and decompresses gzip responses.
 */
class OpenOvGtfsRtClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val url: String = DEFAULT_URL,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val nowDateTime: () -> LocalDateTime = ::nlNow,
) : GtfsRtSource {

    private val fetchMutex = Mutex()

    @Volatile
    private var cachedSnapshot: GtfsRtSnapshot? = null

    @Volatile
    private var fetchedAtMs: Long = 0L

    @Volatile
    private var etag: String? = null

    @Volatile
    private var lastModified: String? = null

    @Volatile
    private var backoffUntilMs: Long = 0L

    @Volatile
    private var rateLimitStrikes: Int = 0

    @Volatile
    private var softRefreshRequested: Boolean = false

    override fun requestSoftRefresh() {
        softRefreshRequested = true
    }

    override suspend fun enrichJourneys(journeys: List<Journey>, forceRefresh: Boolean): List<Journey> {
        if (journeys.isEmpty()) return journeys
        val hasCandidate = journeys.any { journey ->
            journey.transitLegs.any { isNonNsTransitLeg(it) }
        }
        if (!hasCandidate) return journeys
        val snapshot = getSnapshot(forceRefresh) ?: return journeys
        return journeys.map { enrichJourney(it, snapshot) }
    }

    override suspend fun enrichDepartures(
        departures: List<Departure>,
        stopCode: String?,
        stopCodesByTripId: Map<String, String>,
        forceRefresh: Boolean,
    ): List<Departure> {
        if (departures.isEmpty()) return departures
        if (departures.none { !it.rawTripId.isNullOrBlank() }) return departures
        val snapshot = getSnapshot(forceRefresh) ?: return departures
        val nowMinute = nowDateTime().truncatedTo(ChronoUnit.MINUTES)
        return departures.map { dep ->
            val rawTripId = dep.rawTripId ?: return@map dep
            val tripUpdate = findTripUpdate(snapshot, rawTripId, dep.plannedTime) ?: return@map dep
            if (tripUpdate.scheduleRelationship == TRIP_CANCELED) {
                return@map dep.copy(cancelled = true, isRealTime = true)
            }
            val rawStop = stopCodesByTripId[dep.tripId] ?: stopCode ?: dep.station.stopCode
            val resolved = resolveStopEvent(
                tripUpdate = tripUpdate,
                stopId = openOvStopId(rawStop),
                plannedTime = dep.plannedTime,
                preferDeparture = true,
            )
            when {
                resolved.skipped -> dep.copy(cancelled = true, isRealTime = true)
                resolved.noData || resolved.delayMin == null -> dep
                else -> {
                    val exactActual = resolved.exactActual ?: dep.plannedTime.plusMinutes(resolved.delayMin.toLong())
                    dep.copy(
                        delayMin = resolved.delayMin,
                        isRealTime = true,
                        departed = dep.departed || exactActual.isBefore(nowMinute),
                    )
                }
            }
        }
    }

    private suspend fun getSnapshot(forceRefresh: Boolean): GtfsRtSnapshot? {
        val now = nowMs()
        val forced = forceRefresh || softRefreshRequested
        val minInterval = if (forced) FORCED_MIN_INTERVAL_MS else NORMAL_MIN_INTERVAL_MS
        val existing = cachedSnapshot
        if (existing != null && now - fetchedAtMs < minInterval) return existing
        if (now < backoffUntilMs) return existing?.takeIf { now - fetchedAtMs <= MAX_STALE_MS }

        return fetchMutex.withLock {
            val lockedNow = nowMs()
            val lockedForced = forceRefresh || softRefreshRequested
            val lockedMinInterval = if (lockedForced) FORCED_MIN_INTERVAL_MS else NORMAL_MIN_INTERVAL_MS
            val lockedExisting = cachedSnapshot
            if (lockedExisting != null && lockedNow - fetchedAtMs < lockedMinInterval) {
                return@withLock lockedExisting
            }
            if (lockedNow < backoffUntilMs) {
                return@withLock lockedExisting?.takeIf { lockedNow - fetchedAtMs <= MAX_STALE_MS }
            }
            softRefreshRequested = false
            fetchRemote(lockedNow)
        }
    }

    private suspend fun fetchRemote(now: Long): GtfsRtSnapshot? = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", NsApiService.USER_AGENT)
        // Intentionally do NOT set Accept-Encoding: gzip so OkHttp handles gzip transparently.
        etag?.let { requestBuilder.header("If-None-Match", it) }
        lastModified?.let { requestBuilder.header("If-Modified-Since", it) }

        val call = httpClient.newCall(requestBuilder.build())
        try {
            call.execute().use { response ->
                when (response.code) {
                    200 -> {
                        val body = response.body ?: run {
                            backoffUntilMs = now + ERROR_BACKOFF_MS
                            return@use cachedSnapshot?.takeIf { now - fetchedAtMs <= MAX_STALE_MS }
                        }
                        val snapshot = parseGtfsRtTripUpdates(body.byteStream())
                        cachedSnapshot = snapshot
                        fetchedAtMs = nowMs()
                        etag = response.header("ETag") ?: etag
                        lastModified = response.header("Last-Modified") ?: lastModified
                        rateLimitStrikes = 0
                        backoffUntilMs = 0L
                        snapshot
                    }
                    304 -> {
                        fetchedAtMs = nowMs()
                        etag = response.header("ETag") ?: etag
                        lastModified = response.header("Last-Modified") ?: lastModified
                        rateLimitStrikes = 0
                        backoffUntilMs = 0L
                        cachedSnapshot
                    }
                    429 -> {
                        rateLimitStrikes = (rateLimitStrikes + 1).coerceAtMost(2)
                        val expBackoff = if (rateLimitStrikes <= 1) RATE_LIMIT_FIRST_MS else RATE_LIMIT_MAX_MS
                        val retryAfterMs = parseRetryAfterMs(response.header("Retry-After"), now) ?: 0L
                        backoffUntilMs = now + maxOf(expBackoff, retryAfterMs)
                        cachedSnapshot?.takeIf { now - fetchedAtMs <= MAX_STALE_MS }
                    }
                    else -> {
                        backoffUntilMs = now + ERROR_BACKOFF_MS
                        cachedSnapshot?.takeIf { now - fetchedAtMs <= MAX_STALE_MS }
                    }
                }
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        } catch (_: Exception) {
            backoffUntilMs = now + ERROR_BACKOFF_MS
            cachedSnapshot?.takeIf { now - fetchedAtMs <= MAX_STALE_MS }
        }
    }

    private fun parseRetryAfterMs(raw: String?, now: Long): Long? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        trimmed.toLongOrNull()?.let { seconds ->
            return (seconds * 1_000L).coerceIn(MIN_RETRY_AFTER_MS, MAX_RETRY_AFTER_MS)
        }
        return runCatching {
            val targetMs = ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
            (targetMs - now).coerceIn(MIN_RETRY_AFTER_MS, MAX_RETRY_AFTER_MS)
        }.getOrNull()
    }

    private fun isNonNsTransitLeg(leg: JourneyLeg): Boolean =
        leg.isTransit && !(leg.mode.isTrain && leg.operator == Operator.NS)

    private fun enrichJourney(journey: Journey, snapshot: GtfsRtSnapshot): Journey {
        var changed = false
        val updatedLegs = journey.legs.map { leg ->
            if (!isNonNsTransitLeg(leg)) {
                leg
            } else {
                val enriched = enrichLeg(leg, snapshot)
                if (enriched != leg) changed = true
                enriched
            }
        }
        if (!changed) return journey
        val synced = syncAdjacentAccessWalks(updatedLegs)
        return journey.copy(legs = synced)
    }

    private fun syncAdjacentAccessWalks(legs: List<JourneyLeg>): List<JourneyLeg> {
        val firstTransitIdx = legs.indexOfFirst { it.isTransit }
        val lastTransitIdx = legs.indexOfLast { it.isTransit }
        if (firstTransitIdx < 0) return legs
        return legs.mapIndexed { idx, leg ->
            when {
                idx == 0 && firstTransitIdx == 1 && !leg.isTransit -> {
                    val boarding = legs[firstTransitIdx]
                    val gapMin = abs(Duration.between(leg.plannedArrival, boarding.plannedDeparture).toMinutes())
                    if (gapMin <= ACCESS_SYNC_TOLERANCE_MIN &&
                        (leg.departureDelayMin != boarding.departureDelayMin || leg.arrivalDelayMin != boarding.departureDelayMin)
                    ) {
                        leg.copy(
                            departureDelayMin = boarding.departureDelayMin,
                            arrivalDelayMin = boarding.departureDelayMin,
                        )
                    } else {
                        leg
                    }
                }
                idx == legs.lastIndex && lastTransitIdx == legs.lastIndex - 1 && !leg.isTransit -> {
                    val alighting = legs[lastTransitIdx]
                    val gapMin = abs(Duration.between(alighting.plannedArrival, leg.plannedDeparture).toMinutes())
                    if (gapMin <= ACCESS_SYNC_TOLERANCE_MIN &&
                        (leg.departureDelayMin != alighting.arrivalDelayMin || leg.arrivalDelayMin != alighting.arrivalDelayMin)
                    ) {
                        leg.copy(
                            departureDelayMin = alighting.arrivalDelayMin,
                            arrivalDelayMin = alighting.arrivalDelayMin,
                        )
                    } else {
                        leg
                    }
                }
                else -> leg
            }
        }
    }

    private fun enrichLeg(leg: JourneyLeg, snapshot: GtfsRtSnapshot): JourneyLeg {
        val tripUpdate = findTripUpdate(snapshot, leg.tripId, leg.plannedDeparture) ?: return leg
        if (tripUpdate.scheduleRelationship == TRIP_CANCELED) {
            return leg.copy(cancelled = true, isRealTime = true)
        }
        val fromStopId = openOvStopId(leg.from.stopCode ?: leg.from.id)
        val toStopId = openOvStopId(leg.to.stopCode ?: leg.to.id)

        val depResolved = resolveStopEvent(
            tripUpdate = tripUpdate,
            stopId = fromStopId,
            plannedTime = leg.plannedDeparture,
            preferDeparture = true,
        )
        val arrResolved = resolveStopEvent(
            tripUpdate = tripUpdate,
            stopId = toStopId,
            plannedTime = leg.plannedArrival,
            preferDeparture = false,
            matchedFromIndex = depResolved.matchedIndex,
            inheritedDelayMin = depResolved.delayMin.takeUnless { depResolved.noData },
        )

        if (depResolved.skipped || arrResolved.skipped) {
            return leg.copy(cancelled = true, isRealTime = true)
        }
        if (depResolved.delayMin == null && arrResolved.delayMin == null) {
            return leg
        }

        val newDepDelay = depResolved.delayMin ?: leg.departureDelayMin
        val newArrDelay = when {
            arrResolved.noData -> leg.arrivalDelayMin
            arrResolved.delayMin != null -> arrResolved.delayMin
            depResolved.delayMin != null -> depResolved.delayMin
            else -> leg.arrivalDelayMin
        }
        return leg.copy(
            departureDelayMin = newDepDelay,
            arrivalDelayMin = newArrDelay,
            isRealTime = true,
        )
    }

    private data class ResolvedStop(
        val matchedIndex: Int = -1,
        val delayMin: Int? = null,
        val exactActual: LocalDateTime? = null,
        val skipped: Boolean = false,
        val noData: Boolean = false,
    )

    private fun resolveStopEvent(
        tripUpdate: GtfsRtTripUpdate,
        stopId: String?,
        plannedTime: LocalDateTime,
        preferDeparture: Boolean,
        matchedFromIndex: Int = -1,
        inheritedDelayMin: Int? = null,
    ): ResolvedStop {
        val updates = tripUpdate.stopTimeUpdates
        val minIndex = matchedFromIndex.coerceAtLeast(0)

        // 1. Direct stop_id match (handles loop lines by picking the occurrence closest to plannedTime).
        if (!stopId.isNullOrEmpty() && updates.isNotEmpty()) {
            val matching = updates.withIndex().filter { (idx, stu) -> idx >= minIndex && stu.stopId == stopId }
            if (matching.isNotEmpty()) {
                val chosen = if (matching.size == 1) {
                    matching[0]
                } else {
                    matching.minByOrNull { (_, stu) ->
                        val event = primaryEvent(stu, preferDeparture)
                        val candidateTime = event?.timeEpochSec?.let { nlDateTimeFromEpochMillis(it * 1_000L) }
                        if (candidateTime != null) abs(Duration.between(plannedTime, candidateTime).seconds) else Long.MAX_VALUE
                    } ?: matching[0]
                }
                val stu = chosen.value
                when (stu.scheduleRelationship) {
                    STOP_SKIPPED -> return ResolvedStop(matchedIndex = chosen.index, skipped = true)
                    STOP_NO_DATA -> return ResolvedStop(matchedIndex = chosen.index, noData = true)
                    else -> {
                        val event = primaryEvent(stu, preferDeparture)
                        val computed = event?.let { computeDelay(plannedTime, it) }
                        if (computed != null) {
                            return ResolvedStop(
                                matchedIndex = chosen.index,
                                delayMin = computed.first,
                                exactActual = computed.second,
                            )
                        }
                        // Listed stop with no event time/delay: propagate from the preceding scheduled stop.
                        val propagatedSec = precedingDelaySec(updates, chosen.index) ?: tripUpdate.delaySec
                        if (propagatedSec != null) {
                            val actual = plannedTime.plusSeconds(propagatedSec.toLong())
                            return ResolvedStop(
                                matchedIndex = chosen.index,
                                delayMin = delayMinutesBetween(plannedTime, actual),
                                exactActual = actual,
                            )
                        }
                    }
                }
            }
        }

        // 2. GTFS-RT downstream propagation for stops omitted from stop_time_update.
        if (updates.isNotEmpty()) {
            val hasTimestamps = updates.any { (it.departure ?: it.arrival)?.timeEpochSec != null }
            if (hasTimestamps) {
                var propagatedDelaySec: Int? = null
                var propagatedIdx = -1
                var sawNoData = false
                for (idx in minIndex until updates.size) {
                    val stu = updates[idx]
                    val ev = stu.departure ?: stu.arrival
                    val evTime = ev?.timeEpochSec?.let { nlDateTimeFromEpochMillis(it * 1_000L) }
                    val evPlanned = if (evTime != null && ev.delaySec != null) {
                        evTime.minusSeconds(ev.delaySec.toLong())
                    } else {
                        evTime
                    }
                    if (evPlanned != null && evPlanned.isAfter(plannedTime.plusMinutes(2))) {
                        break
                    }
                    when (stu.scheduleRelationship) {
                        STOP_NO_DATA -> {
                            propagatedDelaySec = null
                            propagatedIdx = idx
                            sawNoData = true
                        }
                        STOP_SCHEDULED -> {
                            val sec = (stu.departure ?: stu.arrival)?.delaySec
                            if (sec != null) {
                                propagatedDelaySec = sec
                                propagatedIdx = idx
                                sawNoData = false
                            }
                        }
                    }
                }
                if (sawNoData && propagatedDelaySec == null) {
                    return ResolvedStop(matchedIndex = propagatedIdx, noData = true)
                }
                if (propagatedDelaySec != null) {
                    val actual = plannedTime.plusSeconds(propagatedDelaySec.toLong())
                    return ResolvedStop(
                        matchedIndex = propagatedIdx,
                        delayMin = delayMinutesBetween(plannedTime, actual),
                        exactActual = actual,
                    )
                }
            } else {
                // Delay-only StopTimeUpdates (no epoch timestamps).
                if (matchedFromIndex >= 0) {
                    var propagatedDelaySec: Int? = null
                    var sawNoData = false
                    for (idx in matchedFromIndex until updates.size) {
                        val stu = updates[idx]
                        when (stu.scheduleRelationship) {
                            STOP_NO_DATA -> {
                                propagatedDelaySec = null
                                sawNoData = true
                            }
                            STOP_SCHEDULED -> {
                                val sec = primaryEvent(stu, preferDeparture)?.delaySec
                                if (sec != null) {
                                    propagatedDelaySec = sec
                                    sawNoData = false
                                }
                            }
                        }
                    }
                    if (sawNoData && propagatedDelaySec == null) {
                        return ResolvedStop(noData = true)
                    }
                    if (propagatedDelaySec != null) {
                        val actual = plannedTime.plusSeconds(propagatedDelaySec.toLong())
                        return ResolvedStop(
                            delayMin = delayMinutesBetween(plannedTime, actual),
                            exactActual = actual,
                        )
                    }
                } else if (tripUpdate.delaySec == null) {
                    val first = updates.first()
                    if (first.scheduleRelationship == STOP_NO_DATA) {
                        return ResolvedStop(noData = true)
                    }
                    val sec = primaryEvent(first, preferDeparture)?.delaySec
                    if (first.scheduleRelationship == STOP_SCHEDULED && sec != null) {
                        val actual = plannedTime.plusSeconds(sec.toLong())
                        return ResolvedStop(
                            matchedIndex = 0,
                            delayMin = delayMinutesBetween(plannedTime, actual),
                            exactActual = actual,
                        )
                    }
                }
            }
        }

        // 3. TripUpdate-level delay fallback.
        if (tripUpdate.delaySec != null) {
            val actual = plannedTime.plusSeconds(tripUpdate.delaySec.toLong())
            return ResolvedStop(
                delayMin = delayMinutesBetween(plannedTime, actual),
                exactActual = actual,
            )
        }

        // 4. Inherit boarding delay onto alighting stop when no downstream update overrides it.
        if (inheritedDelayMin != null) {
            return ResolvedStop(
                delayMin = inheritedDelayMin,
                exactActual = plannedTime.plusMinutes(inheritedDelayMin.toLong()),
            )
        }
        return ResolvedStop()
    }

    private fun primaryEvent(stu: GtfsRtStopTimeUpdate, preferDeparture: Boolean): GtfsRtEvent? =
        if (preferDeparture) (stu.departure ?: stu.arrival) else (stu.arrival ?: stu.departure)

    private fun precedingDelaySec(updates: List<GtfsRtStopTimeUpdate>, beforeIndex: Int): Int? {
        for (i in (beforeIndex - 1) downTo 0) {
            val stu = updates[i]
            if (stu.scheduleRelationship == STOP_NO_DATA) return null
            if (stu.scheduleRelationship == STOP_SCHEDULED) {
                val sec = (stu.departure ?: stu.arrival)?.delaySec
                if (sec != null) return sec
            }
        }
        return null
    }

    private fun computeDelay(plannedTime: LocalDateTime, event: GtfsRtEvent): Pair<Int, LocalDateTime>? {
        val timeEpochSec = event.timeEpochSec
        if (timeEpochSec != null && timeEpochSec > 0L) {
            val actual = nlDateTimeFromEpochMillis(timeEpochSec * 1_000L)
            val diffMin = abs(Duration.between(plannedTime, actual).toMinutes())
            if (diffMin <= MAX_PLAUSIBLE_SHIFT_MINUTES) {
                return delayMinutesBetween(plannedTime, actual) to actual
            }
        }
        val delaySec = event.delaySec ?: return null
        val actual = plannedTime.plusSeconds(delaySec.toLong())
        if (abs(Duration.between(plannedTime, actual).toMinutes()) > MAX_PLAUSIBLE_SHIFT_MINUTES) {
            return null
        }
        return delayMinutesBetween(plannedTime, actual) to actual
    }

    private fun findTripUpdate(
        snapshot: GtfsRtSnapshot,
        rawTripId: String,
        plannedTime: LocalDateTime,
    ): GtfsRtTripUpdate? {
        val openOvId = openOvTripId(rawTripId)
        val candidates = openOvId?.let { snapshot.tripsById[it] }
            ?: snapshot.tripsById[rawTripId.trim()]
            ?: return null
        if (candidates.isEmpty()) return null
        val today = plannedTime.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)
        val yesterday = plannedTime.toLocalDate().minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE)
        if (candidates.size == 1) {
            val single = candidates[0]
            return single.takeIf { it.startDate == null || it.startDate == today || it.startDate == yesterday }
        }
        return candidates.firstOrNull { it.startDate == today }
            ?: candidates.firstOrNull { it.startDate == yesterday }
            ?: candidates.firstOrNull { it.startDate == null }
    }

    companion object {
        const val DEFAULT_URL = "https://gtfs.ovapi.nl/nl/tripUpdates.pb"
        private const val NORMAL_MIN_INTERVAL_MS = 45_000L
        private const val FORCED_MIN_INTERVAL_MS = 20_000L
        private const val RATE_LIMIT_FIRST_MS = 60_000L
        private const val RATE_LIMIT_MAX_MS = 120_000L
        private const val ERROR_BACKOFF_MS = 20_000L
        private const val MAX_STALE_MS = 5 * 60_000L
        private const val MIN_RETRY_AFTER_MS = 10_000L
        private const val MAX_RETRY_AFTER_MS = 300_000L
        private const val MAX_PLAUSIBLE_SHIFT_MINUTES = 180L
        private const val ACCESS_SYNC_TOLERANCE_MIN = 15L
        private const val OPENOV_PREFIX = "nl-OpenOV_"

        fun create(): OpenOvGtfsRtClient = OpenOvGtfsRtClient()

        private fun defaultHttpClient(): OkHttpClient = NsApiService.sharedHttpClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()

        internal fun openOvTripId(rawTripId: String?): String? {
            val trimmed = rawTripId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val idx = trimmed.indexOf(OPENOV_PREFIX, ignoreCase = true)
            return if (idx >= 0) trimmed.substring(idx + OPENOV_PREFIX.length).takeIf { it.isNotEmpty() } else null
        }

        internal fun openOvStopId(rawStopId: String?): String? {
            val trimmed = rawStopId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val idx = trimmed.indexOf(OPENOV_PREFIX, ignoreCase = true)
            return if (idx >= 0) trimmed.substring(idx + OPENOV_PREFIX.length).takeIf { it.isNotEmpty() } else trimmed
        }
    }
}

private const val MAX_PROTO_STRING_BYTES = 1_048_576L

/** Streaming protobuf wire reader for GTFS-RT `FeedMessage` (`TripUpdate` entities only). */
internal fun parseGtfsRtTripUpdates(input: InputStream): GtfsRtSnapshot {
    val buffered = if (input is BufferedInputStream) input else BufferedInputStream(input, 16 * 1024)
    val reader = ProtoStreamReader(buffered)
    val tripsById = HashMap<String, MutableList<GtfsRtTripUpdate>>(1024)
    while (reader.hasRemaining()) {
        val tag = reader.readTag()
        if (tag == 0) break
        val fieldNumber = tag ushr 3
        val wireType = tag and 0x07
        if (fieldNumber == 2 && wireType == 2) {
            val oldLimit = reader.pushLimit(reader.readVarint64())
            val update = parseFeedEntity(reader)
            reader.popLimit(oldLimit)
            if (update != null) {
                tripsById.getOrPut(update.tripId) { ArrayList(1) }.add(update)
            }
        } else {
            reader.skipField(wireType)
        }
    }
    return GtfsRtSnapshot(tripsById)
}

private fun parseFeedEntity(reader: ProtoStreamReader): GtfsRtTripUpdate? {
    var isDeleted = false
    var tripUpdate: GtfsRtTripUpdate? = null
    while (reader.hasRemaining()) {
        val tag = reader.readTag()
        if (tag == 0) break
        val fieldNumber = tag ushr 3
        val wireType = tag and 0x07
        when {
            fieldNumber == 2 && wireType == 0 -> isDeleted = reader.readVarint64() != 0L
            fieldNumber == 3 && wireType == 2 -> {
                val oldLimit = reader.pushLimit(reader.readVarint64())
                tripUpdate = parseTripUpdate(reader)
                reader.popLimit(oldLimit)
            }
            else -> reader.skipField(wireType)
        }
    }
    return tripUpdate?.takeUnless { isDeleted }
}

private fun parseTripUpdate(reader: ProtoStreamReader): GtfsRtTripUpdate? {
    var tripId: String? = null
    var startDate: String? = null
    var schedRel = TRIP_SCHEDULED
    var delaySec: Int? = null
    var stopUpdates: MutableList<GtfsRtStopTimeUpdate>? = null

    while (reader.hasRemaining()) {
        val tag = reader.readTag()
        if (tag == 0) break
        val fieldNumber = tag ushr 3
        val wireType = tag and 0x07
        when {
            fieldNumber == 1 && wireType == 2 -> {
                val oldLimit = reader.pushLimit(reader.readVarint64())
                while (reader.hasRemaining()) {
                    val tdTag = reader.readTag()
                    if (tdTag == 0) break
                    val tdField = tdTag ushr 3
                    val tdWire = tdTag and 0x07
                    when {
                        tdField == 1 && tdWire == 2 -> tripId = reader.readString()
                        tdField == 3 && tdWire == 2 -> startDate = reader.readString()
                        tdField == 4 && tdWire == 0 -> schedRel = reader.readInt32()
                        else -> reader.skipField(tdWire)
                    }
                }
                reader.popLimit(oldLimit)
            }
            fieldNumber == 3 && wireType == 2 -> {
                val oldLimit = reader.pushLimit(reader.readVarint64())
                val stu = parseStopTimeUpdate(reader)
                reader.popLimit(oldLimit)
                if (stopUpdates == null) stopUpdates = ArrayList(4)
                stopUpdates.add(stu)
            }
            fieldNumber == 5 && wireType == 0 -> delaySec = reader.readInt32()
            else -> reader.skipField(wireType)
        }
    }
    val id = tripId?.takeIf { it.isNotEmpty() } ?: return null
    val stops = when {
        stopUpdates == null -> emptyList()
        stopUpdates.size > 1 && stopUpdates.all { it.stopSequence != null } -> stopUpdates.sortedBy { it.stopSequence }
        else -> stopUpdates
    }
    return GtfsRtTripUpdate(
        tripId = id,
        startDate = startDate?.takeIf { it.isNotEmpty() },
        scheduleRelationship = schedRel,
        delaySec = delaySec,
        stopTimeUpdates = stops,
    )
}

private fun parseStopTimeUpdate(reader: ProtoStreamReader): GtfsRtStopTimeUpdate {
    var stopSequence: Int? = null
    var stopId: String? = null
    var arrival: GtfsRtEvent? = null
    var departure: GtfsRtEvent? = null
    var schedRel = STOP_SCHEDULED

    while (reader.hasRemaining()) {
        val tag = reader.readTag()
        if (tag == 0) break
        val fieldNumber = tag ushr 3
        val wireType = tag and 0x07
        when {
            fieldNumber == 1 && wireType == 0 -> stopSequence = reader.readInt32()
            fieldNumber == 2 && wireType == 2 -> {
                val oldLimit = reader.pushLimit(reader.readVarint64())
                arrival = parseStopTimeEvent(reader)
                reader.popLimit(oldLimit)
            }
            fieldNumber == 3 && wireType == 2 -> {
                val oldLimit = reader.pushLimit(reader.readVarint64())
                departure = parseStopTimeEvent(reader)
                reader.popLimit(oldLimit)
            }
            fieldNumber == 4 && wireType == 2 -> stopId = reader.readString().takeIf { it.isNotEmpty() }
            fieldNumber == 5 && wireType == 0 -> schedRel = reader.readInt32()
            else -> reader.skipField(wireType)
        }
    }
    return GtfsRtStopTimeUpdate(
        stopSequence = stopSequence,
        stopId = stopId,
        arrival = arrival,
        departure = departure,
        scheduleRelationship = schedRel,
    )
}

private fun parseStopTimeEvent(reader: ProtoStreamReader): GtfsRtEvent {
    var delaySec: Int? = null
    var timeEpochSec: Long? = null
    while (reader.hasRemaining()) {
        val tag = reader.readTag()
        if (tag == 0) break
        val fieldNumber = tag ushr 3
        val wireType = tag and 0x07
        when {
            fieldNumber == 1 && wireType == 0 -> delaySec = reader.readInt32()
            fieldNumber == 2 && wireType == 0 -> timeEpochSec = reader.readVarint64()
            else -> reader.skipField(wireType)
        }
    }
    return GtfsRtEvent(delaySec = delaySec, timeEpochSec = timeEpochSec)
}

private class ProtoStreamReader(private val input: BufferedInputStream) {
    private var bytesRead: Long = 0L
    private var currentLimit: Long = Long.MAX_VALUE

    fun hasRemaining(): Boolean = bytesRead < currentLimit

    private fun readRawByte(): Int {
        if (bytesRead >= currentLimit) return -1
        val b = input.read()
        if (b >= 0) bytesRead++
        return b
    }

    fun readTag(): Int {
        if (bytesRead >= currentLimit) return 0
        val first = readRawByte()
        if (first < 0) return 0
        if ((first and 0x80) == 0) return first
        var result = (first and 0x7F).toLong()
        var shift = 7
        while (shift < 64) {
            val b = readRawByte()
            if (b < 0) throw EOFException("Truncated protobuf tag")
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result.toInt()
            shift += 7
        }
        throw IOException("Malformed protobuf tag")
    }

    fun readVarint64(): Long {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            val b = readRawByte()
            if (b < 0) throw EOFException("Truncated protobuf varint")
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        throw IOException("Malformed protobuf varint")
    }

    /** Decodes signed 32-bit int32 varint (including 10-byte 64-bit two's complement negative values). */
    fun readInt32(): Int = readVarint64().toInt()

    fun readString(): String {
        val lenLong = readVarint64()
        if (lenLong < 0L || lenLong > MAX_PROTO_STRING_BYTES || lenLong > currentLimit - bytesRead) {
            throw IOException("Invalid protobuf string length: $lenLong")
        }
        val len = lenLong.toInt()
        if (len == 0) return ""
        val buf = ByteArray(len)
        var offset = 0
        while (offset < len) {
            val read = input.read(buf, offset, len - offset)
            if (read < 0) throw EOFException("Truncated protobuf string")
            offset += read
            bytesRead += read
        }
        return String(buf, Charsets.UTF_8)
    }

    fun pushLimit(length: Long): Long {
        if (length < 0L || length > currentLimit - bytesRead) {
            throw IOException("Invalid protobuf message length: $length")
        }
        val oldLimit = currentLimit
        currentLimit = bytesRead + length
        return oldLimit
    }

    fun popLimit(oldLimit: Long) {
        if (bytesRead < currentLimit) {
            skipExact(currentLimit - bytesRead)
        }
        currentLimit = oldLimit
    }

    fun skipExact(count: Long) {
        if (count < 0L || count > currentLimit - bytesRead) {
            throw IOException("Invalid protobuf skip length: $count")
        }
        var left = count
        while (left > 0L) {
            val skipped = input.skip(left)
            if (skipped > 0L) {
                left -= skipped
                bytesRead += skipped
            } else {
                val b = input.read()
                if (b < 0) throw EOFException("Truncated protobuf payload")
                left -= 1L
                bytesRead += 1L
            }
        }
    }

    fun skipField(wireType: Int) {
        when (wireType) {
            0 -> readVarint64()
            1 -> skipExact(8L)
            2 -> {
                val len = readVarint64()
                if (len < 0L) throw IOException("Negative length in skipField")
                skipExact(len)
            }
            3 -> {
                while (true) {
                    val tag = readTag()
                    if (tag == 0) throw EOFException("Unterminated protobuf group")
                    val wt = tag and 0x07
                    if (wt == 4) break
                    skipField(wt)
                }
            }
            4 -> Unit
            5 -> skipExact(4L)
            else -> throw IOException("Unsupported protobuf wire type: $wireType")
        }
    }
}
