package nl.nanartravel.app.ui.saved

import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.FakeSavedRouteDao
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.SavedRouteRepository
import nl.nanartravel.app.data.repository.TransitRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SavedViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val mock = MockTransitRepository()
    private val fixedNow = LocalDateTime.of(2026, 11, 5, 17, 30)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshReadsLiveRoutesFromRepositoryAndSerializesConcurrentCalls() = runTest {
        val dao = FakeSavedRouteDao()
        val savedRepo = SavedRouteRepository(dao, mock::station)
        savedRepo.save("ut", "ehv")

        val firstGate = CompletableDeferred<Unit>()
        var fetchCalls = 0
        var forceRefreshCalls = 0
        val repo = object : TransitRepository by mock {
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
                if (call == 1) firstGate.await()
                return mock.planJourneys(fromId, toId, time, mode, options)
            }
        }
        val vm = SavedViewModel(
            transit = repo,
            savedRepo = savedRepo,
            nowProvider = { fixedNow },
            computeDispatcher = dispatcher,
        )

        // Call refresh BEFORE uiState has been collected so uiState.value.items is still empty.
        vm.refresh()
        assertEquals(1, forceRefreshCalls)
        assertEquals(1, fetchCalls)

        // Second refresh cancels the in-flight first refresh and finishes cleanly.
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }
        vm.refresh()
        assertEquals(2, forceRefreshCalls)
        assertEquals(2, fetchCalls)
        assertFalse(vm.uiState.value.isRefreshing)
    }

    @Test
    fun resolveSavedDetailJourneysReconcilesByRideIdentityAndPreservesDeparted() {
        val ut = Station("ut", "Utrecht Centraal", "Utrecht")
        val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
        val route = SavedRoute(10L, ut, ehv, pinned = true, platformAlerts = false)
        val t0 = LocalDateTime.of(2026, 11, 5, 17, 36)

        val leg1 = JourneyLeg("b29-1", TransitMode.BUS, Operator.UOV, "Bus 29", "Science Park", ut, ehv, t0, t0.plusMinutes(20))
        val j1Old = Journey("j1-old", ut, ehv, listOf(leg1))
        val j1Live = Journey("j1-live", ut, ehv, listOf(leg1.copy(tripId = "b29-live", departureDelayMin = -2, arrivalDelayMin = -2)))
        val j2 = Journey("j2", ut, ehv, listOf(leg1.copy(tripId = "b29-next", plannedDeparture = t0.plusMinutes(15), plannedArrival = t0.plusMinutes(35))))

        val liveItem = SavedRouteWithPreview(route, j1Live, DataSourceStatus.LIVE_OTHER, listOf(j1Live, j2))
        val reconciled = resolveSavedDetailJourneys(
            requestedJourney = j1Old,
            requestedJourneys = listOf(j1Old),
            routeId = 10L,
            tripId = null,
            items = listOf(liveItem),
            trips = emptyList(),
        )
        assertEquals("j1-live", reconciled.journey.id)
        assertEquals(-2, reconciled.journey.effectiveDelayMin)
        assertEquals(listOf("j1-live", "j2"), reconciled.journeys.map { it.id })

        // Once j1 departs and falls off the live upcoming list, keep it viewable alongside fresh live plans.
        val departedItem = SavedRouteWithPreview(route, j2, DataSourceStatus.LIVE_OTHER, listOf(j2))
        val afterDeparture = resolveSavedDetailJourneys(
            requestedJourney = j1Live,
            requestedJourneys = listOf(j1Live, j2),
            routeId = 10L,
            tripId = null,
            items = listOf(departedItem),
            trips = emptyList(),
        )
        assertEquals("j1-live", afterDeparture.journey.id)
        assertEquals(listOf("j1-live", "j2"), afterDeparture.journeys.map { it.id })
        assertTrue(afterDeparture.journeys.size == 2)
    }
}
