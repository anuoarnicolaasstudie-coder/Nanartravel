package nl.nanartravel.app.ui.saved

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.LocalDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.SavedRouteRepository
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.util.minuteTickerFlow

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
)

class SavedViewModel(
    private val transit: TransitRepository,
    private val savedRepo: SavedRouteRepository,
    nowProvider: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel() {

    private val planner = JourneyPlanner(transit)
    private val isRefreshing = MutableStateFlow(false)
    private val searchResults = MutableStateFlow<List<Station>>(emptyList())
    private val isSearching = MutableStateFlow(false)
    private var searchJob: Job? = null

    val uiState: StateFlow<SavedUiState> = combine(
        savedRepo.routes,
        minuteTickerFlow(nowProvider),
        transit.dataRefreshEvents,
        combine(isRefreshing, searchResults, isSearching) { r, s, busy -> Triple(r, s, busy) },
    ) { routes, now, _, (refreshing, results, searching) ->
        val items = routes.map { route ->
            val upcoming = planner.plan(route.from.id, route.to.id, now, TimeMode.DEPART)
                .filter { !it.departure.isBefore(now) }
                .take(MAX_UPCOMING_PER_ROUTE)
            SavedRouteWithPreview(
                route = route,
                nextJourney = upcoming.firstOrNull(),
                dataSource = transit.dataSourceForRoute(route.from.id, route.to.id),
                upcomingJourneys = upcoming,
            )
        }
        SavedUiState(
            items = items,
            stations = transit.stations,
            stationSearchResults = results,
            isSearchingStations = searching,
            pinnedCount = routes.count { it.pinned },
            alertsEnabledCount = routes.count { it.platformAlerts },
            isRefreshing = refreshing,
            isLoaded = true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SavedUiState(stations = transit.stations),
    )

    fun refresh() {
        viewModelScope.launch {
            isRefreshing.value = true
            try {
                transit.forceRefresh()
            } finally {
                isRefreshing.value = false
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

    /** Waits for a pause in typing, and drops the search before it. */
    fun searchStations(query: String) {
        searchJob?.cancel()
        isSearching.value = query.trim().length >= 2
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            searchResults.value = transit.searchStations(query)
            isSearching.value = false
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 250L
        const val MAX_UPCOMING_PER_ROUTE = 5
    }

    class Factory(
        private val transit: TransitRepository,
        private val savedRepo: SavedRouteRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SavedViewModel(transit, savedRepo) as T
    }
}
