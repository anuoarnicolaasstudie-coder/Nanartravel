package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun withLiveRidesPropagatesIsRealTimeFlag() {
        val scheduledOnly = journey.copy(
            legs = journey.legs.map { if (it.tripId == "bus-1") it.copy(isRealTime = false) else it },
        )
        val liveUpdate = leg("fresh", "12", a, b, 6, 20, TransitMode.BUS, depDelay = -2, arrDelay = -2)
            .copy(isRealTime = true)
        val updated = scheduledOnly.withLiveRides(listOf(answer(liveUpdate)))!!
        assertTrue(updated.legs[1].isRealTime)
        assertEquals(-2, updated.legs[1].departureDelayMin)

        val stillScheduled = scheduledOnly.withLiveRides(
            listOf(answer(liveUpdate.copy(isRealTime = false))),
        )!!
        assertFalse(stillScheduled.legs[1].isRealTime)
    }

    @Test
    fun withLiveDeparturesShiftsArrivalDelayAndPreservesDurationForEarlyAndLateBuses() {
        fun busDeparture(delayMin: Int, destination: String = b.name, isRealTime: Boolean = true) = Departure(
            tripId = "dep-$delayMin",
            station = a,
            plannedTime = t.plusMinutes(6),
            delayMin = delayMin,
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            badgeLabel = "12",
            lineName = "Bus 12",
            destination = destination,
            via = null,
            platform = "A",
            plannedPlatform = "A",
            crowd = null,
            isRealTime = isRealTime,
        )

        val scheduledJourney = journey.copy(
            legs = journey.legs.map { if (it.tripId == "bus-1") it.copy(isRealTime = false) else it },
        )
        val early = scheduledJourney.withLiveDepartures(listOf(busDeparture(delayMin = -3)))!!
        val earlyBus = early.legs[1]
        assertEquals(-3, earlyBus.departureDelayMin)
        assertEquals(-3, earlyBus.arrivalDelayMin)
        assertEquals(14L, earlyBus.durationMin)
        assertTrue(earlyBus.isRealTime)

        // +8 min delay shifts arrival from +20 to +28, missing the +25 train connection!
        val late = scheduledJourney.withLiveDepartures(listOf(busDeparture(delayMin = 8)))!!
        val lateBus = late.legs[1]
        assertEquals(8, lateBus.departureDelayMin)
        assertEquals(8, lateBus.arrivalDelayMin)
        assertEquals(14L, lateBus.durationMin)
        assertTrue("Arrival shift must propagate missed transfer detection", late.hasMissedConnection)
    }

    @Test
    fun withLiveDeparturesRejectsOppositeDirectionBusAtSameStopAndMinute() {
        val busLeg = leg("bus-28", "Bus 28", a, b, 6, 20, TransitMode.BUS)
            .copy(direction = "Utrecht, Science Park")
        val trip = Journey("bus28", a, b, listOf(busLeg))
        val oppositeDep = Departure(
            tripId = "dep-opp",
            station = a,
            plannedTime = t.plusMinutes(6),
            delayMin = 12,
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            badgeLabel = "28",
            lineName = "Bus 28",
            destination = "Utrecht, Kanaleneiland",
            via = null,
            platform = "B",
            plannedPlatform = "B",
            crowd = null,
        )
        assertNull("Opposite-direction bus must not cross-match", trip.withLiveDepartures(listOf(oppositeDep)))

        val sameDirDep = oppositeDep.copy(tripId = "dep-same", destination = "Science Park via Centrum", delayMin = -2)
        val matched = trip.withLiveDepartures(listOf(sameDirDep))!!
        assertEquals(-2, matched.legs.single().departureDelayMin)
    }

    @Test
    fun syncAccessLegDelaysReanchorsMotisWalkWithBakedEarlyDelayWithoutDoubleShifting() {
        val start = LocalDateTime.of(2026, 11, 11, 17, 0)
        // MOTIS bakes Bus 29's -3m early departure (17:36 -> 17:33) into WALK scheduled times (17:29..17:33, delay=0).
        val rawFirstWalk = JourneyLeg(
            tripId = "w1", mode = TransitMode.WALK, operator = null, lineName = "Lopen", direction = a.name,
            from = here, to = a,
            plannedDeparture = start.plusMinutes(29), plannedArrival = start.plusMinutes(33),
            departureDelayMin = 0, arrivalDelayMin = 0, accessRole = AccessRole.FIRST_MILE,
        )
        val earlyBus = JourneyLeg(
            tripId = "b29", mode = TransitMode.BUS, operator = Operator.UOV, lineName = "Bus 29", direction = b.name,
            from = a, to = b,
            plannedDeparture = start.plusMinutes(36), plannedArrival = start.plusMinutes(45),
            departureDelayMin = -3, arrivalDelayMin = -3,
        )
        val rawLastWalk = JourneyLeg(
            tripId = "w2", mode = TransitMode.WALK, operator = null, lineName = "Lopen", direction = c.name,
            from = b, to = c,
            plannedDeparture = start.plusMinutes(42), plannedArrival = start.plusMinutes(47),
            departureDelayMin = 0, arrivalDelayMin = 0, accessRole = AccessRole.LAST_MILE,
        )
        val synced = Journey("m29", here, c, listOf(rawFirstWalk, earlyBus, rawLastWalk)).syncAccessLegDelays()
        assertEquals("Actual departure stays 17:29 (no double shift)", start.plusMinutes(29), synced.departure)
        assertEquals("Planned departure re-anchors to 17:32", start.plusMinutes(32), synced.plannedDeparture)
        assertEquals(-3, synced.firstMile!!.departureDelayMin)
        assertEquals("Actual arrival stays 17:47 (no double shift)", start.plusMinutes(47), synced.arrival)
        assertEquals("Planned arrival re-anchors to 17:50", start.plusMinutes(50), synced.plannedArrival)
        assertEquals(-3, synced.lastMile!!.arrivalDelayMin)

        // Subsequent live update changing bus to +5m shifts the re-anchored walks cleanly.
        val lateBus = earlyBus.copy(departureDelayMin = 5, arrivalDelayMin = 5)
        val refreshed = synced.withLiveRides(listOf(answer(lateBus)))!!
        assertEquals(start.plusMinutes(37), refreshed.departure)
        assertEquals(start.plusMinutes(55), refreshed.arrival)
    }

    @Test
    fun syncAccessLegDelaysToleratesSmallBoardingAndAlightingBuffers() {
        val buffered = Journey(
            id = "buf",
            from = here,
            to = c,
            legs = listOf(
                leg("fm", "Lopen", here, a, 0, 5, TransitMode.WALK).copy(accessRole = AccessRole.FIRST_MILE),
                leg("bus-1", "Bus 12", a, b, 6, 20, TransitMode.BUS),
                leg("lm", "Lopen", b, c, 21, 27, TransitMode.WALK).copy(accessRole = AccessRole.LAST_MILE),
            ),
        )
        val shiftedBus = leg("fresh", "12", a, b, 6, 20, TransitMode.BUS, depDelay = -3, arrDelay = 4)
        val live = buffered.withLiveRides(listOf(answer(shiftedBus)))!!
        assertEquals(-3, live.firstMile!!.departureDelayMin)
        assertEquals(4, live.lastMile!!.arrivalDelayMin)
    }
}
