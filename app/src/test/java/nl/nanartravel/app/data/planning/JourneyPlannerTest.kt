package nl.nanartravel.app.data.planning

import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.TransitRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyPlannerTest {

    private val planner = JourneyPlanner(MockTransitRepository())
    private val time = LocalDateTime.of(2026, 11, 4, 9, 0)

    @Test
    fun aSearchBetweenStationsStartsAndEndsWithARide() {
        val journeys = planner.plan("ut", "ehv", time, TimeMode.DEPART)
        assertFalse(journeys.isEmpty())
        journeys.forEach { journey ->
            assertTrue(journey.legs.first().isTransit)
            assertTrue(journey.legs.last().isTransit)
            // The mock lets a search match departures up to one minute before the requested time.
            assertFalse(journey.plannedDeparture.isBefore(time.minusMinutes(1)))
        }
    }

    @Test
    fun arriveModeIsDoorToDoorToo() {
        val target = LocalDateTime.of(2026, 11, 4, 12, 0)
        val journeys = planner.plan("asdz", "ehv", target, TimeMode.ARRIVE)
        assertFalse(journeys.isEmpty())
        assertTrue(journeys.all { !it.arrival.isAfter(target) })
    }

    @Test
    fun addingAccessLegsTwiceChangesNothing() {
        val once = planner.plan("ut", "ehv", time, TimeMode.DEPART).first()
        assertSame(once, once.withAccessLegs())
    }

    /** Answers as if the search started at a GPS position, this many metres from the first stop. */
    private class FromGpsRepository(
        private val metersByMinute: (Int) -> Int,
        private val mock: MockTransitRepository = MockTransitRepository(),
    ) : TransitRepository by mock {
        private val gps = Station(
            id = Station.CURRENT_LOCATION_ID,
            name = "GPS",
            shortName = "GPS",
            isCurrentLocation = true,
        )

        override fun planJourneys(
            fromId: String,
            toId: String,
            time: LocalDateTime,
            mode: TimeMode,
            options: JourneyOptions,
        ): List<Journey> = mock.planJourneys(fromId, toId, time, mode, options).map { journey ->
            val first = journey.legs.first()
            val walk = first.copy(
                tripId = "walk-${first.tripId}",
                mode = TransitMode.WALK,
                operator = null,
                from = gps,
                to = first.from,
                plannedArrival = first.plannedDeparture,
                arrivalDelayMin = first.departureDelayMin,
                distanceMeters = metersByMinute(first.plannedDeparture.minute),
            )
            journey.copy(from = gps, legs = listOf(walk) + journey.legs)
        }

        override fun nextJourney(fromId: String, toId: String, now: LocalDateTime): Journey? = null
    }

    @Test
    fun stopsNearbyPrefersJourneysWithAShortWalk() {
        val repo = FromGpsRepository(metersByMinute = { minute -> if (minute < 30) 300 else 900 })
        val all = JourneyPlanner(repo).plan("ut", "ehv", time, TimeMode.DEPART)
        val near = JourneyPlanner(repo).plan("ut", "ehv", time, TimeMode.DEPART, JourneyOptions(stopsNearby = true))
        assertTrue(all.any { it.firstMile!!.distanceMeters!! > 500 } && near.isNotEmpty())
        assertTrue(near.all { it.firstMile!!.distanceMeters!! <= 500 })
    }

    @Test
    fun stopsNearbyStillShowsSomethingWhenEveryWalkIsLong() {
        val repo = FromGpsRepository(metersByMinute = { 900 })
        val near = JourneyPlanner(repo).plan("ut", "ehv", time, TimeMode.DEPART, JourneyOptions(stopsNearby = true))
        assertFalse(near.isEmpty())
    }

    @Test
    fun extraTransferTimeLeavesThatMarginAtEveryTransfer() {
        val options = JourneyOptions(extraTransferMinutes = 15)
        val journeys = planner.plan("usp", "ehv", time, TimeMode.DEPART, options)
        assertFalse(journeys.isEmpty())
        journeys.flatMap { journey ->
            journey.legs.filter { it.mode == TransitMode.WALK && it.accessRole == null }.map { walk ->
                val next = journey.transitLegs.first { it.from.id == walk.to.id }
                Duration.between(walk.actualArrival, next.actualDeparture).toMinutes()
            }
        }.forEach { margin -> assertTrue("margin was $margin", margin >= 15) }
    }

    /** Answers like the live NS API, which also returns trips from the wrong side of the requested time. */
    private class AroundTheTimeRepository(
        private val mock: MockTransitRepository = MockTransitRepository(),
    ) : TransitRepository by mock {
        override fun planJourneys(
            fromId: String,
            toId: String,
            time: LocalDateTime,
            mode: TimeMode,
            options: JourneyOptions,
        ): List<Journey> {
            // Far enough back to include trips that arrive before the requested time.
            val earlier = mock.planJourneys(fromId, toId, time.minusHours(2), TimeMode.DEPART, options)
            val later = mock.planJourneys(fromId, toId, time, TimeMode.DEPART, options)
            return (earlier + later).distinctBy { it.id }
        }

        override fun nextJourney(fromId: String, toId: String, now: LocalDateTime): Journey? =
            super<TransitRepository>.nextJourney(fromId, toId, now)
    }

    @Test
    fun tripsOnTheWrongSideOfTheRequestedTimeAreDropped() {
        val around = AroundTheTimeRepository()
        val departing = JourneyPlanner(around).plan("ut", "ehv", time, TimeMode.DEPART)
        assertFalse(departing.isEmpty())
        assertTrue(departing.all { !it.departure.isBefore(time.minusMinutes(1)) })

        val arriving = JourneyPlanner(around).plan("ut", "ehv", time, TimeMode.ARRIVE)
        assertFalse(arriving.isEmpty())
        assertTrue(arriving.all { !it.arrival.isAfter(time) })
    }

    @Test
    fun nextJourneySkipsTrainsThatHaveAlreadyLeft() {
        val next = AroundTheTimeRepository().nextJourney("ut", "ehv", time)!!
        assertFalse(next.departure.isBefore(time))
    }

    @Test
    fun laterAndEarlierPagesExtendTheListWithoutDuplicates() {
        val first = planner.plan("ut", "ehv", time, TimeMode.DEPART)
        val later = planner.later(first, "ut", "ehv", JourneyOptions.Default)
        val earlier = planner.earlier(first, "ut", "ehv", JourneyOptions.Default)
        assertFalse(later.isEmpty())
        assertFalse(earlier.isEmpty())
        assertTrue(later.all { !it.departure.isBefore(first.last().departure) })
        assertTrue(earlier.all { it.departure.isBefore(first.first().departure) })
        val all = earlier + first + later
        assertEquals(all.size, all.distinctBy { it.id }.size)
    }

    @Test
    fun earlierPageSitsRightBeforeTheListWithoutSkippingJourneys() {
        val first = planner.plan("ut", "ehv", time, TimeMode.DEPART)
        val earlier = planner.earlier(first, "ut", "ehv", JourneyOptions.Default)
        val lastEarlier = earlier.last().departure
        val skipped = planner.plan("ut", "ehv", lastEarlier, TimeMode.DEPART)
            .filter { it.departure.isAfter(lastEarlier) && it.departure.isBefore(first.first().departure) }
        assertTrue("skipped ${skipped.map { it.id }}", skipped.isEmpty())
    }

    @Test
    fun earlierCrossesTheNightWhenNoServiceRuns() {
        val morning = planner.plan("ut", "ehv", LocalDateTime.of(2026, 11, 4, 5, 30), TimeMode.DEPART)
        val earlier = planner.earlier(morning, "ut", "ehv", JourneyOptions.Default)
        assertFalse(earlier.isEmpty())
        assertTrue(earlier.all { it.departure.isBefore(morning.first().departure) })
    }

    /** A live source that knows the first search and is still loading every other one. */
    private class StillLoading(private val known: MockTransitRepository = MockTransitRepository()) :
        TransitRepository by known {
        val asked = mutableListOf<LocalDateTime>()

        override fun planJourneys(
            fromId: String,
            toId: String,
            time: LocalDateTime,
            mode: TimeMode,
            options: JourneyOptions,
        ): List<Journey> {
            asked += time
            return if (asked.size == 1) known.planJourneys(fromId, toId, time, mode, options) else emptyList()
        }

        override fun isLoadingJourneys(
            fromId: String,
            toId: String,
            time: LocalDateTime,
            mode: TimeMode,
            options: JourneyOptions,
        ): Boolean = true
    }

    @Test
    fun aPageThatIsStillLoadingIsAskedForOnceAndNotFiveTimes() {
        val source = StillLoading()
        val waiting = JourneyPlanner(source)
        val first = waiting.plan("ut", "ehv", time, TimeMode.DEPART)

        assertTrue(waiting.later(first, "ut", "ehv", JourneyOptions.Default).isEmpty())
        assertEquals("the first search and one for the next page", 2, source.asked.size)

        assertTrue(waiting.earlier(first, "ut", "ehv", JourneyOptions.Default).isEmpty())
        assertEquals(3, source.asked.size)
    }

    @Test
    fun laterUsesProgressiveStepsInsteadOfJumpingTwoHoursOnOverlap() {
        val requested = mutableListOf<LocalDateTime>()
        val overlappingRepo = object : TransitRepository by MockTransitRepository() {
            override fun planJourneys(
                fromId: String,
                toId: String,
                time: LocalDateTime,
                mode: TimeMode,
                options: JourneyOptions,
            ): List<Journey> {
                requested += time
                val mock = MockTransitRepository()
                // Simulate bucket overlap on the very first cursor, then real trips 20m later.
                return if (requested.size == 2) emptyList() else mock.planJourneys(fromId, toId, time, mode, options)
            }
        }
        val p = JourneyPlanner(overlappingRepo)
        val first = p.plan("ut", "ehv", time, TimeMode.DEPART)
        val later = p.later(first, "ut", "ehv", JourneyOptions.Default)
        assertFalse(later.isEmpty())
        assertTrue(requested.size >= 3)
        val stepMin = Duration.between(requested[1], requested[2]).toMinutes()
        assertEquals("First retry step should be 20 min, not 2 hours", 20L, stepMin)
    }

    @Test
    fun plannerNextSkipsBrokenAndCancelledJourneys() {
        val mock = MockTransitRepository()
        val sample = mock.planJourneys("ut", "ehv", time, TimeMode.DEPART).take(2)
        val cancelled = sample[0].copy(id = "canc", legs = sample[0].legs.map { it.copy(cancelled = true) })
        val valid = sample[1].copy(id = "ok")
        val repo = object : TransitRepository by mock {
            override fun planJourneys(
                fromId: String,
                toId: String,
                time: LocalDateTime,
                mode: TimeMode,
                options: JourneyOptions,
            ): List<Journey> = listOf(cancelled, valid)
        }
        val picked = JourneyPlanner(repo).next("ut", "ehv", time)
        assertEquals("ok", picked?.id)
    }

    @Test
    fun laterAndEarlierUseTrueChronologicalBoundsWithBrokenJourneySortedAtEnd() {
        val mock = MockTransitRepository()
        val sample = mock.planJourneys("ut", "ehv", time, TimeMode.DEPART).take(3)
        // Simulate prepared() output where an earlier broken journey is sorted after later viable journeys.
        val brokenEarlier = sample[0].copy(id = "broken-early", legs = sample[0].legs.map { it.copy(cancelled = true) })
        val current = listOf(sample[1], sample[2], brokenEarlier)
        val p = JourneyPlanner(mock)
        val later = p.later(current, "ut", "ehv", JourneyOptions.Default)
        assertFalse(later.isEmpty())
        assertTrue("later() must start after max departure (${sample[2].departure})", later.all { !it.departure.isBefore(sample[2].departure) })
        val earlier = p.earlier(current, "ut", "ehv", JourneyOptions.Default)
        assertFalse(earlier.isEmpty())
        assertTrue("earlier() must sit before min departure (${brokenEarlier.departure})", earlier.all { it.departure.isBefore(brokenEarlier.departure) })
    }

    @Test
    fun refreshedLivePropagatesCancellationFromOriginDepartureBoard() = kotlinx.coroutines.runBlocking {
        val mock = MockTransitRepository()
        val original = mock.planJourneys("ut", "ehv", time, TimeMode.DEPART).first()
        val ride = original.transitLegs.first()
        val cancelledBoard = listOf(
            nl.nanartravel.app.data.model.Departure(
                tripId = "dep-canc",
                station = ride.from,
                plannedTime = ride.plannedDeparture,
                delayMin = 0,
                mode = ride.mode,
                operator = ride.operator ?: nl.nanartravel.app.data.model.Operator.NS,
                badgeLabel = ride.mode.code,
                lineName = ride.lineName,
                destination = ride.direction,
                via = null,
                platform = ride.departurePlatform ?: "5",
                plannedPlatform = ride.plannedDeparturePlatform ?: "5",
                crowd = null,
                cancelled = true,
                trainNumber = ride.trainNumber,
            ),
        )
        val repo = object : TransitRepository by mock {
            override suspend fun fetchJourneys(
                fromId: String,
                toId: String,
                time: LocalDateTime,
                mode: TimeMode,
                options: JourneyOptions,
            ): List<Journey> = emptyList()

            override suspend fun fetchJourneysForRefresh(
                fromId: String,
                toId: String,
                time: LocalDateTime,
                mode: TimeMode,
                options: JourneyOptions,
            ): List<Journey> = emptyList()

            override suspend fun fetchDepartures(
                stationId: String,
                now: LocalDateTime,
                limit: Int,
            ): List<nl.nanartravel.app.data.model.Departure> = cancelledBoard
        }
        val live = JourneyPlanner(repo).refreshedLive(original, now = ride.plannedDeparture.minusMinutes(10))!!
        assertEquals(original.id, live.id)
        assertTrue("Mid-trip cancellation must propagate via origin departure board", live.isCancelled)
    }

    @Test
    fun nearNowDepartDropsEarlyDepartedBusAndFutureArriveDropsDepartedTrips() {
        val mock = MockTransitRepository()
        val ut = mock.station("ut")!!
        val ehv = mock.station("ehv")!!
        val now = LocalDateTime.of(2026, 11, 4, 17, 34)
        // Bus 29 planned 17:36 running -3m early -> left at 17:33 (< now 17:34).
        val earlyGone = Journey(
            id = "bus-29-gone",
            from = ut,
            to = ehv,
            legs = listOf(
                nl.nanartravel.app.data.model.JourneyLeg(
                    tripId = "b29", mode = TransitMode.BUS, operator = nl.nanartravel.app.data.model.Operator.UOV,
                    lineName = "Bus 29", direction = "Eindhoven", from = ut, to = ehv,
                    plannedDeparture = LocalDateTime.of(2026, 11, 4, 17, 36),
                    plannedArrival = LocalDateTime.of(2026, 11, 4, 17, 55),
                    departureDelayMin = -3, arrivalDelayMin = -3,
                ),
            ),
        )
        val upcoming = Journey(
            id = "bus-184-ok",
            from = ut,
            to = ehv,
            legs = listOf(
                nl.nanartravel.app.data.model.JourneyLeg(
                    tripId = "b184", mode = TransitMode.BUS, operator = nl.nanartravel.app.data.model.Operator.UOV,
                    lineName = "Bus 184", direction = "Eindhoven", from = ut, to = ehv,
                    plannedDeparture = LocalDateTime.of(2026, 11, 4, 17, 38),
                    plannedArrival = LocalDateTime.of(2026, 11, 4, 18, 0),
                ),
            ),
        )
        val repo = object : TransitRepository by mock {
            override fun planJourneys(
                fromId: String, toId: String, time: LocalDateTime, mode: TimeMode, options: JourneyOptions,
            ): List<Journey> = listOf(earlyGone, upcoming)
        }
        val p = JourneyPlanner(repo)
        val depart = p.plan("ut", "ehv", now, TimeMode.DEPART, now = now)
        assertEquals(listOf("bus-184-ok"), depart.map { it.id })

        val arrive = p.plan("ut", "ehv", LocalDateTime.of(2026, 11, 4, 18, 10), TimeMode.ARRIVE, now = now)
        assertEquals(listOf("bus-184-ok"), arrive.map { it.id })
    }

    @Test
    fun refreshedLiveUsesRefreshFetchAndMatchesEarlyAndCancelledRides() = kotlinx.coroutines.runBlocking {
        val mock = MockTransitRepository()
        val ut = mock.station("ut")!!
        val ehv = mock.station("ehv")!!
        val now = LocalDateTime.of(2026, 11, 4, 17, 34)
        val original = Journey(
            id = "saved-bus-29",
            from = ut,
            to = ehv,
            legs = listOf(
                nl.nanartravel.app.data.model.JourneyLeg(
                    tripId = "b29", mode = TransitMode.BUS, operator = nl.nanartravel.app.data.model.Operator.UOV,
                    lineName = "Bus 29", direction = "Eindhoven", from = ut, to = ehv,
                    plannedDeparture = LocalDateTime.of(2026, 11, 4, 17, 36),
                    plannedArrival = LocalDateTime.of(2026, 11, 4, 17, 55),
                ),
            ),
        )
        val earlyAndCancelled = original.copy(
            id = "fresh-b29",
            legs = original.legs.map { it.copy(departureDelayMin = -3, arrivalDelayMin = -3, cancelled = true) },
        )
        var refreshCalled = false
        val repo = object : TransitRepository by mock {
            override suspend fun fetchJourneysForRefresh(
                fromId: String, toId: String, time: LocalDateTime, mode: TimeMode, options: JourneyOptions,
            ): List<Journey> {
                refreshCalled = true
                return listOf(earlyAndCancelled)
            }
        }
        val live = JourneyPlanner(repo).refreshedLive(original, now = now)!!
        assertTrue(refreshCalled)
        assertEquals("saved-bus-29", live.id)
        assertEquals(-3, live.legs.single().departureDelayMin)
        assertTrue(live.isCancelled)
    }

    @Test
    fun findSameRidesAsRejectsWrongLineOrLegCountFallback() {
        val mock = MockTransitRepository()
        val ut = mock.station("ut")!!
        val ehv = mock.station("ehv")!!
        val dep = LocalDateTime.of(2026, 11, 4, 17, 36)
        val arr = LocalDateTime.of(2026, 11, 4, 17, 55)
        val bus29 = Journey(
            id = "j29", from = ut, to = ehv,
            legs = listOf(
                nl.nanartravel.app.data.model.JourneyLeg(
                    "b29", TransitMode.BUS, nl.nanartravel.app.data.model.Operator.UOV, "Bus 29", "Eindhoven", ut, ehv, dep, arr,
                ),
            ),
        )
        val bus184SameTimes = Journey(
            id = "j184", from = ut, to = ehv,
            legs = listOf(
                nl.nanartravel.app.data.model.JourneyLeg(
                    "b184", TransitMode.BUS, nl.nanartravel.app.data.model.Operator.UOV, "Bus 184", "Eindhoven", ut, ehv, dep, arr,
                ),
            ),
        )
        assertEquals(null, listOf(bus184SameTimes).findSameRidesAs(bus29))
    }

    @Test
    fun earlierPrefersLatestViableJourneysOverBrokenOnesSortedToEnd() {
        val mock = MockTransitRepository()
        val ut = mock.station("ut")!!
        val ehv = mock.station("ehv")!!
        fun trip(id: String, min: Long, cancelled: Boolean = false) = Journey(
            id = id, from = ut, to = ehv,
            legs = listOf(
                nl.nanartravel.app.data.model.JourneyLeg(
                    "l-$id", TransitMode.INTERCITY, nl.nanartravel.app.data.model.Operator.NS, "IC $id", "Eindhoven",
                    ut, ehv, time.plusMinutes(min), time.plusMinutes(min + 45), cancelled = cancelled,
                ),
            ),
        )
        val current = listOf(trip("cur", 60))
        val repo = object : TransitRepository by mock {
            override fun planJourneys(
                fromId: String, toId: String, time: LocalDateTime, mode: TimeMode, options: JourneyOptions,
            ): List<Journey> = listOf(
                trip("v1", 35),
                trip("v2", 40),
                trip("v3", 45),
                trip("v4", 50),
                trip("broken1", 42, cancelled = true),
                trip("broken2", 52, cancelled = true),
            )
        }
        val earlier = JourneyPlanner(repo).earlier(current, "ut", "ehv", JourneyOptions.Default)
        assertEquals(listOf("v1", "v2", "v3", "v4"), earlier.map { it.id })
    }

    @Test
    fun fetchNextReturnsFirstViableUpcomingJourney() = kotlinx.coroutines.runBlocking {
        val mock = MockTransitRepository()
        val sample = mock.planJourneys("ut", "ehv", time, TimeMode.DEPART).take(3)
        val cancelled = sample[0].copy(id = "canc", legs = sample[0].legs.map { it.copy(cancelled = true) })
        val valid = sample[1].copy(id = "ok")
        val repo = object : TransitRepository by mock {
            override suspend fun fetchJourneys(
                fromId: String, toId: String, time: LocalDateTime, mode: TimeMode, options: JourneyOptions,
            ): List<Journey> = listOf(cancelled, valid)
        }
        val picked = JourneyPlanner(repo).fetchNext("ut", "ehv", now = time)
        assertEquals("ok", picked?.id)
    }
}
