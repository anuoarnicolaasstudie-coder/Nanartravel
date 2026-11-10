package nl.nanartravel.app.ui.departures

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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.location.LocationTracker
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.SettingsRepository
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.util.HhMm
import nl.nanartravel.app.util.minuteTickerFlow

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
    val delayedCount: Int = 0,
    val cancelledCount: Int = 0,
    val dataSource: nl.nanartravel.app.data.repository.DataSourceStatus =
        nl.nanartravel.app.data.repository.DataSourceStatus.LOADING,
    val activeDisruptions: List<Disruption> = emptyList(),
    val allDisruptions: List<Disruption> = emptyList(),
    val isRefreshing: Boolean = false,
)

class DeparturesViewModel(
    private val transit: TransitRepository,
    private val nowProvider: () -> LocalDateTime = LocalDateTime::now,
    private val settings: SettingsRepository? = null,
    private val locationTracker: LocationTracker? = null,
) : ViewModel() {

    /** The board opened last, also when it was a searched stop, else the first built-in one. */
    private val defaultStation = settings?.boardStationJson?.value
        ?.let(JourneyCodec::decodeStation)
        ?.let { stored -> transit.station(stored.id) ?: stored.also(transit::registerDynamicStation) }
        ?: transit.boardStations.first()
    private val selectedStation = MutableStateFlow(defaultStation)
    private val boardMode = MutableStateFlow(BoardMode.DEPARTURES)
    private val selectedMode = MutableStateFlow<TransitMode?>(null)
    private val isRefreshing = MutableStateFlow(false)
    private val searchResults = MutableStateFlow<List<Station>>(emptyList())
    private val isSearching = MutableStateFlow(false)
    private var searchJob: Job? = null
    private val showDisruptionsFlow = settings?.disruptionWarningsEnabled ?: flowOf(true)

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
        val boardKey = listOf(station.id, mode, now.withSecond(0).withNano(0), refreshSeq)
        val all = if (boardKey == cachedBoardKey) {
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
            delayedCount = all.count { it.delayMin > 0 && !it.cancelled },
            cancelledCount = all.count { it.cancelled },
            dataSource = transit.dataSourceForStation(station.id),
            activeDisruptions = disruptions,
            allDisruptions = if (showDisruptions) transit.activeDisruptionDetails() else emptyList(),
            isRefreshing = refreshing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = run {
            val now = nowProvider()
            val all = transit.departures(defaultStation.id, now, limit = 28)
            DeparturesUiState(
                boardStations = transit.boardStations,
                allStations = transit.stations,
                selectedStation = defaultStation,
                liveClockText = now.format(HhMm),
                departures = all,
                platformChangeCount = all.count { it.platformChanged },
                delayedCount = all.count { it.delayMin > 0 },
            )
        },
    )

    fun selectStation(station: Station) {
        transit.registerDynamicStation(station)
        selectedStation.value = station
        // Remembered for the next start and for the Departures widget. "Near me" moves with the traveller.
        if (!station.isCurrentLocation) settings?.setBoardStation(JourneyCodec.encodeStation(station))
    }

    /** "Near me": the board of every stop around the GPS position. [onUnavailable] runs without a position. */
    fun showNearMe(label: String, onUnavailable: () -> Unit) {
        viewModelScope.launch {
            val here = locationTracker?.refreshLocation(label)
            if (here == null) onUnavailable() else selectStation(here)
        }
    }

    fun setModeFilter(mode: TransitMode?) {
        selectedMode.value = mode
    }

    fun setBoardMode(mode: BoardMode) {
        boardMode.value = mode
    }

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

    /** Waits for a pause in typing, and drops the search before it so a slow answer cannot overwrite a newer one. */
    fun searchStations(query: String) {
        searchJob?.cancel()
        isSearching.value = query.trim().length >= MIN_SEARCH_LENGTH
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            // An address has no departures of its own.
            searchResults.value = transit.searchStations(query).filterNot { it.isAddress }
            isSearching.value = false
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 250L
        const val MIN_SEARCH_LENGTH = 2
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
