package nl.nanartravel.app.ui.planner

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.location.LocationTracker
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.planning.findSameRidesAs
import nl.nanartravel.app.data.planning.withAccessLegs
import nl.nanartravel.app.data.repository.RecordRouteResult
import nl.nanartravel.app.data.repository.RouteHistoryRepository
import nl.nanartravel.app.data.repository.RouteHistoryState
import nl.nanartravel.app.data.repository.RouteMatcher
import nl.nanartravel.app.data.repository.RouteRecommendation
import nl.nanartravel.app.data.repository.SavedPlaces
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.SavedRouteRepository
import nl.nanartravel.app.data.repository.SettingsRepository
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.data.repository.asSavedPlaceStation
import nl.nanartravel.app.data.repository.toSavedPlace
import nl.nanartravel.app.ui.common.StationSearchController
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.minuteTickerFlow
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.pokeClockRefresh

enum class PlaceSlot { HOME, WORK }

@Immutable
data class NextCommuteInfo(
    val route: SavedRoute,
    val journey: Journey,
    /** When to count down to. The countdown ticks in the UI, so the rest of the screen can stay still. */
    val departure: LocalDateTime = journey.departure,
    /** Title of an NS notice on this route, if there is one. */
    val disruptionTitle: String?,
    /** The times are from before the connection was lost, so "on time" cannot be promised. */
    val isOffline: Boolean = false,
    /** The source of this trip's times, which can differ from that of the search below it. */
    val dataSource: nl.nanartravel.app.data.repository.DataSourceStatus =
        nl.nanartravel.app.data.repository.DataSourceStatus.LIVE_NS,
) {
    val delayMin: Int get() = journey.effectiveDelayMin
    val isEarly: Boolean get() = journey.firstTransitDepartureDelayMin < 0 || delayMin < 0
    val platformChanged: Boolean get() = journey.hasPlatformChange
    val isDisrupted: Boolean
        get() = isOffline || journey.isCancelled || journey.hasMissedConnection ||
            isEarly || delayMin != 0 || platformChanged || disruptionTitle != null
    val isSevere: Boolean
        get() = !isOffline && (journey.isCancelled || journey.hasMissedConnection || isEarly || delayMin != 0)
}

@Immutable
data class PlannerUiState(
    val stations: List<Station> = emptyList(),
    val stationSearchResults: List<Station> = emptyList(),
    val isSearchingStations: Boolean = false,
    val fromStation: Station,
    val toStation: Station,
    val timeMode: TimeMode = TimeMode.DEPART,
    /** The moment chosen in the time sheet, or null for "Nu". */
    val customDateTime: LocalDateTime? = null,
    val queryDateTime: LocalDateTime = nlNow(),
    val today: LocalDate = queryDateTime.toLocalDate(),
    val options: JourneyOptions = JourneyOptions.Default,
    val canLoadEarlier: Boolean = true,
    val canLoadLater: Boolean = true,
    val journeys: List<Journey> = emptyList(),
    val savedRoutes: List<SavedRoute> = emptyList(),
    val isCurrentRouteSaved: Boolean = false,
    val nextCommute: NextCommuteInfo? = null,
    val selectedJourney: Journey? = null,
    val dataSource: nl.nanartravel.app.data.repository.DataSourceStatus =
        nl.nanartravel.app.data.repository.DataSourceStatus.LOADING,
    val activeDisruptionSummary: String? = null,
    val activeDisruptions: List<Disruption> = emptyList(),
    val allDisruptions: List<Disruption> = emptyList(),
    val isRefreshing: Boolean = false,
    val isLoading: Boolean = false,
    val hasCompletedSearch: Boolean = true,
    val currentLocationStation: Station? = null,
    /** The search starts or ends at the GPS position, and the phone is still finding out where that is. */
    val isLocating: Boolean = false,
    val homePlace: Station? = null,
    val workPlace: Station? = null,
    val extraPlaces: List<Station> = emptyList(),
    val placeLabels: Map<String, String> = emptyMap(),
    val recentPlaces: List<Station> = emptyList(),
    val frequentRouteRecommendation: RouteRecommendation? = null,
)

/** The "Storingen & werkzaamheden" setting hides the warnings on a journey too. */
private fun Journey.withWarnings(show: Boolean): Journey =
    if (show || disruptions.isEmpty()) this else copy(disruptions = emptyList())

/** The GPS position as an end of the search, before the phone has said where it is. */
private val Station.awaitsPosition: Boolean get() = isCurrentLocation && location == null

private fun Station.withLocationLabel(label: String): Station {
    if (!isCurrentLocation) return this
    val address = name.substringAfter(" • ", "")
    return if (address.isEmpty()) copy(name = label, shortName = label) else copy(name = "$label • $address")
}

class PlannerViewModel(
    private val transit: TransitRepository,
    private val savedRepo: SavedRouteRepository,
    private val nowProvider: () -> LocalDateTime = ::nlNow,
    enableLiveTicker: Boolean = true,
    private val planner: JourneyPlanner = JourneyPlanner(transit),
    private val locationTracker: LocationTracker? = null,
    private val settings: SettingsRepository? = null,
    private val places: SavedPlaces? = null,
    private val routeHistory: RouteHistoryRepository? = null,
    /** Where the screen's state is worked out. Tests pass their own, so a change shows without waiting. */
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** The "Start bij huidige locatie" setting. */
    private val startAtLocationEnabled: () -> Boolean = { settings?.startAtCurrentLocation?.value ?: true },
) : ViewModel() {

    private val defaultFrom = rememberedStation(settings?.lastFromStationJson)
        ?: transit.station("ut") ?: transit.stations.first()
    private val defaultTo = rememberedStation(settings?.lastToStationJson)
        ?: transit.station("ehv") ?: transit.stations.drop(1).first()

    /** A place from the last search. A searched stop or address has to be made known again after a restart. */
    private fun rememberedStation(json: String?): Station? {
        val stored = json?.let(JourneyCodec::decodeStation) ?: return null
        return transit.station(stored.id) ?: stored.also(transit::registerDynamicStation)
    }

    private data class QueryParams(
        val from: Station,
        val to: Station,
        val timeMode: TimeMode,
        val customDateTime: LocalDateTime?,
        val options: JourneyOptions = JourneyOptions.Default,
        val earlierPages: Int = 0,
        val laterPages: Int = 0,
        val selectedJourney: Journey? = null,
        val isRefreshing: Boolean = false,
        val stationSearchResults: List<Station> = emptyList(),
        val isSearchingStations: Boolean = false,
        val currentLocationStation: Station? = null,
        val replanSeq: Long = 0L,
    )

    private val initialStartsAtGps: Boolean =
        settings != null && startAtLocationEnabled() && locationTracker?.hasPermission() == true

    private val queryParams = MutableStateFlow(
        QueryParams(
            from = if (initialStartsAtGps) {
                Station(Station.CURRENT_LOCATION_ID, locationLabel, locationLabel, isCurrentLocation = true)
            } else {
                defaultFrom
            },
            to = if (initialStartsAtGps) Station.Empty else defaultTo,
            timeMode = TimeMode.DEPART,
            customDateTime = null,
            options = JourneyOptions.Default.copy(
                walkingSpeed = settings?.defaultWalkingSpeed?.value ?: JourneyOptions.Default.walkingSpeed,
            ),
        ),
    )

    private val stationSearch = StationSearchController(
        scope = viewModelScope,
        transit = transit,
        onSearchingChanged = { searching ->
            queryParams.update { it.copy(isSearchingStations = searching) }
        },
        onResults = { results ->
            queryParams.update { it.copy(stationSearchResults = results, isSearchingStations = false) }
        },
    )
    private var searchActionSeq: Long = 0L
    private var lastRecordedAtSearchSeq: Long = -1L
    private var refreshJob: Job? = null
    private var refreshToken: Long = 0L

    private val locationLabel: String
        get() = stringsFor(settings?.language?.value ?: AppLanguage.NL).currentLocation

    init {
        places?.home?.value?.let(transit::registerDynamicStation)
        places?.work?.value?.let(transit::registerDynamicStation)
        places?.extraPlaces?.value?.forEach(transit::registerDynamicStation)
        settings?.let { source ->
            viewModelScope.launch {
                source.language.drop(1).collect { relabelCurrentLocation() }
            }
            // The GPS position goes stale, so that end keeps the last place the traveller picked by name.
            viewModelScope.launch {
                queryParams.map { it.from to it.to }.distinctUntilChanged().drop(1).collect { (from, to) ->
                    source.setLastSearch(
                        from.takeUnless { it.isCurrentLocation || it.isBlank }?.let(JourneyCodec::encodeStation),
                        to.takeUnless { it.isCurrentLocation || it.isBlank }?.let(JourneyCodec::encodeStation),
                    )
                }
            }
        }
    }

    /** The label of the GPS position is part of its name, so it has to follow a change of language. */
    private fun relabelCurrentLocation() {
        val label = locationLabel
        queryParams.update { current ->
            current.copy(
                from = current.from.withLocationLabel(label),
                to = current.to.withLocationLabel(label),
                currentLocationStation = current.currentLocationStation?.withLocationLabel(label),
            )
        }
        queryParams.value.currentLocationStation?.let(transit::registerDynamicStation)
    }

    private val clockFlow = if (enableLiveTicker) {
        minuteTickerFlow(nowProvider)
    } else {
        MutableStateFlow(nowProvider())
    }

    /** An input like any other, so the "Storingen & werkzaamheden" switch shows at once and not at the next minute. */
    private val showDisruptionsFlow = settings?.disruptionWarningsEnabled ?: flowOf(true)

    @Volatile
    private var cachedPlanKey: Any? = null

    @Volatile
    private var cachedPlanJourneys: List<Journey> = emptyList()

    @Volatile
    private var cachedCommuteKey: Any? = null

    @Volatile
    private var cachedCommuteJourney: Journey? = null

    @Volatile
    private var cachedDisruptionsKey: Any? = null

    @Volatile
    private var cachedAllDisruptions: List<Disruption> = emptyList()

    private data class PlaceBundle(
        val home: Station?,
        val work: Station?,
        val recent: List<Station>,
        val extra: List<Station>,
        val labels: Map<String, String>,
    )

    private val historyStateFlow = routeHistory?.state ?: flowOf(RouteHistoryState())

    val uiState: StateFlow<PlannerUiState> = combine(
        queryParams.combine(showDisruptionsFlow) { params, show -> params to show },
        savedRepo.routes.combine(historyStateFlow) { saved, history -> saved to history },
        clockFlow,
        transit.dataRefreshEvents,
        places?.let { p -> combine(p.home, p.work, p.recent, p.extraPlaces, p.placeLabels, ::PlaceBundle) }
            ?: flowOf(PlaceBundle(null, null, emptyList(), emptyList(), emptyMap())),
    ) { (params, showDisruptions), (savedRoutes, _), now, refreshSeq, (home, work, recent, extraPlaces, placeLabels) ->
        val nowMinute = now.withSecond(0).withNano(0)
        val effectiveTime = (params.customDateTime ?: now).withSecond(0).withNano(0)
        val planKey = listOf(
            params.from.id,
            params.from.name,
            params.from.location,
            params.to.id,
            params.to.name,
            params.to.location,
            effectiveTime,
            nowMinute,
            params.timeMode,
            params.options,
            params.earlierPages,
            params.laterPages,
            params.replanSeq,
            refreshSeq,
        )
        // Nothing can be planned from "somewhere" or while destination is blank.
        val isIncomplete = params.from.isBlank || params.to.isBlank
        val isLocating = params.from.awaitsPosition || params.to.awaitsPosition
        val rawJourneys = if (isIncomplete || isLocating) {
            emptyList()
        } else if (planKey == cachedPlanKey) {
            cachedPlanJourneys
        } else {
            journeysFor(params, effectiveTime).also {
                cachedPlanKey = planKey
                cachedPlanJourneys = it
            }
        }
        val journeys = rawJourneys.map { it.withWarnings(showDisruptions) }
        val sourceStatus = when {
            isIncomplete -> nl.nanartravel.app.data.repository.DataSourceStatus.LIVE_NS
            isLocating -> nl.nanartravel.app.data.repository.DataSourceStatus.LOADING
            else -> transit.dataSourceForRoute(params.from.id, params.to.id)
        }

        val primaryRoute = if (params.to.isBlank) null else savedRoutes.firstOrNull { it.pinned } ?: savedRoutes.firstOrNull()
        val commuteKey = if (primaryRoute != null) {
            listOf(primaryRoute.id, primaryRoute.from.id, primaryRoute.to.id, nowMinute, params.options, refreshSeq)
        } else {
            null
        }
        // Door to door: full planner pipeline skips missed connections and prunes wasteful hops on the hero card too.
        val rawCommuteJourney = when {
            primaryRoute == null -> null
            commuteKey == cachedCommuteKey -> cachedCommuteJourney
            else -> planner.next(primaryRoute.from.id, primaryRoute.to.id, now, params.options)
                .also {
                    cachedCommuteKey = commuteKey
                    cachedCommuteJourney = it
                }
        }
        val commuteJourney = rawCommuteJourney?.withWarnings(showDisruptions)
        val nextCommute = if (primaryRoute != null && commuteJourney != null) {
            NextCommuteInfo(
                route = primaryRoute,
                journey = commuteJourney,
                disruptionTitle = commuteJourney.disruptions.firstOrNull()?.title,
                isOffline = transit.dataSourceForRoute(primaryRoute.from.id, primaryRoute.to.id) ==
                    nl.nanartravel.app.data.repository.DataSourceStatus.OFFLINE,
                dataSource = transit.dataSourceForRoute(primaryRoute.from.id, primaryRoute.to.id),
            )
        } else {
            null
        }

        // Only what affects a journey on screen, so the header and the cards always agree.
        val routeDisruptions = (journeys + listOfNotNull(commuteJourney)).flatMap { it.disruptions }.distinctBy { it.id }
        val routeDisruption = routeDisruptions.firstOrNull()?.title

        // Prefers fresh data from results or hero commute (matching by ID or ride sequence), keeping the snapshot once the journey has left the list.
        val selected = params.selectedJourney?.let { shown ->
            journeys.find { it.id == shown.id }
                ?: journeys.findSameRidesAs(shown)
                ?: commuteJourney?.takeIf { it.id == shown.id }
                ?: listOfNotNull(commuteJourney).findSameRidesAs(shown)
                ?: shown
        }

        val isLoadingNow = !isIncomplete && (
            isLocating ||
                sourceStatus == nl.nanartravel.app.data.repository.DataSourceStatus.LOADING ||
                (journeys.isEmpty() && transit.isLoadingJourneys(params.from.id, params.to.id, effectiveTime, params.timeMode, params.options))
            )
        val allDisruptions = if (!showDisruptions) {
            emptyList()
        } else if (cachedDisruptionsKey == refreshSeq) {
            cachedAllDisruptions
        } else {
            transit.activeDisruptionDetails().also {
                cachedDisruptionsKey = refreshSeq
                cachedAllDisruptions = it
            }
        }

        val knownPlaces = buildList {
            home?.let(::add)
            work?.let(::add)
            addAll(extraPlaces)
        }
        PlannerUiState(
            stations = transit.stations,
            stationSearchResults = params.stationSearchResults,
            isSearchingStations = params.isSearchingStations,
            fromStation = params.from,
            toStation = params.to,
            timeMode = params.timeMode,
            customDateTime = params.customDateTime,
            queryDateTime = effectiveTime.withSecond(0).withNano(0),
            today = now.toLocalDate(),
            options = params.options,
            canLoadEarlier = params.earlierPages < MAX_EXTRA_PAGES,
            canLoadLater = params.laterPages < MAX_EXTRA_PAGES,
            journeys = journeys,
            savedRoutes = savedRoutes,
            isCurrentRouteSaved = savedRoutes.any {
                RouteMatcher.sameRoute(
                    fromA = it.from,
                    toA = it.to,
                    fromB = params.from,
                    toB = params.to,
                    placeLabels = placeLabels,
                    knownPlaces = knownPlaces,
                    bidirectional = false,
                )
            },
            nextCommute = nextCommute,
            selectedJourney = selected,
            dataSource = sourceStatus,
            activeDisruptionSummary = routeDisruption,
            activeDisruptions = routeDisruptions,
            allDisruptions = allDisruptions,
            isRefreshing = params.isRefreshing,
            isLoading = isLoadingNow,
            hasCompletedSearch = !isIncomplete && !isLoadingNow,
            currentLocationStation = params.currentLocationStation,
            isLocating = isLocating,
            homePlace = home,
            workPlace = work,
            extraPlaces = extraPlaces,
            placeLabels = placeLabels,
            recentPlaces = recent.filterNot { it.id == params.from.id || it.id == params.to.id },
            frequentRouteRecommendation = routeHistory?.recommendRoute(
                savedRoutes = savedRoutes,
                placeLabels = placeLabels,
                knownPlaces = knownPlaces,
            ),
        )
    }
        // Every page of earlier or later journeys is another search to prepare, which is too much for the main
        // thread. The repository only reads its cache here and never waits, so any thread will do.
        .flowOn(computeDispatcher)
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = run {
            val now = nowProvider()
            val initParams = queryParams.value
            val initIncomplete = initParams.from.isBlank || initParams.to.isBlank || initParams.from.awaitsPosition
            val initialJourneys = if (initIncomplete) {
                emptyList()
            } else {
                planner.plan(initParams.from.id, initParams.to.id, now, TimeMode.DEPART)
            }
            PlannerUiState(
                stations = transit.stations,
                fromStation = initParams.from,
                toStation = initParams.to,
                queryDateTime = now,
                journeys = initialJourneys,
                hasCompletedSearch = !initIncomplete,
            )
        },
    )

    private fun journeysFor(params: QueryParams, time: LocalDateTime): List<Journey> {
        val fromId = params.from.id
        val toId = params.to.id
        var journeys = planner.plan(fromId, toId, time, params.timeMode, params.options)
        repeat(params.earlierPages) { journeys = planner.earlier(journeys, fromId, toId, params.options) + journeys }
        repeat(params.laterPages) { journeys = journeys + planner.later(journeys, fromId, toId, params.options) }
        return journeys
            .distinctBy { it.id }
            .sortedWith(
                compareBy<Journey>(
                    { it.isCancelled || it.hasMissedConnection },
                    { it.departure },
                    { it.arrival },
                    { it.transfers },
                ),
            )
    }

    /** Applies a change to the search itself, which starts the Eerder/Later paging over. */
    private fun updateSearch(change: (QueryParams) -> QueryParams) {
        queryParams.update { change(it).copy(earlierPages = 0, laterPages = 0) }
    }

    fun clearToStation() {
        updateSearch { it.copy(to = Station.Empty, selectedJourney = null) }
        settings?.clearLastToStation()
    }

    fun swapStations() {
        val before = queryParams.value
        if (before.from.isBlank || before.to.isBlank) return
        updateSearch { it.copy(from = it.to, to = it.from) }
        val after = queryParams.value
        if (after.from.id != before.from.id || after.to.id != before.to.id) {
            recordUserSearch(after.from, after.to)
        }
    }

    /** Saves Home or Work. The station picker also selects it, so this only stores it. */
    fun setPlace(slot: PlaceSlot, station: Station, customName: String? = null) {
        val saved = station.asSavedPlaceStation(slot.name)
        transit.registerDynamicStation(saved)
        when (slot) {
            PlaceSlot.HOME -> places?.saveHomePlace(saved.toSavedPlace().copy(customName = customName))
            PlaceSlot.WORK -> places?.saveWorkPlace(saved.toSavedPlace().copy(customName = customName))
        }
    }

    fun addExtraPlace(station: Station, customName: String? = null) {
        val saved = if (station.isCurrentLocation) {
            station.asSavedPlaceStation("extra_${System.currentTimeMillis()}")
        } else {
            station
        }
        transit.registerDynamicStation(saved)
        places?.addExtraPlace(saved, customName)
    }

    fun updateExtraPlace(index: Int, station: Station, customName: String? = null) {
        val saved = if (station.isCurrentLocation) {
            station.asSavedPlaceStation("extra_${System.currentTimeMillis()}")
        } else {
            station
        }
        transit.registerDynamicStation(saved)
        places?.updateExtraPlace(index, saved, customName)
    }

    fun renamePlace(stationId: String, customName: String?) {
        places?.renamePlace(stationId, customName)
    }

    fun removeExtraPlace(stationId: String) {
        places?.removeExtraPlace(stationId)
    }

    fun selectFromStation(station: Station) {
        transit.registerDynamicStation(station)
        places?.remember(station)
        val before = queryParams.value
        updateSearch { current ->
            if (!current.to.isBlank && station.id == current.to.id) {
                current.copy(from = station, to = current.from)
            } else {
                current.copy(from = station)
            }
        }
        val after = queryParams.value
        if (after.from.id != before.from.id || after.to.id != before.to.id) {
            recordUserSearch(after.from, after.to)
        }
    }

    fun selectToStation(station: Station) {
        transit.registerDynamicStation(station)
        places?.remember(station)
        val before = queryParams.value
        updateSearch { current ->
            if (!current.from.isBlank && !current.to.isBlank && station.id == current.from.id) {
                current.copy(to = station, from = current.to)
            } else {
                current.copy(to = station)
            }
        }
        val after = queryParams.value
        if (after.from.id != before.from.id || after.to.id != before.to.id) {
            recordUserSearch(after.from, after.to)
        }
    }

    /** Plans [from] to [to] leaving now, as the missed-ride notification asks. Neither end joins the recent places. */
    fun planRoute(from: Station, to: Station) {
        transit.registerDynamicStation(from)
        transit.registerDynamicStation(to)
        updateSearch { it.copy(from = from, to = to, customDateTime = null) }
        recordUserSearch(from, to)
    }

    fun selectSavedRoute(route: SavedRoute) {
        updateSearch { it.copy(from = route.from, to = route.to) }
        recordUserSearch(route.from, route.to)
    }

    private fun recordUserSearch(from: Station, to: Station) {
        val seq = ++searchActionSeq
        recordRouteIfReady(from, to, seq)
    }

    private fun currentKnownPlaces(): List<Station> = buildList {
        places?.home?.value?.let(::add)
        places?.work?.value?.let(::add)
        places?.extraPlaces?.value?.let(::addAll)
    }

    private fun recordRouteIfReady(from: Station, to: Station, seq: Long) {
        val history = routeHistory ?: return
        if (from.isBlank || to.isBlank || from.id == to.id || from.awaitsPosition || to.awaitsPosition) return
        if (lastRecordedAtSearchSeq == seq) return
        val result = history.recordRoute(
            from = from,
            to = to,
            placeLabels = places?.placeLabels?.value.orEmpty(),
            knownPlaces = currentKnownPlaces(),
        )
        if (result == RecordRouteResult.RECORDED || result == RecordRouteResult.UPDATED) {
            lastRecordedAtSearchSeq = seq
        }
    }

    fun setTimeMode(mode: TimeMode) {
        updateSearch { it.copy(timeMode = mode) }
    }

    /** Applies the time sheet's choice. */
    fun setQueryMoment(mode: TimeMode, moment: LocalDateTime) {
        updateSearch { it.copy(timeMode = mode, customDateTime = moment) }
    }

    fun resetToNow(mode: TimeMode) {
        updateSearch { it.copy(timeMode = mode, customDateTime = null) }
    }

    fun stepTimeMinutes(deltaMinutes: Long) {
        val current = uiState.value.queryDateTime
        updateSearch { it.copy(customDateTime = current.plusMinutes(deltaMinutes)) }
    }

    fun setOptions(options: JourneyOptions) {
        updateSearch { it.copy(options = options) }
    }

    fun loadEarlier() {
        queryParams.update { it.copy(earlierPages = (it.earlierPages + 1).coerceAtMost(MAX_EXTRA_PAGES)) }
    }

    fun loadLater() {
        queryParams.update { it.copy(laterPages = (it.laterPages + 1).coerceAtMost(MAX_EXTRA_PAGES)) }
    }

    fun openJourneyDetails(journey: Journey) {
        queryParams.update { it.copy(selectedJourney = journey.withAccessLegs(it.options)) }
        recordRouteIfReady(journey.from, journey.to, searchActionSeq)
    }

    fun dismissJourneyDetails() {
        queryParams.update { it.copy(selectedJourney = null) }
    }

    fun acceptFrequentRouteRecommendation() {
        val state = uiState.value
        val rec = state.frequentRouteRecommendation
            ?: routeHistory?.recommendRoute(
                savedRoutes = state.savedRoutes,
                placeLabels = state.placeLabels,
                knownPlaces = currentKnownPlaces(),
            )
            ?: return
        transit.registerDynamicStation(rec.from)
        transit.registerDynamicStation(rec.to)
        viewModelScope.launch {
            savedRepo.save(rec.from.id, rec.to.id, pinned = true)
        }
    }

    fun dismissFrequentRouteRecommendation() {
        val state = uiState.value
        val rec = state.frequentRouteRecommendation
            ?: routeHistory?.recommendRoute(
                savedRoutes = state.savedRoutes,
                placeLabels = state.placeLabels,
                knownPlaces = currentKnownPlaces(),
            )
            ?: return
        routeHistory?.dismissRecommendation(rec.key)
    }

    fun toggleSaveCurrentRoute() {
        val state = uiState.value
        if (state.fromStation.isBlank || state.toStation.isBlank) return
        val knownPlaces = currentKnownPlaces()
        viewModelScope.launch {
            val existing = state.savedRoutes.firstOrNull {
                RouteMatcher.sameRoute(
                    fromA = it.from,
                    toA = it.to,
                    fromB = state.fromStation,
                    toB = state.toStation,
                    placeLabels = state.placeLabels,
                    knownPlaces = knownPlaces,
                    bidirectional = false,
                )
            }
            if (existing != null) {
                savedRepo.delete(existing.id)
            } else {
                val fromToSave = RouteHistoryRepository.normalizeEndpoint(state.fromStation) ?: return@launch
                val toToSave = RouteHistoryRepository.normalizeEndpoint(state.toStation) ?: return@launch
                transit.registerDynamicStation(fromToSave)
                transit.registerDynamicStation(toToSave)
                savedRepo.save(fromToSave.id, toToSave.id, pinned = true)
            }
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        locationController.cancelLocating()
        val token = ++refreshToken
        pokeClockRefresh()
        refreshJob = viewModelScope.launch {
            queryParams.update { it.copy(isRefreshing = true) }
            try {
                if (queryParams.value.from.isCurrentLocation || queryParams.value.to.isCurrentLocation) {
                    val refreshed = locationTracker?.refreshLocation(locationLabel)
                    if (refreshed != null) {
                        transit.registerDynamicStation(refreshed)
                        queryParams.update { current ->
                            current.copy(
                                from = if (current.from.isCurrentLocation) refreshed else current.from,
                                to = if (current.to.isCurrentLocation) refreshed else current.to,
                                currentLocationStation = refreshed,
                            )
                        }
                    }
                }
                transit.forceRefresh()
                val params = queryParams.value
                if (!params.from.isBlank && !params.to.isBlank && !params.from.awaitsPosition && !params.to.awaitsPosition) {
                    val effectiveTime = (params.customDateTime ?: nowProvider()).withSecond(0).withNano(0)
                    transit.fetchJourneys(params.from.id, params.to.id, effectiveTime, params.timeMode, params.options)
                }
            } finally {
                if (refreshToken == token) {
                    queryParams.update { it.copy(isRefreshing = false) }
                }
            }
        }
    }

    /** Replans immediately from the traveller's current GPS position to [destination] leaving now. */
    fun replanFromCurrentLocation(destination: Station, onUnavailable: () -> Unit = {}) {
        pokeClockRefresh()
        transit.expireJourneys()
        transit.registerDynamicStation(destination)
        cachedPlanKey = null
        updateSearch {
            it.copy(
                to = destination,
                timeMode = TimeMode.DEPART,
                customDateTime = null,
                selectedJourney = null,
                replanSeq = it.replanSeq + 1L,
            )
        }
        useCurrentLocation(asOrigin = true, onUnavailable = onUnavailable)
    }

    /** Refreshes GPS position in the background when either endpoint is current location. */
    fun refreshActiveGpsIfNeeded() {
        val params = queryParams.value
        if (locationTracker?.hasPermission() != true) return
        if (params.from.isCurrentLocation || params.to.isCurrentLocation) {
            locationController.refreshIfActive()
        }
    }

    private val locationController by lazy {
        PlannerLocationController(
            scope = viewModelScope,
            locationTracker = locationTracker,
            defaultFrom = defaultFrom,
            defaultTo = defaultTo,
            startAtLocationEnabled = startAtLocationEnabled,
            locationLabel = { locationLabel },
            currentEnds = { queryParams.value.let { it.from to it.to } },
            onStartLocate = { asOrigin, clearDestination, placeholder ->
                val current = queryParams.value
                val targetEnd = if (asOrigin) current.from else current.to
                queryParams.update { state ->
                    val withOrigin = if (!targetEnd.isCurrentLocation) {
                        if (asOrigin) state.copy(from = placeholder) else state.copy(to = placeholder)
                    } else {
                        state
                    }
                    val withDest = if (clearDestination) withOrigin.copy(to = Station.Empty) else withOrigin
                    withDest.copy(earlierPages = 0, laterPages = 0)
                }
            },
            onApplyPosition = ::applyPosition,
            onRestoreFallback = { beforeFrom, beforeTo, clearDestination ->
                queryParams.update { current ->
                    current.copy(
                        from = if (current.from.awaitsPosition) beforeFrom else current.from,
                        to = if (current.to.awaitsPosition || (clearDestination && current.to.isBlank)) beforeTo else current.to,
                    )
                }
            },
            onSetPlace = ::setPlace,
            onAddExtraPlace = ::addExtraPlace,
            onUpdateExtraPlace = ::updateExtraPlace,
        )
    }

    /**
     * The location chip. Shows the phone's last position at once and a new fix after it, like the start does.
     * @param onUnavailable called when there is no position, which leaves the search as it was.
     */
    fun useCurrentLocation(asOrigin: Boolean = true, onUnavailable: () -> Unit = {}) =
        locationController.useCurrentLocation(asOrigin, onUnavailable)

    /** Resolves GPS and stores the resulting address as Home or Work. */
    fun useCurrentLocationForPlace(slot: PlaceSlot, customName: String? = null, onUnavailable: () -> Unit = {}) =
        locationController.useCurrentLocationForPlace(slot, customName, onUnavailable)

    /** Resolves GPS and adds or updates a saved extra place. */
    fun useCurrentLocationForExtraPlace(
        editIndex: Int? = null,
        customName: String? = null,
        onUnavailable: () -> Unit = {},
    ) = locationController.useCurrentLocationForExtraPlace(editIndex, customName, onUnavailable)

    /**
     * Opens the search at the GPS position, as the traveller is most likely leaving from where they are. The phone's
     * last position shows at once and a new fix follows. A fix only moves the search when it is somewhere else, so
     * the list does not load twice for the same place. Whatever the traveller picks in the meantime stays.
     *
     * Runs once per app start. [again] is for coming back after a long time away.
     * @param onUnavailable called when no position was found, which puts the search back as it was.
     */
    fun startAtCurrentLocation(again: Boolean = false, onUnavailable: () -> Unit = {}) =
        locationController.startAtCurrentLocation(again, onUnavailable)

    /** For a start that already says where to go: a reminder or a shortcut. The search is then left alone. */
    fun skipStartAtCurrentLocation() {
        locationController.skipStartAtCurrentLocation()
        queryParams.update { current ->
            if (current.from.awaitsPosition) {
                current.copy(
                    from = defaultFrom,
                    to = if (current.to.isBlank) defaultTo else current.to,
                )
            } else {
                current
            }
        }
    }

    /** Puts a new position in whichever end of the search is the GPS position. */
    private fun applyPosition(position: Station) {
        transit.registerDynamicStation(position)
        queryParams.update { current ->
            current.copy(
                from = if (current.from.isCurrentLocation) position else current.from,
                to = if (current.to.isCurrentLocation) position else current.to,
                currentLocationStation = position,
            )
        }
        if (searchActionSeq > 0L) {
            val current = queryParams.value
            recordRouteIfReady(current.from, current.to, searchActionSeq)
        }
    }

    /**
     * Back on screen after [awayMs]. After a long time it is a new start: from here, leaving now. After a shorter
     * break, refreshes GPS if used and triggers a cache-respecting live check for the displayed route.
     */
    fun onAppResumed(awayMs: Long) {
        pokeClockRefresh()
        val params = queryParams.value
        val tracker = locationTracker?.takeIf { it.hasPermission() }
        if (tracker != null && awayMs >= NEW_START_AFTER_MS && params.selectedJourney == null && startAtLocationEnabled()) {
            updateSearch { it.copy(customDateTime = null, timeMode = TimeMode.DEPART) }
            startAtCurrentLocation(again = true)
            return
        }
        if (tracker != null && awayMs >= STALE_POSITION_AFTER_MS && (params.from.isCurrentLocation || params.to.isCurrentLocation)) {
            locationController.refreshIfActive()
        }
        if (awayMs >= STALE_RESULTS_AFTER_MS && !params.from.isBlank && !params.to.isBlank &&
            !params.from.awaitsPosition && !params.to.awaitsPosition
        ) {
            val effectiveTime = (params.customDateTime ?: nowProvider()).withSecond(0).withNano(0)
            // Respects repository TTLs (45s NS / 175s Transitous) so coming back keeps live times fresh without spam.
            transit.planJourneys(params.from.id, params.to.id, effectiveTime, params.timeMode, params.options)
        }
    }

    /** Waits for a pause in typing, and drops the search before it so a slow answer cannot overwrite a newer one. */
    fun searchStations(query: String) = stationSearch.search(query)

    private companion object {
        /** Keeps the per-second recalculation cheap, as every page is another search. */
        const val MAX_EXTRA_PAGES = 6
        const val NEW_START_AFTER_MS = 30 * 60_000L
        const val STALE_POSITION_AFTER_MS = 30_000L
        const val STALE_RESULTS_AFTER_MS = 60_000L
    }

    class Factory(
        private val transit: TransitRepository,
        private val savedRepo: SavedRouteRepository,
        private val locationTracker: LocationTracker? = null,
        private val settings: SettingsRepository? = null,
        private val places: SavedPlaces? = null,
        private val routeHistory: RouteHistoryRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PlannerViewModel(
                transit = transit,
                savedRepo = savedRepo,
                locationTracker = locationTracker,
                settings = settings,
                places = places,
                routeHistory = routeHistory,
            ) as T
    }
}
