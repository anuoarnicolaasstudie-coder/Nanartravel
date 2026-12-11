package nl.nanartravel.app.data.repository

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Deferred
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsApiService

/** Caches and attaches active NS disruptions globally and per station. */
internal class DisruptionFeed(
    private val nsApi: NsApiService,
    private val apiKeyProvider: () -> String,
    private val nsStationCode: (String) -> String?,
    private val failedRecently: (String, Long) -> Boolean,
    private val recordFailure: (String) -> Unit,
    private val clearFailure: (String) -> Unit,
    private val startOrJoin: (ConcurrentHashMap<String, Deferred<Unit>>, String, suspend () -> Unit) -> Deferred<Unit>,
    private val onDisruptionsUpdated: () -> Unit,
) {
    private data class Entry(val data: List<Disruption>, val fetchedAtMs: Long)

    @Volatile
    private var cachedDisruptions: Entry? = null
    private val stationDisruptionsCache = ConcurrentHashMap<String, Entry>()
    private val inFlight = ConcurrentHashMap<String, Deferred<Unit>>()

    fun activeDisruptionDetails(): List<Disruption> = cachedDisruptions?.data.orEmpty()

    fun stationDisruptionDetails(station: Station): List<Disruption> {
        val globalMatches = activeDisruptionDetails().filter { it.affectsStation(station) }
        val code = nsStationCode(station.id) ?: return globalMatches
        val nowMs = System.currentTimeMillis()
        val cached = stationDisruptionsCache[code]
        if (cached != null && nowMs - cached.fetchedAtMs < DISRUPTION_TTL_MS) {
            return (cached.data + globalMatches).distinctBy { it.id }
        }
        if (apiKeyProvider().isNotBlank() && !failedRecently("stdis:$code", nowMs)) {
            val lockKey = "stdis:$code"
            startOrJoin(inFlight, lockKey) {
                val res = repoAttempt { nsApi.getStationDisruptions(code) }
                if (res.isSuccess) {
                    val mapped = res.getOrNull().orEmpty().mapNotNull(NsApiMappers::mapDisruption)
                    stationDisruptionsCache[code] = Entry(mapped, System.currentTimeMillis())
                    clearFailure(lockKey)
                    onDisruptionsUpdated()
                } else {
                    recordFailure(lockKey)
                }
            }
        }
        return (cached?.data.orEmpty() + globalMatches).distinctBy { it.id }
    }

    fun attachDisruptions(journeys: List<Journey>): List<Journey> {
        val active = cachedDisruptions?.data.orEmpty()
        if (active.isEmpty()) return journeys
        return journeys.map { journey ->
            val matching = active.filter { it.affectsJourney(journey) }
            if (matching.isEmpty()) journey else journey.copy(disruptions = matching)
        }
    }

    fun invalidateStationCache() {
        stationDisruptionsCache.replaceAll { _, entry -> entry.copy(fetchedAtMs = 0L) }
    }

    fun refreshIfNeeded(nowMs: Long) {
        val current = cachedDisruptions
        if (current != null && nowMs - current.fetchedAtMs < DISRUPTION_TTL_MS) return
        if (failedRecently(DISRUPTIONS_KEY, nowMs)) return
        startOrJoin(inFlight, DISRUPTIONS_KEY) { refreshSync() }
    }

    /** Starts a coalesced background disruption refresh without blocking callers. */
    fun refreshInBackground(): Deferred<Unit> =
        startOrJoin(inFlight, DISRUPTIONS_KEY) { refreshSync() }

    /**
     * No answer is not "no disruptions": what was known stays, and the next search asks again after a short wait.
     * Before, one failed request showed a network without disruptions for two minutes.
     */
    suspend fun refreshSync() {
        if (apiKeyProvider().isBlank()) return
        val answer = repoAttempt {
            nsApi.getDisruptions(isActive = true).mapNotNull(NsApiMappers::mapDisruption)
        }.getOrNull()
        if (answer == null) {
            recordFailure(DISRUPTIONS_KEY)
            return
        }
        clearFailure(DISRUPTIONS_KEY)
        val previous = cachedDisruptions?.data
        cachedDisruptions = Entry(answer, System.currentTimeMillis())
        if (previous != answer) {
            onDisruptionsUpdated()
        }
    }

    private companion object {
        const val DISRUPTIONS_KEY = "disruptions"
        const val DISRUPTION_TTL_MS = 120_000L
    }
}
