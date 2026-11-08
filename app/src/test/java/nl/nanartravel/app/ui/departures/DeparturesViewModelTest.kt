package nl.nanartravel.app.ui.departures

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
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsDepartureDto
import nl.nanartravel.app.data.remote.NsProductDto
import nl.nanartravel.app.data.repository.TransitRepository
import org.junit.After
import org.junit.Assert.assertEquals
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
        val vm = DeparturesViewModel(transit, nowProvider = { now })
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
}
