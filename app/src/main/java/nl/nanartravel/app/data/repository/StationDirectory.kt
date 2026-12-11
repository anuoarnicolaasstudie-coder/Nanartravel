package nl.nanartravel.app.data.repository

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.stationNameKey
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.NsStationIndex
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousMappers

/** Owns dynamic/searched station lookups, NS station index coalescing, and stop-code resolution. */
internal class StationDirectory(
    private val catalog: MockTransitRepository,
    private val nsApi: NsApiService,
    private val transitousApi: TransitousApiService?,
    private val apiKeyProvider: () -> String,
    private val ioScope: CoroutineScope,
    private val onDynamicStationChanged: () -> Unit,
) {
    /** Stations the traveller actually chose. These show up in lists. */
    private val dynamicStations = ConcurrentHashMap<String, Station>()

    /** Everything a search returned, only so that [station] finds it again. */
    private val searchedStations = ConcurrentHashMap<String, Station>()
    private val resolvedStopCodes = ConcurrentHashMap<String, String>()
    private val inFlightNsIndex = AtomicReference<Deferred<NsStationIndex?>?>(null)

    @Volatile
    private var nsStationIndex: NsStationIndex? = null

    val stations: List<Station>
        get() = (catalog.stations + dynamicStations.values).distinctBy { it.id }

    val boardStations: List<Station>
        get() = (catalog.boardStations + dynamicStations.values.filter { it.isTransitStop }.take(6)).distinctBy { it.id }

    fun currentLocationPoint(): GeoPoint? = dynamicStations[Station.CURRENT_LOCATION_ID]?.location

    fun registerDynamicStation(station: Station) {
        val previous = dynamicStations[station.id]
        dynamicStations[station.id.lowercase()] = station
        dynamicStations[station.id] = station
        if (previous != station) onDynamicStationChanged()
    }

    fun station(id: String): Station? =
        dynamicStations[id] ?: dynamicStations[id.lowercase()] ?: searchedStations[id.lowercase()] ?: catalog.station(id)

    fun nsStationCode(stationId: String): String? {
        val st = station(stationId) ?: return null
        st.nsCode?.let { return it }
        // Only the built-in stations go by their NS code. Search results carry another planner's id.
        if (st.isBusStop || !st.isTransitStop || st.stopCode != null) return null
        return st.id.uppercase()
    }

    suspend fun searchStations(query: String, localMatches: List<Station>): List<Station> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2 || transitousApi == null) return@withContext localMatches
        val nearby = currentLocationPoint() ?: CentreOfNetherlands
        val nsIndex = async { loadNsStationIndex() }
        val found = repoAttempt {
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
        (localMatches + remote)
            .sortedBy { it.isAddress }
            .distinctBy { it.name.stationNameKey() }
    }

    /** Downloaded once, coalesced across callers. A search does not wait long for it. */
    suspend fun loadNsStationIndex(): NsStationIndex? {
        nsStationIndex?.let { return it }
        if (apiKeyProvider().isBlank()) return null
        val job = inFlightNsIndex.get() ?: run {
            val created = ioScope.async(start = CoroutineStart.LAZY) {
                repoAttempt { NsStationIndex(nsApi.getStations().payload.orEmpty()) }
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

    /** Search results know their stop id. A built-in stop is looked up once, and has to be near its position. */
    suspend fun stopCodeFor(station: Station): String? {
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
        ).filter { result ->
            val modes = result.modes.orEmpty().map { it.uppercase() }
            val lat = result.lat
            val lon = result.lon
            result.type.equals("STOP", ignoreCase = true) && !result.id.isNullOrBlank() &&
                modes.any { it == "BUS" || it == "TRAM" || it == "COACH" || it == "SUBWAY" || it == "METRO" } &&
                lat != null && lon != null && position.distanceMetersTo(GeoPoint(lat, lon)) <= SAME_STOP_METERS
        }.minByOrNull { result ->
            position.distanceMetersTo(GeoPoint(result.lat!!, result.lon!!))
        }
        return match?.id?.also { resolvedStopCodes[station.id] = it }
    }

    private companion object {
        const val MAX_SEARCHED_STATIONS = 200
        const val NS_INDEX_TIMEOUT_MS = 4_000L

        /** A built-in stop is only matched to a search result this close, as names repeat across the world. */
        const val SAME_STOP_METERS = 1_500.0

        /** Strong enough to keep other countries out of the ten results, too strong buries an exact match. */
        const val SEARCH_BIAS = 5.0
        val CentreOfNetherlands = GeoPoint(52.2, 5.3)
    }
}

internal inline fun <T> repoAttempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (t: Throwable) {
    Result.failure(t)
}
