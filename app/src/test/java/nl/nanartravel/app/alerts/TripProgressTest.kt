package nl.nanartravel.app.alerts

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Test

class TripProgressTest {
    private val home = Station("home", "Home", "Home", isAddress = true)
    private val ut = Station("ut", "Utrecht Centraal", "Utrecht")
    private val ht = Station("ht", "'s-Hertogenbosch", "Den Bosch")
    private val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
    private val t = LocalDateTime.of(2026, 11, 8, 8, 0)

    private fun leg(id: String, from: Station, to: Station, start: Long, end: Long, mode: TransitMode) = JourneyLeg(
        tripId = id, mode = mode, operator = null, lineName = id, direction = to.name, from = from, to = to,
        plannedDeparture = t.plusMinutes(start), plannedArrival = t.plusMinutes(end),
        accessRole = if (mode == TransitMode.WALK) AccessRole.FIRST_MILE else null,
    )

    private val journey = Journey(
        "j", home, ehv,
        listOf(
            leg("walk", home, ut, 0, 10, TransitMode.WALK),
            leg("IC 1", ut, ht, 14, 40, TransitMode.INTERCITY),
            leg("IC 2", ht, ehv, 46, 66, TransitMode.INTERCITY),
        ),
    )

    private fun at(minutes: Long) = TripProgress.stepAt(journey, t.plusMinutes(minutes))

    @Test
    fun theTripGoesThroughEachStepInOrder() {
        assertEquals(TripStepKind.GO_TO_STOP, at(-5).kind)
        assertEquals(TripStepKind.GO_TO_STOP, at(5).kind)
        assertEquals(TripStepKind.BOARD, at(12).kind)
        assertEquals(TripStepKind.MOVING, at(20).kind)
        assertEquals(TripStepKind.TRANSFER, at(42).kind)
        assertEquals(TripStepKind.MOVING, at(50).kind)
        assertEquals(TripStepKind.ARRIVED, at(70).kind)
    }

    @Test
    fun walkingToTheStopIsAboutTheTrainToCatch() {
        assertEquals("IC 1", at(5).leg?.lineName)
        assertEquals(t.plusMinutes(10), at(5).nextEventAt)
    }

    @Test
    fun eachStepCountsDownToItsEnd() {
        assertEquals(t.plusMinutes(14), at(12).nextEventAt)
        assertEquals(t.plusMinutes(40), at(20).nextEventAt)
        assertEquals(t.plusMinutes(46), at(42).nextEventAt)
        assertEquals("IC 2", at(42).leg?.lineName)
    }

    @Test
    fun progressRunsFromZeroToHundred() {
        assertEquals(0, at(-5).progressPercent)
        assertEquals(50, at(33).progressPercent)
        assertEquals(100, at(70).progressPercent)
    }
}
