package nl.nanartravel.app.ui.planner

import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.repository.FakeSavedRouteDao
import nl.nanartravel.app.data.repository.SavedRouteRepository
import org.junit.After
import org.junit.Assert.assertEquals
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
}
