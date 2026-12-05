package nl.nanartravel.app.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Station

/** Auto-delete window for stored route history (1 month maximum, or 2 weeks if selected). */
enum class RouteHistoryRetention(val days: Int) {
    TWO_WEEKS(14),
    ONE_MONTH(30),
    ;

    val durationMs: Long get() = days.toLong() * DAY_MS

    companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L

        fun fromName(name: String?): RouteHistoryRetention =
            entries.firstOrNull { it.name == name } ?: ONE_MONTH
    }
}

@Immutable
data class RouteHistoryEntry(
    val key: String,
    val from: Station,
    val to: Station,
    val count: Int,
    val firstUsedEpochMs: Long,
    val lastUsedEpochMs: Long,
)

@Immutable
data class RouteRecommendation(
    val from: Station,
    val to: Station,
    val count: Int,
    val key: String,
)

enum class RecordRouteResult {
    RECORDED,
    UPDATED,
    FULL,
    IGNORED,
}

@Immutable
data class RouteHistoryState(
    val entries: List<RouteHistoryEntry> = emptyList(),
    val retention: RouteHistoryRetention = RouteHistoryRetention.ONE_MONTH,
    val isFull: Boolean = false,
    val nextAutoDeleteEpochMs: Long? = null,
    val dismissedRecommendationKeys: Set<String> = emptySet(),
) {
    val count: Int get() = entries.size

    fun recommendRoute(
        savedRoutes: List<SavedRoute>,
        nowMs: Long = System.currentTimeMillis(),
        placeLabels: Map<String, String> = emptyMap(),
        knownPlaces: Collection<Station> = emptyList(),
    ): RouteRecommendation? {
        val dismissedEntries = entries.filter { it.key in dismissedRecommendationKeys }
        val best = entries
            .asSequence()
            .filter { nowMs - it.lastUsedEpochMs < retention.durationMs }
            .filter { it.count >= RouteHistoryRepository.RECOMMENDATION_THRESHOLD }
            .filter { entry ->
                entry.key !in dismissedRecommendationKeys &&
                    dismissedEntries.none { dismissed ->
                        RouteMatcher.sameRoute(
                            fromA = dismissed.from,
                            toA = dismissed.to,
                            fromB = entry.from,
                            toB = entry.to,
                            placeLabels = placeLabels,
                            knownPlaces = knownPlaces,
                            bidirectional = false,
                        )
                    }
            }
            .filter { entry ->
                savedRoutes.none { r ->
                    RouteMatcher.sameRoute(
                        fromA = r.from,
                        toA = r.to,
                        fromB = entry.from,
                        toB = entry.to,
                        placeLabels = placeLabels,
                        knownPlaces = knownPlaces,
                        bidirectional = true,
                    )
                }
            }
            .maxWithOrNull(compareBy<RouteHistoryEntry> { it.count }.thenBy { it.lastUsedEpochMs })
            ?: return null
        return RouteRecommendation(from = best.from, to = best.to, count = best.count, key = best.key)
    }
}

/** Persistence backing [RouteHistoryRepository]. An interface so JVM unit tests need no Android. */
interface RouteHistoryStore {
    fun read(key: String): String?
    fun write(key: String, value: String?)
}

class SharedPrefsRouteHistoryStore(context: Context) : RouteHistoryStore {
    private val prefs = context.getSharedPreferences("nanartravel_route_history", Context.MODE_PRIVATE)
    override fun read(key: String): String? = prefs.getString(key, null)
    override fun write(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
}

/**
 * Tracks up to [MAX_HISTORY_ROUTES] recent routes with automatic expiration ([RouteHistoryRetention])
 * and smart frequent-route recommendations ([RECOMMENDATION_THRESHOLD]+ trips).
 * Never silently evicts entries when the 50-route cap is reached.
 */
class RouteHistoryRepository(
    private val store: RouteHistoryStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val _state: MutableStateFlow<RouteHistoryState>
    val state: StateFlow<RouteHistoryState>

    init {
        val retention = RouteHistoryRetention.fromName(store.read(KEY_RETENTION))
        val dismissed = loadDismissed()
        val loaded = loadEntries()
        val pruned = pruneList(loaded, retention, clock())
        if (pruned.size != loaded.size) persistEntries(pruned)
        _state = MutableStateFlow(buildState(pruned, retention, dismissed))
        state = _state.asStateFlow()
    }

    fun recordRoute(
        from: Station,
        to: Station,
        nowMs: Long = clock(),
        placeLabels: Map<String, String> = emptyMap(),
        knownPlaces: Collection<Station> = emptyList(),
    ): RecordRouteResult = synchronized(lock) {
        val current = _state.value
        val pruned = pruneList(current.entries, current.retention, nowMs)
        val normFrom = normalizeEndpoint(from)
        val normTo = normalizeEndpoint(to)
        if (normFrom == null || normTo == null ||
            RouteMatcher.sameEndpoint(normFrom, normTo, placeLabels, knownPlaces)
        ) {
            if (pruned.size != current.entries.size) {
                persistEntries(pruned)
                _state.value = buildState(pruned, current.retention, current.dismissedRecommendationKeys)
            }
            return@synchronized RecordRouteResult.IGNORED
        }
        val key = routeKey(normFrom, normTo)
        val existing = pruned.firstOrNull { it.key == key }
            ?: pruned.firstOrNull { entry ->
                RouteMatcher.sameRoute(
                    fromA = entry.from,
                    toA = entry.to,
                    fromB = normFrom,
                    toB = normTo,
                    placeLabels = placeLabels,
                    knownPlaces = knownPlaces,
                    bidirectional = false,
                )
            }
        if (existing != null) {
            val updatedEntry = existing.copy(
                from = preferRichEndpoint(existing.from, normFrom),
                to = preferRichEndpoint(existing.to, normTo),
                count = existing.count + 1,
                lastUsedEpochMs = maxOf(existing.lastUsedEpochMs, nowMs),
            )
            val updated = sortEntries(pruned.filterNot { it.key == existing.key } + updatedEntry)
            persistEntries(updated)
            _state.value = buildState(updated, current.retention, current.dismissedRecommendationKeys)
            return@synchronized RecordRouteResult.UPDATED
        }
        if (pruned.size >= MAX_HISTORY_ROUTES) {
            if (pruned.size != current.entries.size) persistEntries(pruned)
            _state.value = buildState(pruned, current.retention, current.dismissedRecommendationKeys)
            return@synchronized RecordRouteResult.FULL
        }
        val entry = RouteHistoryEntry(
            key = key,
            from = normFrom,
            to = normTo,
            count = 1,
            firstUsedEpochMs = nowMs,
            lastUsedEpochMs = nowMs,
        )
        val updated = sortEntries(pruned + entry)
        persistEntries(updated)
        _state.value = buildState(updated, current.retention, current.dismissedRecommendationKeys)
        RecordRouteResult.RECORDED
    }

    fun deleteEntry(key: String) = synchronized(lock) {
        val current = _state.value
        val updated = current.entries.filterNot { it.key == key }
        if (updated.size != current.entries.size) {
            persistEntries(updated)
            _state.value = buildState(updated, current.retention, current.dismissedRecommendationKeys)
        }
    }

    fun clearAll() = synchronized(lock) {
        val current = _state.value
        persistEntries(emptyList())
        persistDismissed(emptySet())
        _state.value = buildState(emptyList(), current.retention, emptySet())
    }

    fun setRetention(retention: RouteHistoryRetention, nowMs: Long = clock()) = synchronized(lock) {
        val current = _state.value
        store.write(KEY_RETENTION, retention.name)
        val pruned = pruneList(current.entries, retention, nowMs)
        if (pruned.size != current.entries.size) persistEntries(pruned)
        _state.value = buildState(pruned, retention, current.dismissedRecommendationKeys)
    }

    fun pruneExpired(nowMs: Long = clock()): Int = synchronized(lock) {
        val current = _state.value
        val pruned = pruneList(current.entries, current.retention, nowMs)
        val removed = current.entries.size - pruned.size
        if (removed > 0) {
            persistEntries(pruned)
            _state.value = buildState(pruned, current.retention, current.dismissedRecommendationKeys)
        }
        removed
    }

    fun dismissRecommendation(key: String) = synchronized(lock) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return@synchronized
        val current = _state.value
        if (trimmed in current.dismissedRecommendationKeys) return@synchronized
        val updatedDismissed = current.dismissedRecommendationKeys + trimmed
        persistDismissed(updatedDismissed)
        _state.value = current.copy(dismissedRecommendationKeys = updatedDismissed)
    }

    fun recommendRoute(
        savedRoutes: List<SavedRoute>,
        nowMs: Long = clock(),
        placeLabels: Map<String, String> = emptyMap(),
        knownPlaces: Collection<Station> = emptyList(),
    ): RouteRecommendation? = _state.value.recommendRoute(savedRoutes, nowMs, placeLabels, knownPlaces)

    private fun preferRichEndpoint(existing: Station, incoming: Station): Station {
        val existingIsGps = existing.id.startsWith("gps_", ignoreCase = true)
        val incomingIsGps = incoming.id.startsWith("gps_", ignoreCase = true)
        return if (!existingIsGps && incomingIsGps) existing else incoming
    }

    private fun buildState(
        entries: List<RouteHistoryEntry>,
        retention: RouteHistoryRetention,
        dismissed: Set<String>,
    ): RouteHistoryState {
        val sorted = sortEntries(entries)
        val oldestLastUsed = sorted.minOfOrNull { it.lastUsedEpochMs }
        return RouteHistoryState(
            entries = sorted,
            retention = retention,
            isFull = sorted.size >= MAX_HISTORY_ROUTES,
            nextAutoDeleteEpochMs = oldestLastUsed?.plus(retention.durationMs),
            dismissedRecommendationKeys = dismissed,
        )
    }

    private fun pruneList(
        entries: List<RouteHistoryEntry>,
        retention: RouteHistoryRetention,
        nowMs: Long,
    ): List<RouteHistoryEntry> = entries.filter { nowMs - it.lastUsedEpochMs < retention.durationMs }

    private fun sortEntries(entries: List<RouteHistoryEntry>): List<RouteHistoryEntry> =
        entries.sortedWith(
            compareByDescending<RouteHistoryEntry> { it.lastUsedEpochMs }
                .thenByDescending { it.count }
                .thenBy { it.key },
        )

    private fun loadEntries(): List<RouteHistoryEntry> {
        val raw = store.read(KEY_ENTRIES) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<StoredHistoryEntry>>() {}.type
            val parsed: List<StoredHistoryEntry>? = gson.fromJson(raw, type)
            parsed.orEmpty().mapNotNull { item ->
                val from = item.fromJson?.let(JourneyCodec::decodeStation) ?: return@mapNotNull null
                val to = item.toJson?.let(JourneyCodec::decodeStation) ?: return@mapNotNull null
                val key = item.key?.takeIf { it.isNotBlank() } ?: routeKey(from, to)
                RouteHistoryEntry(
                    key = key,
                    from = from,
                    to = to,
                    count = item.count.coerceAtLeast(1),
                    firstUsedEpochMs = item.firstUsedEpochMs,
                    lastUsedEpochMs = item.lastUsedEpochMs,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistEntries(entries: List<RouteHistoryEntry>) {
        if (entries.isEmpty()) {
            store.write(KEY_ENTRIES, null)
            return
        }
        val stored = entries.map { e ->
            StoredHistoryEntry(
                key = e.key,
                fromJson = JourneyCodec.encodeStation(e.from),
                toJson = JourneyCodec.encodeStation(e.to),
                count = e.count,
                firstUsedEpochMs = e.firstUsedEpochMs,
                lastUsedEpochMs = e.lastUsedEpochMs,
            )
        }
        store.write(KEY_ENTRIES, gson.toJson(stored))
    }

    private fun loadDismissed(): Set<String> {
        val raw = store.read(KEY_DISMISSED) ?: return emptySet()
        return runCatching {
            val type = object : TypeToken<List<String>>() {}.type
            val parsed: List<String>? = gson.fromJson(raw, type)
            parsed.orEmpty().mapNotNull { it.trim().takeIf(String::isNotEmpty) }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun persistDismissed(keys: Set<String>) {
        store.write(KEY_DISMISSED, if (keys.isEmpty()) null else gson.toJson(keys.toList()))
    }

    companion object {
        const val MAX_HISTORY_ROUTES = 50
        const val RECOMMENDATION_THRESHOLD = 3
        const val DAY_MS = RouteHistoryRetention.DAY_MS

        private val gson = Gson()
        private const val KEY_ENTRIES = "entries_json"
        private const val KEY_RETENTION = "retention"
        private const val KEY_DISMISSED = "dismissed_recommendations"
        private val GENERIC_LOCATION_LABELS = setOf("huidige locatie", "current location", "gps")

        fun routeKey(from: Station, to: Station): String = "${from.id}->${to.id}"

        fun normalizeEndpoint(station: Station): Station? {
            if (station.isBlank) return null
            if (!station.isCurrentLocation && station.id != Station.CURRENT_LOCATION_ID) return station
            val loc = station.location ?: return null
            val afterBullet = station.name.substringAfter(" • ", "").trim()
            val resolvedName = if (afterBullet.isNotEmpty()) {
                afterBullet
            } else {
                val trimmed = station.name.trim()
                if (trimmed.isEmpty() || trimmed.lowercase() in GENERIC_LOCATION_LABELS) return null
                trimmed
            }
            val resolvedShort = when {
                afterBullet.isNotEmpty() && station.shortName.isNotBlank() &&
                    station.shortName.trim().lowercase() !in GENERIC_LOCATION_LABELS &&
                    station.shortName != station.name -> station.shortName.trim()
                else -> resolvedName.substringBefore(",").trim().ifBlank { resolvedName }
            }
            val latCell = (loc.lat * 1000.0).roundToInt()
            val lngCell = (loc.lng * 1000.0).roundToInt()
            return Station(
                id = "gps_${latCell}_${lngCell}",
                name = resolvedName,
                shortName = resolvedShort,
                location = loc,
                isAddress = true,
                isCurrentLocation = false,
            )
        }
    }
}

private data class StoredHistoryEntry(
    val key: String?,
    val fromJson: String?,
    val toJson: String?,
    val count: Int,
    val firstUsedEpochMs: Long,
    val lastUsedEpochMs: Long,
)
