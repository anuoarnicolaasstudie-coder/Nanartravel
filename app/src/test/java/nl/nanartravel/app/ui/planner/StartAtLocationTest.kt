package nl.nanartravel.app.ui.planner

import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import nl.nanartravel.app.data.location.LocationTracker
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.repository.FakeSavedRouteDao
import nl.nanartravel.app.data.repository.SavedRouteRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The Planner opens with the GPS position as its origin (Phase 6B). */
@OptIn(ExperimentalCoroutinesApi::class)
class StartAtLocationTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val transit = MockTransitRepository()
    private val home = GeoPoint(52.0800, 5.1400)

    /** A phone whose last position and new fix the test decides. The new fix arrives when the test says so. */
    private class FakeTracker(
        private val permitted: Boolean = true,
        private val last: GeoPoint? = null,
    ) : LocationTracker(null) {
        val fix = CompletableDeferred<GeoPoint?>()

        private fun gps(name: String, point: GeoPoint) =
            Station(Station.CURRENT_LOCATION_ID, name, name, location = point, isCurrentLocation = true)

        override fun hasPermission() = permitted
        override suspend fun lastKnown(labelPrefix: String, maxAgeMs: Long) = last?.let { gps(labelPrefix, it) }
        override suspend fun freshLocation(labelPrefix: String) = fix.await()?.let { gps("$labelPrefix • Lijnmarkt", it) }
        override suspend fun refreshLocation(labelPrefix: String) = freshLocation(labelPrefix)
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(tracker: LocationTracker, enabled: Boolean = true) = PlannerViewModel(
        transit = transit,
        savedRepo = SavedRouteRepository(FakeSavedRouteDao(), transit::station),
        nowProvider = { LocalDateTime.of(2026, 11, 4, 8, 30) },
        enableLiveTicker = false,
        locationTracker = tracker,
        computeDispatcher = dispatcher,
        startAtLocationEnabled = { enabled },
    ).also { vm -> backgroundScope.launch(dispatcher) { vm.uiState.collect() } }

    @Test
    fun theLastPositionShowsAtOnceAndAFixNearbyOnlyAddsTheAddress() = runTest {
        val tracker = FakeTracker(last = home)
        val vm = viewModel(tracker)

        vm.startAtCurrentLocation()
        assertTrue(vm.uiState.value.fromStation.isCurrentLocation)
        assertEquals(home, vm.uiState.value.fromStation.location)
        assertFalse(vm.uiState.value.isLocating)
        assertTrue("the destination starts blank", vm.uiState.value.toStation.isBlank)
        assertTrue(vm.uiState.value.journeys.isEmpty())

        tracker.fix.complete(home.offsetBy(meters = 30.0, bearingDegrees = 90.0))
        assertEquals("thirty metres is the same place", home, vm.uiState.value.fromStation.location)
        assertTrue(vm.uiState.value.fromStation.name.endsWith("Lijnmarkt"))
    }

    @Test
    fun aFixSomewhereElseMovesTheSearch() = runTest {
        val tracker = FakeTracker(last = home)
        val vm = viewModel(tracker)
        val further = home.offsetBy(meters = 900.0, bearingDegrees = 0.0)

        vm.startAtCurrentLocation()
        tracker.fix.complete(further)

        assertEquals(further, vm.uiState.value.fromStation.location)
    }

    @Test
    fun withoutPermissionOrWithTheSettingOffTheLastSearchStays() = runTest {
        val refused = viewModel(FakeTracker(permitted = false, last = home))
        refused.startAtCurrentLocation()
        assertEquals("ut", refused.uiState.value.fromStation.id)

        val switchedOff = viewModel(FakeTracker(last = home), enabled = false)
        switchedOff.startAtCurrentLocation()
        assertEquals("ut", switchedOff.uiState.value.fromStation.id)
    }

    @Test
    fun whileThePhoneIsLookingTheListLoadsAndAPickByTheTravellerWins() = runTest {
        val tracker = FakeTracker(last = null)
        val vm = viewModel(tracker)
        val picked = transit.stations.first { it.id != "ut" && it.id != "ehv" }

        vm.startAtCurrentLocation()
        assertTrue(vm.uiState.value.isLocating)
        assertTrue(vm.uiState.value.fromStation.isCurrentLocation)
        assertTrue(vm.uiState.value.journeys.isEmpty())

        vm.selectFromStation(picked)
        tracker.fix.complete(home)

        assertEquals(picked.id, vm.uiState.value.fromStation.id)
        assertFalse(vm.uiState.value.isLocating)
        assertNotNull("the position is still kept for the location chip", vm.uiState.value.currentLocationStation)
    }

    @Test
    fun withoutAnyPositionTheSearchGoesBackToWhatItWas() = runTest {
        val tracker = FakeTracker(last = null)
        val vm = viewModel(tracker)
        var told = false

        vm.startAtCurrentLocation { told = true }
        tracker.fix.complete(null)

        assertTrue(told)
        assertEquals("ut", vm.uiState.value.fromStation.id)
        assertFalse(vm.uiState.value.isLocating)
    }

    @Test
    fun itRunsOncePerStartAndAgainAfterALongTimeAway() = runTest {
        val tracker = FakeTracker(last = home)
        val vm = viewModel(tracker)
        vm.startAtCurrentLocation()
        tracker.fix.complete(home)
        vm.selectFromStation(transit.stations.first { it.id == "ut" })
        vm.setQueryMoment(TimeMode.ARRIVE, LocalDateTime.of(2026, 11, 5, 14, 5))

        vm.startAtCurrentLocation()
        assertEquals("a rotation must not undo the traveller's choice", "ut", vm.uiState.value.fromStation.id)

        vm.onAppResumed(awayMs = 5 * 60_000L)
        assertEquals("five minutes away changes nothing", "ut", vm.uiState.value.fromStation.id)

        vm.onAppResumed(awayMs = 45 * 60_000L)
        assertTrue(vm.uiState.value.fromStation.isCurrentLocation)
        assertTrue(vm.uiState.value.toStation.isBlank)
        assertEquals(null, vm.uiState.value.customDateTime)
        assertEquals(TimeMode.DEPART, vm.uiState.value.timeMode)
    }
}
