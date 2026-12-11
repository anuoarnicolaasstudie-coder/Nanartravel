package nl.nanartravel.app.data.remote

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * Wraps [NsTrainInfoService] with short-lived TTL caches and in-flight request coalescing so swiping
 * through journey pages or polling live vehicle positions reuses answers instead of duplicating calls.
 */
class CachingNsTrainInfoService(
    private val delegate: NsTrainInfoService,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : NsTrainInfoService {

    private data class Entry<T>(val value: T, val fetchedAtMs: Long)

    private val cache = ConcurrentHashMap<String, Entry<Any>>()
    private val inFlight = ConcurrentHashMap<String, Deferred<Any>>()
    private val generation = AtomicLong(0L)

    /** Expires dynamic live caches (journeys, vehicles, compositions, OV-fiets) while keeping static track geometry. */
    fun expire() {
        generation.incrementAndGet()
        cache.keys.removeIf { !it.startsWith("track:") }
        inFlight.keys.removeIf { !it.startsWith("track:") }
    }

    override suspend fun getJourney(trainNumber: String): NsJourneyResponse =
        cached("journey:$trainNumber", JOURNEY_TTL_MS) { delegate.getJourney(trainNumber) }

    override suspend fun getTrack(stationCodes: String): NsTrackResponse =
        cached("track:$stationCodes", Long.MAX_VALUE) { delegate.getTrack(stationCodes) }

    override suspend fun getComposition(trainNumber: String): NsCompositionDto =
        cached("comp:$trainNumber", COMPOSITION_TTL_MS) { delegate.getComposition(trainNumber) }

    override suspend fun getVehicles(): NsVehiclesResponse =
        cached("vehicles", VEHICLES_TTL_MS) { delegate.getVehicles() }

    override suspend fun getOvFiets(stationCode: String): NsOvFietsResponse =
        cached("ovfiets:${stationCode.uppercase()}", OVFIETS_TTL_MS) { delegate.getOvFiets(stationCode) }

    override suspend fun getStationPlaces(type: String, query: String): NsPlacesResponse =
        cached("places:$type:${query.trim().lowercase()}", PLACES_TTL_MS) { delegate.getStationPlaces(type, query) }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, ttlMs: Long, fetch: suspend () -> T): T {
        val now = nowMs()
        cache[key]?.takeIf { ttlMs == Long.MAX_VALUE || now - it.fetchedAtMs < ttlMs }?.let { return it.value as T }
        inFlight[key]?.let { return it.await() as T }
        val requestGen = generation.get()
        val created = scope.async(start = CoroutineStart.LAZY) {
            fetch().also { value ->
                if (ttlMs == Long.MAX_VALUE || generation.get() == requestGen) {
                    if (cache.size >= MAX_CACHE_ENTRIES) {
                        evictExpired(nowMs())
                        if (cache.size >= MAX_CACHE_ENTRIES) {
                            val excess = cache.size - MAX_CACHE_ENTRIES + 1
                            cache.entries.sortedBy { it.value.fetchedAtMs }.take(excess).forEach { cache.remove(it.key) }
                        }
                    }
                    cache[key] = Entry(value, nowMs())
                }
            }
        }
        created.invokeOnCompletion { inFlight.remove(key, created) }
        val winner = inFlight.putIfAbsent(key, created)
        if (winner != null) {
            created.cancel()
            return winner.await() as T
        }
        created.start()
        return created.await() as T
    }

    private fun evictExpired(now: Long) {
        cache.entries.removeIf { (key, entry) ->
            val ttl = when {
                key == "vehicles" -> VEHICLES_TTL_MS
                key.startsWith("journey:") -> JOURNEY_TTL_MS
                key.startsWith("comp:") -> COMPOSITION_TTL_MS
                key.startsWith("ovfiets:") -> OVFIETS_TTL_MS
                key.startsWith("places:") -> PLACES_TTL_MS
                else -> Long.MAX_VALUE
            }
            ttl != Long.MAX_VALUE && now - entry.fetchedAtMs >= ttl
        }
    }

    private companion object {
        const val VEHICLES_TTL_MS = 12_000L
        const val JOURNEY_TTL_MS = 120_000L
        const val COMPOSITION_TTL_MS = 300_000L
        const val OVFIETS_TTL_MS = 180_000L
        const val PLACES_TTL_MS = 1_800_000L
        const val MAX_CACHE_ENTRIES = 128
    }
}
