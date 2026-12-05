package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRidesTest {
    private val t = LocalDateTime.of(2026, 11, 11, 8, 0)
    private val here = Station("gps_current_location", "Here", "Here", isCurrentLocation = true)
    private val a = Station("a", "A", "A")
    private val b = Station("b", "B", "B")
    private val c = Station("c", "C", "C")

    private fun leg(
        tripId: String, line: String, from: Station, to: Station, start: Long, end: Long, mode: TransitMode,
        depDelay: Int = 0, arrDelay: Int = 0, train: String? = null, platform: String? = null,
    ) = JourneyLeg(
        tripId = tripId, mode = mode, operator = null, lineName = line, direction = to.name, from = from, to = to,
        plannedDeparture = t.plusMinutes(start), plannedArrival = t.plusMinutes(end),
        departureDelayMin = depDelay, arrivalDelayMin = arrDelay, departurePlatform = platform, trainNumber = train,
    )

    private val journey = Journey(
        "mine", here, c,
        listOf(
            leg("walk", "walk", here, a, 0, 5, TransitMode.WALK),
            leg("bus-1", "12", a, b, 6, 20, TransitMode.BUS),
            leg("ic-1", "IC 3559", b, c, 25, 50, TransitMode.INTERCITY, train = "3559", platform = "5"),
        ),
    )

    private fun answer(vararg legs: JourneyLeg) = Journey("answer", legs.first().from, legs.last().to, legs.toList())

    @Test
    fun aLateBusIsFoundFromItsOwnStops() {
        val live = journey.withLiveRides(listOf(answer(leg("other-id", "12", a, b, 6, 20, TransitMode.BUS, 3, 4))))!!
        assertEquals("mine", live.id)
        assertEquals(3, live.legs[1].departureDelayMin)
        assertEquals(4, live.legs[1].arrivalDelayMin)
        assertEquals(journey.legs[0], live.legs[0])
        assertEquals(journey.legs[2], live.legs[2])
    }

    @Test
    fun aTrainIsFoundByItsNumberAlsoWithThePrefixNsAdds() {
        val ns = leg("ns", "Intercity", b, c, 25, 50, TransitMode.INTERCITY, 2, 2, train = "303559", platform = "7")
        val live = journey.withLiveRides(listOf(answer(ns)))!!
        assertEquals(2, live.legs[2].departureDelayMin)
        assertEquals("7", live.legs[2].departurePlatform)
    }

    @Test
    fun aTrainBackOnTimeLosesItsDelay() {
        val late = journey.copy(legs = journey.legs.map { if (it.tripId == "ic-1") it.copy(departureDelayMin = 1) else it })
        val live = late.withLiveRides(listOf(answer(leg("ns", "IC", b, c, 25, 50, TransitMode.INTERCITY, train = "3559"))))!!
        assertEquals(0, live.legs[2].departureDelayMin)
    }

    @Test
    fun theNextBusOfTheSameLineIsAnotherRide() {
        assertNull(journey.withLiveRides(listOf(answer(leg("bus-2", "12", a, b, 16, 30, TransitMode.BUS, 5, 5)))))
    }

    @Test
    fun theArrivalOfARideThatGoesOnFurtherIsNotCopied() {
        val further = leg("bus-1", "12", a, c, 6, 40, TransitMode.BUS, 3, 9)
        val live = journey.withLiveRides(listOf(answer(further)))!!
        assertEquals(3, live.legs[1].departureDelayMin)
        assertEquals(0, live.legs[1].arrivalDelayMin)
    }

    @Test
    fun oppositeDirectionBusAtSameMinuteIsNotMatched() {
        val opposite = leg("opp-bus", "12", b, a, 6, 20, TransitMode.BUS, depDelay = 9, arrDelay = 9)
        assertNull(journey.withLiveRides(listOf(answer(opposite))))
    }

    @Test
    fun accessLegDelaysStaySyncedWithFirstAndLastTransitRide() {
        val doorToDoor = Journey(
            id = "d2d",
            from = here,
            to = c,
            legs = listOf(
                leg("fm", "Lopen", here, a, 0, 6, TransitMode.WALK)
                    .copy(accessRole = nl.nanartravel.app.data.model.AccessRole.FIRST_MILE),
                leg("bus-1", "Bus 12", a, b, 6, 20, TransitMode.BUS),
                leg("lm", "Lopen", b, c, 20, 28, TransitMode.WALK)
                    .copy(accessRole = nl.nanartravel.app.data.model.AccessRole.LAST_MILE),
            ),
        )
        val delayedBus = leg("fresh", "12", a, b, 6, 20, TransitMode.BUS, depDelay = 5, arrDelay = 12)
        val live = doorToDoor.withLiveRides(listOf(answer(delayedBus)))!!
        assertEquals("Door departure shifts with first ride", t.plusMinutes(5), live.departure)
        assertEquals("Door arrival shifts with last ride", t.plusMinutes(40), live.arrival)
        assertEquals(5, live.legs.first().departureDelayMin)
        assertEquals(12, live.legs.last().arrivalDelayMin)
    }

    @Test
    fun liveRidesPropagatesCancellationAndMissedConnection() {
        val cancelledTrain = leg("ns", "IC", b, c, 25, 50, TransitMode.INTERCITY, train = "3559")
            .copy(cancelled = true, connectionMissed = true)
        val live = journey.withLiveRides(listOf(answer(cancelledTrain)))!!
        assertTrue(live.isCancelled)
        assertTrue(live.hasMissedConnection)
    }
}
