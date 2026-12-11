package nl.nanartravel.app.ui.journey

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.i18n.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyTimelineTest {
    private val t0 = LocalDateTime.of(2026, 11, 14, 6, 20)
    private val home = Station("home", "Stationsstraat, Sittard", "Stationsstraat", location = GeoPoint(50.998, 5.869), isAddress = true)
    private val work = Station("work", "Van Vollenhovenlaan 655", "Van Vollenhovenlaan", location = GeoPoint(52.104, 5.106), isAddress = true)
    private val sittard = Station("std", "Sittard", "Sittard", location = GeoPoint(51.001, 5.858))
    private val rmBus = Station("rm-bus", "Roermond, Station", "Roermond", isBusStop = true, location = GeoPoint(51.193, 5.993))
    private val rmRail = Station("rm-rail", "Roermond", "Roermond", location = GeoPoint(51.1935, 5.9942))
    private val utrecht = Station("ut", "Utrecht Centraal", "Utrecht CS", transferWalkMinutes = 5, location = GeoPoint(52.089, 5.110))
    private val eindhoven = Station("ehv", "Eindhoven Centraal", "Eindhoven CS", transferWalkMinutes = 4, location = GeoPoint(51.443, 5.480))

    private fun ride(
        id: String,
        from: Station,
        to: Station,
        depMin: Long,
        arrMin: Long,
        mode: TransitMode = TransitMode.INTERCITY,
        operator: Operator = Operator.NS,
        depDelay: Int = 0,
        arrDelay: Int = 0,
        depPlatform: String? = "2",
        plannedDepPlatform: String? = depPlatform,
        arrPlatform: String? = "5",
        plannedArrPlatform: String? = arrPlatform,
        missed: Boolean = false,
    ) = JourneyLeg(
        tripId = id,
        mode = mode,
        operator = operator,
        lineName = "${mode.code} 100",
        direction = to.name,
        from = from,
        to = to,
        plannedDeparture = t0.plusMinutes(depMin),
        plannedArrival = t0.plusMinutes(arrMin),
        departureDelayMin = depDelay,
        arrivalDelayMin = arrDelay,
        departurePlatform = depPlatform,
        plannedDeparturePlatform = plannedDepPlatform,
        arrivalPlatform = arrPlatform,
        plannedArrivalPlatform = plannedArrPlatform,
        connectionMissed = missed,
    )

    private fun walk(
        id: String,
        from: Station,
        to: Station,
        depMin: Long,
        arrMin: Long,
        meters: Int? = 250,
        role: AccessRole? = null,
        mode: TransitMode = TransitMode.WALK,
        accessMode: AccessMode = AccessMode.WALK,
    ) = JourneyLeg(
        tripId = id,
        mode = mode,
        operator = null,
        lineName = mode.labelNl,
        direction = to.shortName,
        from = from,
        to = to,
        plannedDeparture = t0.plusMinutes(depMin),
        plannedArrival = t0.plusMinutes(arrMin),
        distanceMeters = meters,
        accessRole = role,
        accessMode = accessMode,
    )

    private fun assertRailsContinuous(rows: List<TimelineRow>) {
        assertTrue(rows.isNotEmpty())
        assertEquals(RailStyle.NONE, rows.first().railAbove)
        assertEquals(RailStyle.NONE, rows.last().railBelow)
        rows.zipWithNext().forEach { (prev, next) ->
            assertEquals("Rail style continuity broken between $prev and $next", prev.railBelow, next.railAbove)
            assertEquals("Rail color continuity broken between $prev and $next", prev.railColorBelow, next.railColorAbove)
        }
    }

    @Test
    fun singleDirectRideProducesStopRideStop() {
        val leg = ride("r1", utrecht, eindhoven, depMin = 0, arrMin = 49, depPlatform = "15", arrPlatform = "5")
        val rows = timelineRowsOf(Journey("j1", utrecht, eindhoven, listOf(leg)))
        assertRailsContinuous(rows)
        assertEquals(3, rows.size)
        val start = rows[0] as TimelineRow.Stop
        val middle = rows[1] as TimelineRow.Ride
        val end = rows[2] as TimelineRow.Stop
        assertEquals(utrecht, start.station)
        assertTrue(start.isTransitStop)
        assertEquals("15", start.platform)
        assertEquals(RailStyle.SOLID, start.railBelow)
        assertEquals(Operator.NS.brandColor, start.railColorBelow)
        assertEquals(0, middle.legIndex)
        assertEquals(eindhoven, end.station)
        assertEquals("5", end.platform)
    }

    @Test
    fun sameStationTransferMergesIntoSingleStationTransferRow() {
        val leg1 = ride("r1", sittard, eindhoven, depMin = 0, arrMin = 50, arrPlatform = "5")
        val leg2 = ride("r2", eindhoven, utrecht, depMin = 55, arrMin = 104, depPlatform = "7", operator = Operator.UOV)
        val rows = timelineRowsOf(Journey("j2", sittard, utrecht, listOf(leg1, leg2)))
        assertRailsContinuous(rows)
        assertEquals(5, rows.size)
        val transfer = rows[2] as TimelineRow.StationTransfer
        assertEquals(eindhoven, transfer.station)
        assertEquals(leg1.actualArrival, transfer.actualArrival)
        assertEquals(leg2.actualDeparture, transfer.actualDeparture)
        assertEquals(5L, transfer.transfer.windowMinutes)
        assertEquals(4, transfer.transfer.walkMinutes)
        assertEquals("5", transfer.fromPlatform)
        assertEquals("7", transfer.toPlatform)
        assertEquals(Operator.NS.brandColor, transfer.railColorAbove)
        assertEquals(Operator.UOV.brandColor, transfer.railColorBelow)
        assertNull(transfer.replanStation)
    }

    @Test
    fun crossStopTransferProducesStopWalkStop() {
        val bus = ride("b1", sittard, rmBus, depMin = 5, arrMin = 37, mode = TransitMode.BUS, operator = Operator.ARRIVA, depPlatform = "A", arrPlatform = "B")
        val xferWalk = walk("w1", rmBus, rmRail, depMin = 37, arrMin = 39, meters = 140)
        val train = ride("t1", rmRail, utrecht, depMin = 40, arrMin = 121, depPlatform = "2", arrPlatform = "5")
        val rows = timelineRowsOf(Journey("j3", sittard, utrecht, listOf(bus, xferWalk, train)))
        assertRailsContinuous(rows)
        assertEquals(7, rows.size)
        val alight = rows[2] as TimelineRow.Stop
        val walkRow = rows[3] as TimelineRow.Walk
        val board = rows[4] as TimelineRow.Stop
        assertEquals(rmBus, alight.station)
        assertEquals(RailStyle.DOTTED, alight.railBelow)
        assertFalse(walkRow.showRouteOnMap)
        assertEquals(rmRail.location, walkRow.navigationTarget)
        assertEquals(2, walkRow.transfer?.walkMinutes)
        assertEquals(3L, walkRow.transfer?.windowMinutes)
        assertNull(walkRow.replanStation)
        assertEquals(rmRail, board.station)
        assertEquals("2", board.platform)
    }

    @Test
    fun doorToDoorIncludesFirstAndLastMileWithMapRoute() {
        val fm = walk("fm", home, sittard, depMin = 0, arrMin = 5, meters = 297, role = AccessRole.FIRST_MILE)
        val train = ride("t1", sittard, utrecht, depMin = 5, arrMin = 90)
        val lm = walk("lm", utrecht, work, depMin = 90, arrMin = 96, meters = 1100, role = AccessRole.LAST_MILE, mode = TransitMode.BIKE, accessMode = AccessMode.BIKE)
        val rows = timelineRowsOf(Journey("j4", home, work, listOf(fm, train, lm)))
        assertRailsContinuous(rows)
        assertEquals(7, rows.size)
        val origin = rows[0] as TimelineRow.Stop
        val firstWalk = rows[1] as TimelineRow.Walk
        val board = rows[2] as TimelineRow.Stop
        val lastWalk = rows[5] as TimelineRow.Walk
        val dest = rows[6] as TimelineRow.Stop
        assertFalse(origin.isTransitStop)
        assertEquals(RailStyle.DOTTED, origin.railBelow)
        assertTrue(firstWalk.showRouteOnMap)
        assertEquals(0, firstWalk.legIndex)
        assertEquals(297, firstWalk.distanceMeters)
        assertEquals(sittard.location, firstWalk.navigationTarget)
        assertNull(firstWalk.stationForFacilities)
        assertTrue(board.isTransitStop)
        assertEquals(RailStyle.DOTTED, board.railAbove)
        assertEquals(RailStyle.SOLID, board.railBelow)
        assertTrue(lastWalk.showRouteOnMap)
        assertEquals(utrecht, lastWalk.stationForFacilities)
        assertFalse(dest.isTransitStop)
    }

    @Test
    fun stationToStationHasNoWalkRows() {
        val leg1 = ride("r1", sittard, eindhoven, depMin = 0, arrMin = 50)
        val leg2 = ride("r2", eindhoven, utrecht, depMin = 54, arrMin = 104)
        val rows = timelineRowsOf(Journey("j5", sittard, utrecht, listOf(leg1, leg2)))
        assertRailsContinuous(rows)
        assertTrue(rows.none { it is TimelineRow.Walk })
    }

    @Test
    fun delayedStopPreservesPlannedAndActualTimes() {
        val leg = ride("r1", utrecht, eindhoven, depMin = 10, arrMin = 59, depDelay = 4, arrDelay = 6)
        val rows = timelineRowsOf(Journey("j6", utrecht, eindhoven, listOf(leg)))
        val start = rows.first() as TimelineRow.Stop
        val end = rows.last() as TimelineRow.Stop
        assertEquals(4, start.delayMin)
        assertEquals(t0.plusMinutes(10), start.plannedTime)
        assertEquals(t0.plusMinutes(14), start.actualTime)
        assertTrue(start.plannedTime != start.actualTime)
        assertEquals(6, end.delayMin)
        assertEquals(t0.plusMinutes(59), end.plannedTime)
        assertEquals(t0.plusMinutes(65), end.actualTime)
    }

    @Test
    fun changedPlatformPreservesActualAndPlannedOnStopAndTransfer() {
        val leg1 = ride(
            "r1", utrecht, eindhoven, depMin = 0, arrMin = 49,
            depPlatform = "18", plannedDepPlatform = "15",
            arrPlatform = "6", plannedArrPlatform = "5",
        )
        val leg2 = ride(
            "r2", eindhoven, sittard, depMin = 54, arrMin = 95,
            depPlatform = "8", plannedDepPlatform = "7",
        )
        val rows = timelineRowsOf(Journey("j7", utrecht, sittard, listOf(leg1, leg2)))
        val start = rows.first() as TimelineRow.Stop
        val transfer = rows[2] as TimelineRow.StationTransfer
        assertEquals("18", start.platform)
        assertEquals("15", start.plannedPlatform)
        assertEquals("6", transfer.fromPlatform)
        assertEquals("5", transfer.plannedFromPlatform)
        assertEquals("8", transfer.toPlatform)
        assertEquals("7", transfer.plannedToPlatform)
    }

    @Test
    fun missedConnectionSetsReplanStationOnBothStationTransferAndWalk() {
        val lateTrain = ride("r1", sittard, eindhoven, depMin = 0, arrMin = 50, arrDelay = 8)
        val missedNext = ride("r2", eindhoven, utrecht, depMin = 54, arrMin = 104)
        val transferRows = timelineRowsOf(Journey("j8a", sittard, utrecht, listOf(lateTrain, missedNext)))
        val transfer = transferRows[2] as TimelineRow.StationTransfer
        assertTrue(transfer.transfer.isMissed)
        assertEquals(eindhoven, transfer.replanStation)

        val bus = ride("b1", sittard, rmBus, depMin = 0, arrMin = 30, mode = TransitMode.BUS)
        val xferWalk = walk("w1", rmBus, rmRail, depMin = 30, arrMin = 32, meters = 140)
        val flaggedTrain = ride("t1", rmRail, utrecht, depMin = 35, arrMin = 110, missed = true)
        val walkRows = timelineRowsOf(Journey("j8b", sittard, utrecht, listOf(bus, xferWalk, flaggedTrain)))
        val walkRow = walkRows[3] as TimelineRow.Walk
        assertNotNull(walkRow.transfer)
        assertTrue(walkRow.transfer!!.isMissed)
        assertEquals(rmBus, walkRow.replanStation)
    }

    @Test
    fun earlyDepartureStopPreservesNegativeDelayAndActualTime() {
        val earlyBus = ride("b1", utrecht, eindhoven, depMin = 10, arrMin = 40, mode = TransitMode.BUS, operator = Operator.UOV, depDelay = -2, arrDelay = -2)
        val rows = timelineRowsOf(Journey("j-early", utrecht, eindhoven, listOf(earlyBus)))
        val start = rows.first() as TimelineRow.Stop
        val end = rows.last() as TimelineRow.Stop
        assertEquals(-2, start.delayMin)
        assertEquals(t0.plusMinutes(10), start.plannedTime)
        assertEquals(t0.plusMinutes(8), start.actualTime)
        assertEquals(-2, end.delayMin)
        assertEquals(t0.plusMinutes(38), end.actualTime)
    }

    @Test
    fun sameHubPlatformTransferMergesIntoStationTransfer() {
        val csC6 = Station("ov-c6", "Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true, location = GeoPoint(52.0890, 5.1095))
        val csC3 = Station("ov-c3", "Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true, location = GeoPoint(52.0892, 5.1098))
        val bus1 = ride("b1", sittard, csC6, depMin = 0, arrMin = 20, mode = TransitMode.BUS, operator = Operator.UOV, arrPlatform = "C6")
        val shortWalk = walk("w-hub", csC6, csC3, depMin = 20, arrMin = 21, meters = 32)
        val bus2 = ride("b2", csC3, work, depMin = 23, arrMin = 35, mode = TransitMode.BUS, operator = Operator.UOV, depPlatform = "C3")

        val rows = timelineRowsOf(Journey("j-hub", sittard, work, listOf(bus1, shortWalk, bus2)))
        assertRailsContinuous(rows)
        assertEquals(5, rows.size)
        val transfer = rows[2] as TimelineRow.StationTransfer
        assertEquals("C6", transfer.fromPlatform)
        assertEquals("C3", transfer.toPlatform)
        assertFalse(transfer.transfer.requiresInterStopWalk)
    }

    @Test
    fun journeyHeaderStatusKindRespectsUrgencyPriority() {
        val now = t0.minusMinutes(5)
        val onTime = Journey("on-time", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49)))
        assertEquals(JourneyHeaderStatusKind.ON_TIME, journeyHeaderStatusKind(onTime, now))

        val scheduled = Journey("sched", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49).copy(isRealTime = false)))
        assertEquals(JourneyHeaderStatusKind.SCHEDULED, journeyHeaderStatusKind(scheduled, now))

        val partial = Journey(
            "partial",
            sittard,
            eindhoven,
            listOf(
                ride("r1", sittard, utrecht, 0, 30).copy(isRealTime = true),
                ride("r2", utrecht, eindhoven, 35, 70).copy(isRealTime = false),
            ),
        )
        assertEquals(JourneyHeaderStatusKind.PARTIAL_REAL_TIME, journeyHeaderStatusKind(partial, now))

        val delayed = Journey("late", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, depDelay = 4, arrDelay = 4)))
        assertEquals(JourneyHeaderStatusKind.DELAYED, journeyHeaderStatusKind(delayed, now))

        val early = Journey("early", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, depDelay = -2, arrDelay = -2)))
        assertEquals(JourneyHeaderStatusKind.EARLY, journeyHeaderStatusKind(early, now))

        assertEquals(JourneyHeaderStatusKind.DEPARTED, journeyHeaderStatusKind(early, t0.plusMinutes(5)))

        val missed = Journey("missed", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, missed = true)))
        assertEquals(JourneyHeaderStatusKind.MISSED_CONNECTION, journeyHeaderStatusKind(missed, t0.plusMinutes(5)))

        val cancelled = Journey("cancel", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, missed = true).copy(cancelled = true)))
        assertEquals(JourneyHeaderStatusKind.CANCELLED, journeyHeaderStatusKind(cancelled, t0.plusMinutes(5)))
    }

    @Test
    fun planStripChipTextFormatsEarlyLateCancelledAndDeparted() {
        val now = t0.minusMinutes(5)
        val onTime = Journey("j1", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49)))
        assertEquals("06:20 → 07:09", planStripChipText(onTime, now, EnglishStrings))

        val early = Journey("j2", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, depDelay = -2, arrDelay = -2)))
        assertEquals("06:18 → 07:07 -2'", planStripChipText(early, now, EnglishStrings))

        val late = Journey("j3", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, depDelay = 4, arrDelay = 4)))
        assertEquals("06:24 → 07:13 +4'", planStripChipText(late, now, EnglishStrings))

        assertEquals("06:20 → 07:09 · ${EnglishStrings.departedLabel}", planStripChipText(onTime, t0.plusMinutes(5), EnglishStrings))

        val cancelled = Journey("j4", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49).copy(cancelled = true)))
        assertEquals("06:20 → 07:09 · ${EnglishStrings.cancelledLabel}", planStripChipText(cancelled, now, EnglishStrings))
    }

    @Test
    fun resolveDisplayedJourneyPrefersNewerBaseOverStaleRefreshedEntry() {
        val base1 = Journey("j1", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, depDelay = 0)))
        val refreshed1 = Journey("j1", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, depDelay = -2)))
        val base2 = Journey("j1", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, depDelay = 5)))
        val running = Journey("j1", utrecht, eindhoven, listOf(ride("r1", utrecht, eindhoven, 0, 49, depDelay = 7)))

        val entry = RefreshedJourneyEntry(refreshed = refreshed1, baseAtRefresh = base1)
        assertEquals(refreshed1, resolveDisplayedJourney(base1, running = null, refreshedEntry = entry))
        assertEquals(base2, resolveDisplayedJourney(base2, running = null, refreshedEntry = entry))
        assertEquals(running, resolveDisplayedJourney(base2, running = running, refreshedEntry = entry))
    }
}
