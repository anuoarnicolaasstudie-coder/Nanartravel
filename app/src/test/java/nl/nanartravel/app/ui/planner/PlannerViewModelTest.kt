package nl.nanartravel.app.ui.planner

import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import nl.nanartravel.app.data.location.LocationTracker
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.repository.FakeSavedRouteDao
import nl.nanartravel.app.data.repository.PlaceStore
import nl.nanartravel.app.data.repository.RouteHistoryRepository
import nl.nanartravel.app.data.repository.RouteHistoryStore
import nl.nanartravel.app.data.repository.SavedPlaces
import nl.nanartravel.app.data.repository.SavedRouteRepository
import nl.nanartravel.app.data.repository.TransitRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlannerViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val transit = MockTransitRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun swapStationsAndTimeModeUpdateJourneys() = runTest {
        val dao = FakeSavedRouteDao()
        val savedRepo = SavedRouteRepository(dao, transit::station)
        savedRepo.save("ut", "ehv")

        val fixedNow = LocalDateTime.of(2026, 11, 4, 8, 30)
        val vm = PlannerViewModel(
            transit = transit,
            savedRepo = savedRepo,
            nowProvider = { fixedNow },
            enableLiveTicker = false,
            computeDispatcher = dispatcher,
        )

        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        assertEquals("ut", vm.uiState.value.fromStation.id)
        assertEquals("ehv", vm.uiState.value.toStation.id)

        vm.swapStations()
        assertEquals("ehv", vm.uiState.value.fromStation.id)
        assertEquals("ut", vm.uiState.value.toStation.id)
        assertTrue(vm.uiState.value.journeys.all { it.from.id == "ehv" && it.to.id == "ut" })

        vm.setTimeMode(TimeMode.ARRIVE)
        assertEquals(TimeMode.ARRIVE, vm.uiState.value.timeMode)
    }

    private fun viewModel(now: LocalDateTime = LocalDateTime.of(2026, 11, 4, 8, 30)) = PlannerViewModel(
        transit = transit,
        savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station),
        nowProvider = { now },
        enableLiveTicker = false,
        computeDispatcher = dispatcher,
    )

    @Test
    fun timeSheetChoiceSearchesThatDayAndNuGoesBack() = runTest {
        val vm = viewModel()
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }
        val tomorrow = LocalDateTime.of(2026, 11, 5, 14, 5)

        vm.setQueryMoment(TimeMode.DEPART, tomorrow)
        assertEquals(tomorrow, vm.uiState.value.customDateTime)
        assertTrue(vm.uiState.value.journeys.all { it.departure.toLocalDate() == tomorrow.toLocalDate() })

        vm.resetToNow(TimeMode.ARRIVE)
        assertEquals(null, vm.uiState.value.customDateTime)
        assertEquals(TimeMode.ARRIVE, vm.uiState.value.timeMode)
    }

    @Test
    fun withoutAPositionTheSearchStaysAsItWasAndTheScreenIsTold() = runTest {
        val vm = viewModel()
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }
        var told = false

        vm.useCurrentLocation(asOrigin = true) { told = true }

        assertTrue(told)
        assertEquals("ut", vm.uiState.value.fromStation.id)
        assertEquals(null, vm.uiState.value.currentLocationStation)
    }

    @Test
    fun steppingTheTimeCrossesMidnightIntoTheNextDay() = runTest {
        val vm = viewModel(LocalDateTime.of(2026, 11, 4, 23, 50))
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }
        vm.stepTimeMinutes(15)
        assertEquals(LocalDateTime.of(2026, 11, 5, 0, 5), vm.uiState.value.customDateTime)
    }

    @Test
    fun everyJourneyHasAFareAndNoStretchIsAddedAtAStation() = runTest {
        val vm = viewModel()
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }
        assertTrue(vm.uiState.value.journeys.all { it.fareCents != null })

        vm.setOptions(JourneyOptions(firstMile = AccessMode.BIKE))
        assertEquals(AccessMode.BIKE, vm.uiState.value.options.firstMile)
        assertTrue(vm.uiState.value.journeys.all { it.firstMile == null && it.lastMile == null })
    }

    @Test
    fun pagingAddsUniqueJourneysAndANewSearchStartsOver() = runTest {
        val vm = viewModel()
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }
        val firstPage = vm.uiState.value.journeys

        vm.loadLater()
        vm.loadEarlier()
        val paged = vm.uiState.value.journeys
        assertTrue(paged.size > firstPage.size)
        assertEquals(paged.size, paged.distinctBy { it.id }.size)
        assertEquals(firstPage.first().id, paged.first { !it.departure.isBefore(firstPage.first().departure) }.id)

        vm.setOptions(JourneyOptions(stopsNearby = true))
        assertEquals(firstPage.size, vm.uiState.value.journeys.size)
    }

    @Test
    fun customPlaceNamesPropagateThroughPlannerUiState() = runTest {
        val backing = mutableMapOf<String, String>()
        val store = object : PlaceStore {
            override fun read(key: String) = backing[key]
            override fun write(key: String, value: String?) {
                if (value == null) backing.remove(key) else backing[key] = value
            }
        }
        val savedPlaces = SavedPlaces(store)
        val vm = PlannerViewModel(
            transit = transit,
            savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station),
            nowProvider = { LocalDateTime.of(2026, 11, 4, 8, 30) },
            enableLiveTicker = false,
            places = savedPlaces,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        val rondom = Station("addr-rondom", "de Rondom 1, Eindhoven", "de Rondom 1", location = GeoPoint(51.448, 5.490), isAddress = true)
        vm.addExtraPlace(rondom, customName = "School")
        assertEquals("School", vm.uiState.value.placeLabels[rondom.id])

        vm.renamePlace(rondom.id, "Uni")
        assertEquals("Uni", vm.uiState.value.placeLabels[rondom.id])

        vm.removeExtraPlace(rondom.id)
        assertEquals(null, vm.uiState.value.placeLabels[rondom.id])
    }

    private fun memoryHistory(nowMs: Long = 1_760_000_000_000L): RouteHistoryRepository {
        val backing = mutableMapOf<String, String>()
        val store = object : RouteHistoryStore {
            override fun read(key: String) = backing[key]
            override fun write(key: String, value: String?) {
                if (value == null) backing.remove(key) else backing[key] = value
            }
        }
        return RouteHistoryRepository(store = store, clock = { nowMs })
    }

    @Test
    fun searchingRecordsHistoryAndFrequentRouteCanBeAccepted() = runTest {
        val history = memoryHistory()
        val savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station)
        val vm = PlannerViewModel(
            transit = transit,
            savedRepo = savedRepo,
            nowProvider = { LocalDateTime.of(2026, 11, 4, 8, 30) },
            enableLiveTicker = false,
            routeHistory = history,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        val ut = transit.station("ut")!!
        val std = transit.station("std")!!
        val gvc = transit.station("gvc")!!

        // Search ut -> std once; stepping time or refreshing must not duplicate the entry.
        vm.selectToStation(std)
        vm.stepTimeMinutes(15)
        vm.setOptions(JourneyOptions(stopsNearby = true))
        assertEquals(1, history.state.value.entries.first { it.key == RouteHistoryRepository.routeKey(ut, std) }.count)
        assertNull(vm.uiState.value.frequentRouteRecommendation)

        // Search ut -> std two more times (total 3) to trigger the smart recommendation.
        vm.selectToStation(gvc)
        vm.selectToStation(std)
        vm.selectToStation(gvc)
        vm.selectToStation(std)

        val rec = vm.uiState.value.frequentRouteRecommendation
        assertNotNull(rec)
        assertEquals("ut", rec!!.from.id)
        assertEquals("std", rec.to.id)
        assertEquals(3, rec.count)

        // Accepting saves the route to My routes and clears the recommendation.
        vm.acceptFrequentRouteRecommendation()
        assertTrue(vm.uiState.value.savedRoutes.any { it.from.id == "ut" && it.to.id == "std" })
        assertNull(vm.uiState.value.frequentRouteRecommendation)
    }

    @Test
    fun dismissingFrequentRouteRecommendationHidesItWithoutSaving() = runTest {
        val history = memoryHistory()
        val savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station)
        val vm = PlannerViewModel(
            transit = transit,
            savedRepo = savedRepo,
            nowProvider = { LocalDateTime.of(2026, 11, 4, 8, 30) },
            enableLiveTicker = false,
            routeHistory = history,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        val ut = transit.station("ut")!!
        val gvc = transit.station("gvc")!!
        repeat(3) { vm.planRoute(ut, gvc) }

        assertNotNull(vm.uiState.value.frequentRouteRecommendation)
        vm.dismissFrequentRouteRecommendation()

        assertNull(vm.uiState.value.frequentRouteRecommendation)
        assertTrue(vm.uiState.value.savedRoutes.isEmpty())

        // Taking it again does not resurface the dismissed recommendation.
        vm.planRoute(ut, gvc)
        assertNull(vm.uiState.value.frequentRouteRecommendation)
    }

    @Test
    fun isLoadingReflectsInFlightJourneyQueryAndOnAppResumedChecksFreshness() = runTest {
        var loading = true
        var planCalls = 0
        val repo = object : nl.nanartravel.app.data.repository.TransitRepository by transit {
            override fun planJourneys(
                fromId: String,
                toId: String,
                time: LocalDateTime,
                mode: TimeMode,
                options: JourneyOptions,
            ): List<nl.nanartravel.app.data.model.Journey> {
                planCalls++
                return if (loading) emptyList() else transit.planJourneys(fromId, toId, time, mode, options)
            }

            override fun isLoadingJourneys(
                fromId: String,
                toId: String,
                time: LocalDateTime,
                mode: TimeMode,
                options: JourneyOptions,
            ): Boolean = loading

            override fun dataSourceForRoute(fromId: String, toId: String) =
                nl.nanartravel.app.data.repository.DataSourceStatus.LIVE_NS
        }
        val vm = PlannerViewModel(
            transit = repo,
            savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station),
            nowProvider = { LocalDateTime.of(2026, 11, 4, 8, 30) },
            enableLiveTicker = false,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        assertTrue("In-flight empty fetch must keep isLoading true", vm.uiState.value.isLoading)
        loading = false
        val beforeResume = planCalls
        vm.onAppResumed(awayMs = 90_000L)
        assertTrue("Resuming after >= 60s should check freshness even without GPS", planCalls > beforeResume)
    }

    @Test
    fun clearToStationResetsDestinationAndHidesUnsolicitedNextCommute() = runTest {
        val dao = FakeSavedRouteDao()
        val savedRepo = SavedRouteRepository(dao, transit::station)
        savedRepo.save("ut", "ehv")
        val vm = PlannerViewModel(
            transit = transit,
            savedRepo = savedRepo,
            nowProvider = { LocalDateTime.of(2026, 11, 4, 8, 30) },
            enableLiveTicker = false,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        assertNotNull(vm.uiState.value.nextCommute)
        vm.clearToStation()

        assertTrue(vm.uiState.value.toStation.isBlank)
        assertTrue(vm.uiState.value.journeys.isEmpty())
        assertNull(vm.uiState.value.nextCommute)
    }

    @Test
    fun savedAddressRouteSuppressesGpsStreetFrequentRouteRecommendationAndMarksRouteSaved() = runTest {
        val homePos = GeoPoint(52.0772, 5.1029)
        val workPos = GeoPoint(52.0851, 5.1342)
        val savedHome = Station(
            id = "addr_van_vollenhoven_655",
            name = "Van Vollenhovenlaan 655, Utrecht",
            shortName = "Van Vollenhovenlaan 655",
            location = homePos,
            isAddress = true,
        )
        val work = Station(
            id = "addr_ina_boudier_64",
            name = "Ina Boudier-Bakkerhof 64, Utrecht",
            shortName = "Ina Boudier-Bakkerhof 64",
            location = workPos,
            isAddress = true,
        )
        val gpsHome = Station(
            id = Station.CURRENT_LOCATION_ID,
            name = "Current location • Van Vollenhovenlaan, Utrecht",
            shortName = "Van Vollenhovenlaan, Utrecht",
            location = homePos.offsetBy(140.0, 90.0),
            isCurrentLocation = true,
        )

        val dynamicStations = mapOf(savedHome.id to savedHome, work.id to work)
        val dao = FakeSavedRouteDao()
        val savedRepo = SavedRouteRepository(dao, { id -> dynamicStations[id] ?: transit.station(id) })
        savedRepo.save(savedHome.id, work.id, pinned = true)

        val history = memoryHistory()
        val vm = PlannerViewModel(
            transit = transit,
            savedRepo = savedRepo,
            nowProvider = { LocalDateTime.of(2026, 11, 4, 8, 30) },
            enableLiveTicker = false,
            routeHistory = history,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        repeat(3) { vm.planRoute(gpsHome, work) }

        assertEquals(1, vm.uiState.value.savedRoutes.size)
        assertNull(vm.uiState.value.frequentRouteRecommendation)
        assertTrue(vm.uiState.value.isCurrentRouteSaved)
    }

    @Test
    fun selectedJourneyReconcilesByRideIdentityWhenJourneyIdChanges() = runTest {
        val ut = transit.station("ut")!!
        val ehv = transit.station("ehv")!!
        val t0 = LocalDateTime.of(2026, 11, 4, 17, 36)
        val initialLeg = JourneyLeg(
            tripId = "bus-29-1",
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            lineName = "Bus 29",
            direction = "Science Park",
            from = ut,
            to = ehv,
            plannedDeparture = t0,
            plannedArrival = t0.plusMinutes(20),
            departureDelayMin = 0,
            arrivalDelayMin = 0,
        )
        val initialJourney = Journey("motis-1", ut, ehv, listOf(initialLeg))
        val updatedJourney = Journey(
            "motis-1-shifted",
            ut,
            ehv,
            listOf(initialLeg.copy(tripId = "bus-29-live", departureDelayMin = -2, arrivalDelayMin = -2)),
        )
        var currentResults = listOf(initialJourney)
        val refreshEvents = MutableStateFlow(0L)
        val repo = object : TransitRepository by transit {
            override val dataRefreshEvents: StateFlow<Long> = refreshEvents
            override fun planJourneys(
                fromId: String,
                toId: String,
                time: LocalDateTime,
                mode: TimeMode,
                options: JourneyOptions,
            ): List<Journey> = currentResults
        }
        val vm = PlannerViewModel(
            transit = repo,
            savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station),
            nowProvider = { t0.minusMinutes(5) },
            enableLiveTicker = false,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        vm.openJourneyDetails(initialJourney)
        assertEquals("motis-1", vm.uiState.value.selectedJourney?.id)

        currentResults = listOf(updatedJourney)
        refreshEvents.value = 1L

        assertEquals("motis-1-shifted", vm.uiState.value.selectedJourney?.id)
        assertEquals(-2, vm.uiState.value.selectedJourney?.effectiveDelayMin)
    }

    @Test
    fun replanFromCurrentLocationSetsGpsOriginAndResetsToNow() = runTest {
        val stopPos = GeoPoint(52.0810, 5.1110)
        var expireCalls = 0
        val repo = object : TransitRepository by transit {
            override fun expireJourneys() {
                expireCalls++
            }
        }
        val tracker = object : LocationTracker(null) {
            override fun hasPermission() = true
            override suspend fun lastKnown(labelPrefix: String, maxAgeMs: Long) =
                Station(Station.CURRENT_LOCATION_ID, labelPrefix, labelPrefix, location = stopPos, isCurrentLocation = true)
            override suspend fun freshLocation(labelPrefix: String) =
                Station(Station.CURRENT_LOCATION_ID, "$labelPrefix • Koningin Wilhelminalaan", "Koningin Wilhelminalaan", location = stopPos, isCurrentLocation = true)
            override suspend fun refreshLocation(labelPrefix: String) = freshLocation(labelPrefix)
        }
        val vm = PlannerViewModel(
            transit = repo,
            savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station),
            nowProvider = { LocalDateTime.of(2026, 11, 4, 17, 34) },
            enableLiveTicker = false,
            locationTracker = tracker,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        val dest = transit.station("gvc")!!
        vm.setQueryMoment(TimeMode.ARRIVE, LocalDateTime.of(2026, 11, 5, 10, 0))
        vm.openJourneyDetails(vm.uiState.value.journeys.first())

        vm.replanFromCurrentLocation(dest)

        assertEquals(1, expireCalls)
        assertTrue(vm.uiState.value.fromStation.isCurrentLocation)
        assertEquals(stopPos, vm.uiState.value.fromStation.location)
        assertEquals(dest.id, vm.uiState.value.toStation.id)
        assertNull(vm.uiState.value.customDateTime)
        assertEquals(TimeMode.DEPART, vm.uiState.value.timeMode)
        assertNull(vm.uiState.value.selectedJourney)
    }

    @Test
    fun concurrentRefreshCancelsPreviousWithoutStaleRefreshingState() = runTest {
        val firstFetchGate = CompletableDeferred<Unit>()
        var fetchCalls = 0
        var forceRefreshCalls = 0
        val repo = object : TransitRepository by transit {
            override suspend fun forceRefresh() {
                forceRefreshCalls++
            }
            override suspend fun fetchJourneys(
                fromId: String,
                toId: String,
                time: LocalDateTime,
                mode: TimeMode,
                options: JourneyOptions,
            ): List<Journey> {
                val call = ++fetchCalls
                if (call == 1) firstFetchGate.await()
                return transit.planJourneys(fromId, toId, time, mode, options)
            }
        }
        val vm = PlannerViewModel(
            transit = repo,
            savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station),
            nowProvider = { LocalDateTime.of(2026, 11, 4, 8, 30) },
            enableLiveTicker = false,
            computeDispatcher = dispatcher,
        )
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        vm.refresh()
        assertTrue(vm.uiState.value.isRefreshing)

        vm.refresh()
        assertEquals(2, forceRefreshCalls)
        assertEquals(2, fetchCalls)
        assertFalse(vm.uiState.value.isRefreshing)
    }

    @Test
    fun journeyOptionsDraftPreservesWalkingSpeed() {
        val initial = JourneyOptions(
            walkingSpeed = WalkingSpeed.FAST,
            extraTransferMinutes = 2,
            stopsNearby = false,
        )
        val draft = JourneyOptionsDraft(initial)
        draft.stopsNearby = true
        val applied = draft.toOptions()

        assertEquals(WalkingSpeed.FAST, applied.walkingSpeed)
        assertEquals(2, applied.extraTransferMinutes)
        assertTrue(applied.stopsNearby)
    }
}
