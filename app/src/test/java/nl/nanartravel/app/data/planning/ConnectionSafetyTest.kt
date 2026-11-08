package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransferInfo
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsLegDto
import nl.nanartravel.app.data.remote.NsLegStopDto
import nl.nanartravel.app.data.remote.NsProductDto
import nl.nanartravel.app.data.remote.NsTripDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionSafetyTest {
    private val a = Station("a", "A", "A")
    private val b = Station("b", "B", "B")
    private val at = LocalDateTime.of(2026, 11, 5, 12, 0)

    private fun ride(start: Long, end: Long, delayEnd: Int = 0, missed: Boolean = false) = JourneyLeg(
        tripId = "t$start",
        mode = TransitMode.INTERCITY,
        operator = null,
        lineName = "IC",
        direction = "B",
        from = a,
        to = b,
        plannedDeparture = at.plusMinutes(start),
        plannedArrival = at.plusMinutes(end),
        arrivalDelayMin = delayEnd,
        connectionMissed = missed,
    )

    @Test
    fun aDelayThatPassesTheNextDepartureIsAMissedConnection() {
        assertFalse(Journey("ok", a, b, listOf(ride(0, 30), ride(35, 60))).hasMissedConnection)
        assertTrue(Journey("late", a, b, listOf(ride(0, 30, delayEnd = 8), ride(35, 60))).hasMissedConnection)
    }

    @Test
    fun theSourceCanRuleOutAConnection() {
        assertTrue(Journey("ns", a, b, listOf(ride(0, 30), ride(35, 60, missed = true))).hasMissedConnection)
    }

    @Test
    fun aQuickChangeShorterThanTheEstimatedWalkIsNotCalledMissed() {
        fun transfer(window: Long) = TransferInfo(a, 5, window, "1", "2", TransitMode.INTERCITY, TransitMode.INTERCITY)
        assertFalse(transfer(2).isMissed)
        assertTrue(transfer(-1).isMissed)
    }

    private fun nsLeg(cancelled: Boolean, changePossible: Boolean = true) = NsLegDto(
        cancelled = cancelled,
        changePossible = changePossible,
        product = NsProductDto(number = "100", categoryCode = "IC"),
        origin = NsLegStopDto(name = "A", plannedDateTime = "2026-11-05T12:00:00+0100"),
        destination = NsLegStopDto(name = "B", plannedDateTime = "2026-11-05T12:30:00+0100"),
    )

    @Test
    fun aTripWithACancelledLegIsNotOffered() {
        val trip = NsTripDto(status = "NORMAL", legs = listOf(nsLeg(cancelled = false), nsLeg(cancelled = true)))
        assertNull(NsApiMappers.mapTrip(trip, a, b) { null })
    }

    @Test
    fun nsSayingAChangeCannotBeMadeReachesTheJourney() {
        val trip = NsTripDto(status = "NORMAL", legs = listOf(nsLeg(cancelled = false, changePossible = false)))
        assertTrue(NsApiMappers.mapTrip(trip, a, b) { null }!!.hasMissedConnection)
    }

    @Test
    fun aSavedJourneyCanBeFoundAgain() {
        val transit = MockTransitRepository()
        val planner = JourneyPlanner(transit)
        val time = LocalDateTime.of(2026, 11, 5, 9, 0)
        val saved = planner.plan("ut", "ehv", time, TimeMode.DEPART).first()
        val found = planner.refreshed(saved)
        assertNotNull(found)
        assertEquals(saved.plannedDeparture, found!!.plannedDeparture)
    }
}
