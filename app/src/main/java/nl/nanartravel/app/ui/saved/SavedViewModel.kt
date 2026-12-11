package nl.nanartravel.app.ui.saved

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.RouteHistoryEntry
import nl.nanartravel.app.data.repository.RouteHistoryRepository
import nl.nanartravel.app.data.repository.RouteHistoryRetention
import nl.nanartravel.app.data.repository.RouteHistoryState
import nl.nanartravel.app.data.repository.RouteMatcher
import nl.nanartravel.app.data.repository.RouteRecommendation
import nl.nanartravel.app.data.repository.SavedPlaces
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.SavedRouteRepository
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.ui.common.StationSearchController
import nl.nanartravel.app.util.minuteTickerFlow
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.pokeClockRefresh

@Immutable
data class SavedRouteWithPreview(
    val route: SavedRoute,
    val nextJourney: Journey?,
    val dataSource: DataSourceStatus = DataSourceStatus.LIVE_NS,
    val upcomingJourneys: List<Journey> = listOfNotNull(nextJourney),
)

@Immutable
data class SavedUiState(
    val items: List<SavedRouteWithPreview> = emptyList(),
    val stations: List<Station> = emptyList(),
    val stationSearchResults: List<Station> = emptyList(),
    val isSearchingStations: Boolean = false,
    val pinnedCount: Int = 0,
    val alertsEnabledCount: Int = 0,
    val isRefreshing: Boolean = false,
    /** False until the database has answered, so the screen never flashes "0 saved routes". */
    val isLoaded: Boolean = false,
    val historyEntries: List<RouteHistoryEntry> = emptyList(),
    val historyRetention: RouteHistoryRetention = RouteHistoryRetention.ONE_MONTH,
    val isHistoryFull: Boolean = false,
    val frequentRouteRecommendation: RouteRecommendation? = null,
    val savedRouteKeys: Set<String> = emptySet(),
)

class SavedViewModel(
    private val transit: TransitRepository,
    private val savedRepo: SavedRouteRepository,
    private val nowProvider: () -> LocalDateTime = ::nlNow,
    private val routeHistory: RouteHistoryRepository? = null,
    private val places: SavedPlaces? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val planner = JourneyPlanner(transit)
    private val isRefreshing = MutableStateFlow(false)
    private var refreshJob: Job? = null
    private var refreshToken: Long = 0L
    private val searchResults = MutableStateFlow<List<Station>>(emptyList())
    private val isSearching = MutableStateFlow(false)
    private val stationSearch = StationSearchController(
        scope = viewModelScope,
        transit = transit,
        onSearchingChanged = { isSearching.value = it },
        onResults = { results ->
            searchResults.value = results
            isSearching.value = false
        },
    )
    private val historyFlow = routeHistory?.state ?: flowOf(RouteHistoryState())
    private val placesContextFlow = places?.let { p ->
        combine(p.home, p.work, p.extraPlaces, p.placeLabels) { home, work, extra, labels ->
            labels to (listOfNotNull(home, work) + extra)
        }
    } ?: flowOf(emptyMap<String, String>() to emptyList())

    @Volatile
    private var cachedItemsKey: Any? = null

    @Volatile
    private var cachedItems: List<SavedRouteWithPreview> = emptyList()

    val uiState: StateFlow<SavedUiState> = combine(
        savedRepo.routes,
        minuteTickerFlow(nowProvider),
        transit.dataRefreshEvents,
        combine(isRefreshing, searchResults, isSearching) { r, s, busy -> Triple(r, s, busy) },
        historyFlow.combine(placesContextFlow) { history, placesCtx -> history to placesCtx },
    ) { routes, now, refreshSeq, (refreshing, results, searching), (historyState, placesCtx) ->
        val (placeLabels, knownPlaces) = placesCtx
        val nowMinute = now.withSecond(0).withNano(0)
        val itemsKey = listOf(routes, nowMinute, refreshSeq)
        val items = if (itemsKey == cachedItemsKey) {
            cachedItems
        } else {
            routes.map { route ->
                val planned = planner.plan(route.from.id, route.to.id, now, TimeMode.DEPART)
                    .filterNot { it.isDeparted(now) }
                val viable = planned.filter { !it.isCancelled && !it.hasMissedConnection }
                val upcoming = (viable.ifEmpty { planned }).take(MAX_UPCOMING_PER_ROUTE)
                SavedRouteWithPreview(
                    route = route,
                    nextJourney = upcoming.firstOrNull(),
                    dataSource = transit.dataSourceForRoute(route.from.id, route.to.id),
                    upcomingJourneys = upcoming,
                )
            }.also {
                cachedItemsKey = itemsKey
                cachedItems = it
            }
        }
        val savedKeys = buildSet {
            routes.forEach { add(RouteHistoryRepository.routeKey(it.from, it.to)) }
            historyState.entries.forEach { entry ->
                if (routes.any { saved ->
                        RouteMatcher.sameRoute(
                            fromA = saved.from,
                            toA = saved.to,
                            fromB = entry.from,
                            toB = entry.to,
                            placeLabels = placeLabels,
                            knownPlaces = knownPlaces,
                            bidirectional = false,
                        )
                    }
                ) {
                    add(entry.key)
                }
            }
        }
        val recommendation = historyState.recommendRoute(
            savedRoutes = routes,
            nowMs = clock(),
            placeLabels = placeLabels,
            knownPlaces = knownPlaces,
        )
        SavedUiState(
            items = items,
            stations = transit.stations,
            stationSearchResults = results,
            isSearchingStations = searching,
            pinnedCount = routes.count { it.pinned },
            alertsEnabledCount = routes.count { it.platformAlerts },
            isRefreshing = refreshing,
            isLoaded = true,
            historyEntries = historyState.entries,
            historyRetention = historyState.retention,
            isHistoryFull = historyState.isFull,
            frequentRouteRecommendation = recommendation,
            savedRouteKeys = savedKeys,
        )
    }.flowOn(computeDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SavedUiState(stations = transit.stations),
    )

    fun refresh() {
        refreshJob?.cancel()
        val token = ++refreshToken
        pokeClockRefresh()
        refreshJob = viewModelScope.launch {
            isRefreshing.value = true
            try {
                routeHistory?.pruneExpired()
                transit.forceRefresh()
                val now = nowProvider()
                val routes = savedRepo.routes.first()
                if (routes.isNotEmpty()) {
                    coroutineScope {
                        routes.map { route ->
                            async { transit.fetchJourneys(route.from.id, route.to.id, now, TimeMode.DEPART) }
                        }.awaitAll()
                    }
                }
            } finally {
                if (refreshToken == token) {
                    isRefreshing.value = false
                }
            }
        }
    }

    fun togglePinned(route: SavedRoute) {
        viewModelScope.launch {
            savedRepo.setPinned(route.id, !route.pinned)
        }
    }

    fun setPlatformAlerts(route: SavedRoute, enabled: Boolean) {
        viewModelScope.launch {
            savedRepo.setPlatformAlerts(route.id, enabled)
        }
    }

    fun deleteRoute(route: SavedRoute) {
        viewModelScope.launch {
            savedRepo.delete(route.id)
        }
    }

    fun swapRoute(route: SavedRoute) {
        viewModelScope.launch {
            savedRepo.swap(route)
        }
    }

    fun addRoute(from: Station, to: Station, pinned: Boolean = true, platformAlerts: Boolean = true) {
        if (from.id == to.id) return
        transit.registerDynamicStation(from)
        transit.registerDynamicStation(to)
        viewModelScope.launch {
            savedRepo.save(from.id, to.id, pinned = pinned, platformAlerts = platformAlerts)
        }
    }

    fun setHistoryRetention(retention: RouteHistoryRetention) {
        routeHistory?.setRetention(retention)
    }

    fun deleteHistoryEntry(key: String) {
        routeHistory?.deleteEntry(key)
    }

    fun clearHistory() {
        routeHistory?.clearAll()
    }

    fun saveHistoryEntryToMyRoutes(entry: RouteHistoryEntry) {
        addRoute(entry.from, entry.to, pinned = true, platformAlerts = false)
    }

    fun acceptFrequentRouteRecommendation() {
        val rec = uiState.value.frequentRouteRecommendation ?: return
        addRoute(rec.from, rec.to, pinned = true, platformAlerts = false)
    }

    fun dismissFrequentRouteRecommendation() {
        val rec = uiState.value.frequentRouteRecommendation ?: return
        routeHistory?.dismissRecommendation(rec.key)
    }

    /** Waits for a pause in typing, and drops the search before it. */
    fun searchStations(query: String) = stationSearch.search(query)

    private companion object {
        const val MAX_UPCOMING_PER_ROUTE = 5
    }

    class Factory(
        private val transit: TransitRepository,
        private val savedRepo: SavedRouteRepository,
        private val routeHistory: RouteHistoryRepository? = null,
        private val places: SavedPlaces? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SavedViewModel(transit, savedRepo, routeHistory = routeHistory, places = places) as T
    }
}
