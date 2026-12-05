package nl.nanartravel.app.ui.departures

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
import nl.nanartravel.app.data.location.LocationTracker
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsDepartureDto
import nl.nanartravel.app.data.remote.NsProductDto
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.TransitRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeparturesViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val mock = MockTransitRepository()
    private val now = LocalDateTime.of(2026, 11, 5, 11, 0)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun departure(id: String, delay: Int, cancelled: Boolean) = Departure(
        tripId = id,
        station = mock.station("ut")!!,
        plannedTime = now.plusMinutes(5),
        delayMin = delay,
        mode = TransitMode.SPRINTER,
        operator = Operator.NS,
        badgeLabel = "SPR",
        lineName = "SPR 1",
        destination = "Den Haag Centraal",
        via = null,
        platform = "3",
        plannedPlatform = "3",
        crowd = null,
        cancelled = cancelled,
    )

    @Test
    fun aCancelledTrainIsCountedAsCancelledNotAsDelayedOrOnTime() = runTest {
        val board = listOf(departure("a", 0, cancelled = true), departure("b", 5, cancelled = true), departure("c", 2, cancelled = false))
        val transit = object : TransitRepository by mock {
            override fun departures(stationId: String, now: LocalDateTime, limit: Int) = board
        }
        val vm = DeparturesViewModel(transit, nowProvider = { now }, computeDispatcher = dispatcher)
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }
        assertEquals(2, vm.uiState.value.cancelledCount)
        assertEquals(1, vm.uiState.value.delayedCount)
    }

    @Test
    fun nsMarksACancelledDeparture() {
        val dto = NsDepartureDto(
            plannedDateTime = "2026-11-05T11:12:00+01:00",
            cancelled = true,
            product = NsProductDto(categoryCode = "SPR"),
        )
        assertTrue(NsApiMappers.mapDeparture(dto, mock.station("ut")!!)!!.cancelled)
    }

    private fun operatorOf(name: String) = NsApiMappers.mapDeparture(
        NsDepartureDto(plannedDateTime = "2026-11-05T11:12:00+01:00", product = NsProductDto(categoryCode = "ST", operatorName = name)),
        mock.station("ut")!!,
    )!!.operator

    @Test
    fun theAbbreviationsNsUsesForOperatorsAreUnderstood() {
        assertEquals(Operator.QBUZZ, operatorOf("R-net Qb"))
        assertEquals(Operator.ARRIVA, operatorOf("RRReis A"))
        assertEquals(Operator.ARRIVA, operatorOf("Blauwnet A"))
        assertEquals(Operator.OTHER, operatorOf("Blauwnet K"))
        assertEquals(Operator.NS, operatorOf("NS Int"))
    }

    private class FakeTracker(
        private val permitted: Boolean = true,
        private val last: GeoPoint? = null,
    ) : LocationTracker(null) {
        val fix = CompletableDeferred<GeoPoint?>()

        private fun gps(name: String, shortName: String, point: GeoPoint) =
            Station(Station.CURRENT_LOCATION_ID, name, shortName, location = point, isCurrentLocation = true)

        override fun hasPermission() = permitted
        override suspend fun lastKnown(labelPrefix: String, maxAgeMs: Long) = last?.let { gps(labelPrefix, labelPrefix, it) }
        override suspend fun freshLocation(labelPrefix: String) =
            fix.await()?.let { gps("$labelPrefix • Stationsplein", "Stationsplein", it) }
        override suspend fun refreshLocation(labelPrefix: String) = freshLocation(labelPrefix)
    }

    @Test
    fun defaultsToNearMeWhenLocationPermissionIsGranted() = runTest {
        val here = GeoPoint(51.443, 5.479)
        val tracker = FakeTracker(permitted = true, last = here)
        val vm = DeparturesViewModel(mock, nowProvider = { now }, locationTracker = tracker, computeDispatcher = dispatcher)
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        assertTrue(vm.uiState.value.selectedStation.isCurrentLocation)
        assertEquals(here, vm.uiState.value.selectedStation.location)

        tracker.fix.complete(here.offsetBy(meters = 25.0, bearingDegrees = 90.0))
        assertEquals(here, vm.uiState.value.selectedStation.location)
        assertTrue(vm.uiState.value.selectedStation.name.endsWith("Stationsplein"))
    }

    @Test
    fun fallsBackToDefaultStationWhenPermissionDeniedOrLocationUnavailable() = runTest {
        val deniedVm = DeparturesViewModel(mock, nowProvider = { now }, locationTracker = FakeTracker(permitted = false), computeDispatcher = dispatcher)
        backgroundScope.launch(dispatcher) { deniedVm.uiState.collect() }
        assertEquals("ut", deniedVm.uiState.value.selectedStation.id)
        assertFalse(deniedVm.uiState.value.selectedStation.isCurrentLocation)

        val noFixTracker = FakeTracker(permitted = true, last = null)
        val noFixVm = DeparturesViewModel(mock, nowProvider = { now }, locationTracker = noFixTracker, computeDispatcher = dispatcher)
        backgroundScope.launch(dispatcher) { noFixVm.uiState.collect() }
        assertTrue(noFixVm.uiState.value.selectedStation.isCurrentLocation)
        assertEquals(DataSourceStatus.LOADING, noFixVm.uiState.value.dataSource)

        noFixTracker.fix.complete(null)
        assertEquals("ut", noFixVm.uiState.value.selectedStation.id)
        assertFalse(noFixVm.uiState.value.selectedStation.isCurrentLocation)
    }

    @Test
    fun userStationSelectionWinsOverInFlightNearMeFix() = runTest {
        val tracker = FakeTracker(permitted = true, last = null)
        val vm = DeparturesViewModel(mock, nowProvider = { now }, locationTracker = tracker, computeDispatcher = dispatcher)
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        val ehv = mock.station("ehv")!!
        vm.selectStation(ehv)
        tracker.fix.complete(GeoPoint(51.443, 5.479))

        assertEquals("ehv", vm.uiState.value.selectedStation.id)
        assertFalse(vm.uiState.value.selectedStation.isCurrentLocation)
    }

    @Test
    fun showNearMeResetsArrivalsModeAndRestoresStationOnFailure() = runTest {
        val tracker = FakeTracker(permitted = false, last = null)
        val vm = DeparturesViewModel(mock, nowProvider = { now }, locationTracker = tracker, computeDispatcher = dispatcher)
        backgroundScope.launch(dispatcher) { vm.uiState.collect() }

        vm.selectStation(mock.station("ehv")!!)
        vm.setBoardMode(BoardMode.ARRIVALS)
        assertEquals(BoardMode.ARRIVALS, vm.uiState.value.boardMode)

        var unavailable = false
        vm.showNearMe("In de buurt") { unavailable = true }
        assertEquals(BoardMode.DEPARTURES, vm.uiState.value.boardMode)
        tracker.fix.complete(null)

        assertTrue(unavailable)
        assertEquals("ehv", vm.uiState.value.selectedStation.id)
    }
}
