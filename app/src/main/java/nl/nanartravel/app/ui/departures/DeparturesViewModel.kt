package nl.nanartravel.app.ui.departures

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.common.StationSearchController
import nl.nanartravel.app.data.location.LocationTracker
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.SettingsRepository
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.HhMm
import nl.nanartravel.app.util.minuteTickerFlow
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.pokeClockRefresh

enum class BoardMode { DEPARTURES, ARRIVALS }

@Immutable
data class DeparturesUiState(
    val boardStations: List<Station> = emptyList(),
    val allStations: List<Station> = emptyList(),
    val stationSearchResults: List<Station> = emptyList(),
    val isSearchingStations: Boolean = false,
    val selectedStation: Station,
    val boardMode: BoardMode = BoardMode.DEPARTURES,
    val selectedModeFilter: TransitMode? = null,
    /** The kinds of transport on this board. Filters for anything else would only ever show an empty list. */
    val availableModes: Set<TransitMode> = emptySet(),
    val liveClockText: String = "",
    val departures: List<Departure> = emptyList(),
    val platformChangeCount: Int = 0,
    val earlyCount: Int = 0,
    val delayedCount: Int = 0,
    val cancelledCount: Int = 0,
    val dataSource: nl.nanartravel.app.data.repository.DataSourceStatus =
        nl.nanartravel.app.data.repository.DataSourceStatus.LOADING,
    val activeDisruptions: List<Disruption> = emptyList(),
    val allDisruptions: List<Disruption> = emptyList(),
    val isRefreshing: Boolean = false,
)

private val Station.awaitsPosition: Boolean get() = isCurrentLocation && location == null

private fun Station.withNearMeLabel(label: String): Station {
    if (!isCurrentLocation) return this
    val address = name.substringAfter(" • ", "")
    return if (address.isEmpty()) {
        copy(name = label, shortName = label)
    } else {
        copy(name = "$label • $address", shortName = shortName.ifBlank { address })
    }
}

class DeparturesViewModel(
    private val transit: TransitRepository,
    private val nowProvider: () -> LocalDateTime = ::nlNow,
    private val settings: SettingsRepository? = null,
    private val locationTracker: LocationTracker? = null,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val nearMeLabel: String
        get() = stringsFor(settings?.language?.value ?: AppLanguage.NL).nearMe

    /** Fallback when location is unavailable or denied: last opened station, else the first built-in one. */
    private val fallbackStation: Station = settings?.boardStationJson?.value
        ?.let(JourneyCodec::decodeStation)
        ?.let { stored -> transit.station(stored.id) ?: stored.also(transit::registerDynamicStation) }
        ?: transit.boardStations.first()

    private val startNearMe: Boolean = locationTracker != null && locationTracker.hasPermission()

    private val initialStation: Station = if (startNearMe) {
        locationTracker?.currentStation?.value?.takeIf { it.location != null }
            ?.withNearMeLabel(nearMeLabel)
            ?.also(transit::registerDynamicStation)
            ?: Station(Station.CURRENT_LOCATION_ID, nearMeLabel, nearMeLabel, isCurrentLocation = true)
    } else {
        fallbackStation
    }

    private val selectedStation = MutableStateFlow(initialStation)
    private val boardMode = MutableStateFlow(BoardMode.DEPARTURES)
    private val selectedMode = MutableStateFlow<TransitMode?>(null)
    private val isRefreshing = MutableStateFlow(false)
    private val searchResults = MutableStateFlow<List<Station>>(emptyList())
    private val isSearching = MutableStateFlow(false)
    private var locatingJob: Job? = null
    private var refreshJob: Job? = null
    private var refreshToken: Long = 0L
    private var userSelectedStation: Boolean = false
    private val showDisruptionsFlow = settings?.disruptionWarningsEnabled ?: flowOf(true)
    // An address has no departures of its own.
    private val searchController = StationSearchController(
        scope = viewModelScope,
        transit = transit,
        filterResults = { results -> results.filterNot { it.isAddress } },
        onSearchingChanged = { isSearching.value = it },
        onResults = { results ->
            searchResults.value = results
            isSearching.value = false
        },
    )

    init {
        if (startNearMe) {
            locateNearMe(label = nearMeLabel, fallback = fallbackStation, onUnavailable = {})
        }
        locationTracker?.let { tracker ->
            viewModelScope.launch {
                tracker.currentStation.collect { live ->
                    if (live == null || live.location == null || userSelectedStation) return@collect
                    val current = selectedStation.value
                    val near = live.withNearMeLabel(nearMeLabel)
                    if (!current.isCurrentLocation || current.awaitsPosition || !live.isNear(current) || near.name != current.name) {
                        transit.registerDynamicStation(near)
                        selectedStation.value = near
                    }
                }
            }
        }
        settings?.let { source ->
            viewModelScope.launch {
                source.language.drop(1).collect {
                    if (selectedStation.value.isCurrentLocation) {
                        val relabeled = selectedStation.value.withNearMeLabel(nearMeLabel)
                        transit.registerDynamicStation(relabeled)
                        selectedStation.value = relabeled
                    }
                }
            }
        }
    }

    @Volatile
    private var cachedBoardKey: Any? = null

    @Volatile
    private var cachedAllDepartures: List<Departure> = emptyList()

    val uiState: StateFlow<DeparturesUiState> = combine(
        // The warnings switch is an input like the others, so it shows at once.
        combine(selectedStation, boardMode, showDisruptionsFlow) { s, m, show -> Triple(s, m, show) },
        selectedMode,
        minuteTickerFlow(nowProvider),
        transit.dataRefreshEvents,
        combine(isRefreshing, searchResults, isSearching) { r, s, busy -> Triple(r, s, busy) },
    ) { (station, mode, showDisruptions), modeFilter, now, refreshSeq, (refreshing, results, searching) ->
        val awaitsPosition = station.awaitsPosition
        val boardKey = listOf(station.id, station.location, mode, now.withSecond(0).withNano(0), refreshSeq)
        val all = if (awaitsPosition) {
            emptyList()
        } else if (boardKey == cachedBoardKey) {
            cachedAllDepartures
        } else {
            (if (mode == BoardMode.ARRIVALS) {
                transit.arrivals(station.id, now, limit = 28)
            } else {
                transit.departures(station.id, now, limit = 28)
            }).also {
                cachedBoardKey = boardKey
                cachedAllDepartures = it
            }
        }
        val filtered = if (modeFilter == null) all else all.filter { it.mode == modeFilter }
        val disruptions = if (showDisruptions) {
            transit.stationDisruptionDetails(station)
        } else {
            emptyList()
        }
        val boards = if (transit.boardStations.any { it.id == station.id }) {
            transit.boardStations
        } else {
            listOf(station) + transit.boardStations
        }
        DeparturesUiState(
            boardStations = boards,
            allStations = transit.stations,
            stationSearchResults = results,
            isSearchingStations = searching,
            selectedStation = station,
            boardMode = mode,
            selectedModeFilter = modeFilter,
            availableModes = all.map { it.mode }.toSet(),
            liveClockText = now.format(HhMm),
            departures = filtered,
            platformChangeCount = all.count { it.platformChanged },
            earlyCount = all.count { it.delayMin < 0 && !it.cancelled },
            delayedCount = all.count { it.delayMin > 0 && !it.cancelled },
            cancelledCount = all.count { it.cancelled },
            dataSource = if (awaitsPosition) {
                nl.nanartravel.app.data.repository.DataSourceStatus.LOADING
            } else {
                transit.dataSourceForStation(station.id)
            },
            activeDisruptions = disruptions,
            allDisruptions = if (showDisruptions) transit.activeDisruptionDetails() else emptyList(),
            isRefreshing = refreshing,
        )
    }.flowOn(computeDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = run {
            val now = nowProvider()
            val initStation = selectedStation.value
            val awaits = initStation.awaitsPosition
            val all = if (awaits) emptyList() else transit.departures(initStation.id, now, limit = 28)
            DeparturesUiState(
                boardStations = transit.boardStations,
                allStations = transit.stations,
                selectedStation = initStation,
                liveClockText = now.format(HhMm),
                departures = all,
                platformChangeCount = all.count { it.platformChanged },
                earlyCount = all.count { it.delayMin < 0 && !it.cancelled },
                delayedCount = all.count { it.delayMin > 0 && !it.cancelled },
                cancelledCount = all.count { it.cancelled },
                dataSource = if (awaits) {
                    nl.nanartravel.app.data.repository.DataSourceStatus.LOADING
                } else {
                    transit.dataSourceForStation(initStation.id)
                },
            )
        },
    )

    fun selectStation(station: Station) {
        if (!station.isCurrentLocation) {
            userSelectedStation = true
            locatingJob?.cancel()
        }
        if (station.isCurrentLocation || station.isBusStop) {
            boardMode.value = BoardMode.DEPARTURES
        }
        transit.registerDynamicStation(station)
        selectedStation.value = station
        // Remembered for the next start and for the Departures widget. "Near me" moves with the traveller.
        if (!station.isCurrentLocation) settings?.setBoardStation(JourneyCodec.encodeStation(station))
    }

    /** "Near me": the board of every stop around the GPS position. [onUnavailable] runs without a position. */
    fun showNearMe(label: String, onUnavailable: () -> Unit) {
        val fallback = selectedStation.value.takeUnless { it.isCurrentLocation } ?: fallbackStation
        userSelectedStation = false
        locateNearMe(label = label, fallback = fallback, onUnavailable = onUnavailable)
    }

    private fun locateNearMe(label: String, fallback: Station, onUnavailable: () -> Unit) {
        val tracker = locationTracker
        if (tracker == null) {
            onUnavailable()
            return
        }
        locatingJob?.cancel()
        val cached = tracker.currentStation.value?.takeIf { it.location != null }?.withNearMeLabel(label)
        if (cached != null) {
            transit.registerDynamicStation(cached)
            selectedStation.value = cached
        } else if (!selectedStation.value.isCurrentLocation) {
            selectedStation.value = Station(Station.CURRENT_LOCATION_ID, label, label, isCurrentLocation = true)
        }
        boardMode.value = BoardMode.DEPARTURES
        locatingJob = viewModelScope.launch {
            val quick = cached ?: tracker.lastKnown(label)?.withNearMeLabel(label)
            if (quick != null && !userSelectedStation && selectedStation.value.isCurrentLocation) {
                transit.registerDynamicStation(quick)
                selectedStation.value = quick
            }
            val fresh = tracker.freshLocation(label)?.withNearMeLabel(label)
            when {
                fresh != null && !userSelectedStation && selectedStation.value.isCurrentLocation -> {
                    val merged = if (quick != null && fresh.isNear(quick) && !fresh.name.contains(" • ") && quick.name.contains(" • ")) {
                        fresh.copy(name = quick.name, shortName = quick.shortName)
                    } else {
                        fresh
                    }
                    transit.registerDynamicStation(merged)
                    selectedStation.value = merged
                }
                fresh == null && quick == null -> {
                    if (!userSelectedStation && selectedStation.value.awaitsPosition) {
                        selectedStation.value = fallback
                    }
                    onUnavailable()
                }
            }
        }
    }

    private fun Station.isNear(other: Station?): Boolean {
        val here = location ?: return false
        val there = other?.location ?: return false
        return here.distanceMetersTo(there) <= SAME_PLACE_METERS
    }

    fun setModeFilter(mode: TransitMode?) {
        selectedMode.value = mode
    }

    fun setBoardMode(mode: BoardMode) {
        boardMode.value = mode
    }

    fun refresh() {
        refreshJob?.cancel()
        locatingJob?.cancel()
        val token = ++refreshToken
        pokeClockRefresh()
        refreshJob = viewModelScope.launch {
            isRefreshing.value = true
            try {
                if (selectedStation.value.isCurrentLocation) {
                    locationTracker?.refreshLocation(nearMeLabel)?.withNearMeLabel(nearMeLabel)?.let { fresh ->
                        if (selectedStation.value.isCurrentLocation) {
                            transit.registerDynamicStation(fresh)
                            selectedStation.value = fresh
                        }
                    }
                }
                transit.forceRefresh()
                val current = selectedStation.value
                if (!current.awaitsPosition) {
                    val now = nowProvider()
                    if (boardMode.value == BoardMode.ARRIVALS) {
                        transit.fetchArrivals(current.id, now, limit = 28)
                    } else {
                        transit.fetchDepartures(current.id, now, limit = 28)
                    }
                }
            } finally {
                if (refreshToken == token) {
                    isRefreshing.value = false
                }
            }
        }
    }

    /** Back on screen after [awayMs]: refreshes Near Me GPS after 30 s and triggers a live board check after 45 s. */
    fun onAppResumed(awayMs: Long) {
        pokeClockRefresh()
        val current = selectedStation.value
        val tracker = locationTracker?.takeIf { it.hasPermission() }
        if (tracker != null && awayMs >= STALE_POSITION_AFTER_MS && current.isCurrentLocation && locatingJob?.isActive != true) {
            locatingJob = viewModelScope.launch {
                tracker.refreshLocation(nearMeLabel)?.withNearMeLabel(nearMeLabel)?.let { fresh ->
                    if (!userSelectedStation && selectedStation.value.isCurrentLocation) {
                        transit.registerDynamicStation(fresh)
                        selectedStation.value = fresh
                    }
                }
            }
        }
        if (awayMs >= STALE_BOARD_AFTER_MS && !current.awaitsPosition) {
            val now = nowProvider()
            if (boardMode.value == BoardMode.ARRIVALS) {
                transit.arrivals(current.id, now, limit = 28)
            } else {
                transit.departures(current.id, now, limit = 28)
            }
        }
    }

    /** Waits for a pause in typing, and drops the search before it so a slow answer cannot overwrite a newer one. */
    fun searchStations(query: String) = searchController.search(query)

    private companion object {
        const val SAME_PLACE_METERS = 45.0
        const val STALE_POSITION_AFTER_MS = 30_000L
        const val STALE_BOARD_AFTER_MS = 45_000L
    }

    class Factory(
        private val transit: TransitRepository,
        private val settings: SettingsRepository? = null,
        private val locationTracker: LocationTracker? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DeparturesViewModel(transit = transit, settings = settings, locationTracker = locationTracker) as T
    }
}
