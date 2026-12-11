package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.routingOptions
import nl.nanartravel.app.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyOptimizationTest {

    private val ut = Station("ut", "Utrecht Centraal", "Utrecht C", location = GeoPoint(52.0894, 5.1102))
    private val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven C", location = GeoPoint(51.4430, 5.4796))
    private val ehvBus = Station("ehv_bus", "Eindhoven, Centraal Station", "Centraal Station", isBusStop = true, location = GeoPoint(51.4437, 5.4810))
    private val hermesRemise = Station("hermes", "Eindhoven, Hermes-remise", "Hermes-remise", isBusStop = true, location = GeoPoint(51.4445, 5.4835))
    private val tueWielen = Station("tue_wielen", "Eindhoven, TU/e ingang De Wielen", "TU/e De Wielen", isBusStop = true, location = GeoPoint(51.4460, 5.4882))
    private val deRondom = Station("de_rondom_1", "de Rondom 1, Eindhoven", "de Rondom 1", location = GeoPoint(51.4465601, 5.4901994), isAddress = true)
    private val airport = Station("ehv_air", "Luchthavenweg 25, Eindhoven", "Eindhoven Airport", location = GeoPoint(51.4501, 5.3745), isAddress = true)
    private val ht = Station("ht", "'s-Hertogenbosch", "Den Bosch", location = GeoPoint(51.6905, 5.2936))
    private val btl = Station("btl", "Boxtel", "Boxtel", location = GeoPoint(51.5844, 5.3189))

    private fun at(hour: Int, minute: Int) = LocalDateTime.of(2026, 11, 23, hour, minute)

    private fun leg(
        id: String,
        mode: TransitMode,
        from: Station,
        to: Station,
        dep: LocalDateTime,
        arr: LocalDateTime,
        operator: Operator? = if (mode == TransitMode.WALK) null else Operator.NS,
        lineName: String = mode.code,
        distanceMeters: Int? = null,
        shape: List<GeoPoint> = emptyList(),
    ) = JourneyLeg(
        tripId = id,
        mode = mode,
        operator = operator,
        lineName = lineName,
        direction = to.name,
        from = from,
        to = to,
        plannedDeparture = dep,
        plannedArrival = arr,
        distanceMeters = distanceMeters,
        shape = shape,
    )

    private class FixedRepo(
        private val journeys: List<Journey>,
        private val delegate: MockTransitRepository = MockTransitRepository(),
    ) : TransitRepository by delegate {
        override fun planJourneys(
            fromId: String,
            toId: String,
            time: LocalDateTime,
            mode: TimeMode,
            options: JourneyOptions,
        ): List<Journey> = journeys

        override fun nextJourney(fromId: String, toId: String, now: LocalDateTime): Journey? = journeys.firstOrNull()
    }

    private fun eindhovenWastefulBusJourney() = Journey(
        id = "ut-ehv-bus157",
        from = ut,
        to = deRondom,
        legs = listOf(
            leg("ic-3525", TransitMode.INTERCITY, ut, ehv, at(7, 54), at(8, 44), Operator.NS, "IC 3525"),
            leg("walk-xfer", TransitMode.WALK, ehv, ehvBus, at(8, 44), at(8, 48), distanceMeters = 180),
            leg("bus-157", TransitMode.BUS, ehvBus, hermesRemise, at(8, 48), at(8, 50), Operator.HERMES, "Bus 157"),
            leg("walk-last", TransitMode.WALK, hermesRemise, deRondom, at(8, 50), at(9, 5), distanceMeters = 1038),
        ),
        liveTrainFareCents = 1910,
    )

    @Test
    fun eindhovenWastefulShortBusAndLongWalkIsReplacedByDirectWalk() {
        val planner = JourneyPlanner(FixedRepo(listOf(eindhovenWastefulBusJourney())))
        val result = planner.plan("ut", "de_rondom_1", at(7, 50), TimeMode.DEPART)

        assertEquals(1, result.size)
        val journey = result.single()
        assertEquals(0, journey.transfers)
        assertEquals(listOf("IC 3525"), journey.transitLegs.map { it.lineName })
        assertEquals(AccessRole.LAST_MILE, journey.lastMile?.accessRole)
        assertEquals(ehv.id, journey.lastMile?.from?.id)
        assertEquals(deRondom.id, journey.lastMile?.to?.id)
        assertTrue("Direct walk should arrive before 09:05, was ${journey.arrival}", journey.arrival.isBefore(at(9, 5)))
        assertEquals(1910, journey.fareCents)
        assertFalse(journey.fareIsEstimate)
    }

    @Test
    fun wastefulFirstMileShortBusHopIsReplacedByDirectWalk() {
        val wastefulFirst = Journey(
            id = "de-rondom-ut-bus157",
            from = deRondom,
            to = ut,
            legs = listOf(
                leg("walk-first", TransitMode.WALK, deRondom, hermesRemise, at(8, 39), at(8, 54), distanceMeters = 1038),
                leg("bus-157", TransitMode.BUS, hermesRemise, ehvBus, at(8, 54), at(8, 56), Operator.HERMES, "Bus 157"),
                leg("walk-xfer", TransitMode.WALK, ehvBus, ehv, at(8, 56), at(9, 0), distanceMeters = 180),
                leg("ic-3526", TransitMode.INTERCITY, ehv, ut, at(9, 0), at(9, 50), Operator.NS, "IC 3526"),
            ),
        )
        val planner = JourneyPlanner(FixedRepo(listOf(wastefulFirst)))
        val journey = planner.plan("de_rondom_1", "ut", at(8, 35), TimeMode.DEPART).single()

        assertEquals(0, journey.transfers)
        assertEquals(listOf("IC 3526"), journey.transitLegs.map { it.lineName })
        assertEquals(AccessRole.FIRST_MILE, journey.firstMile?.accessRole)
        assertTrue("Direct walk should depart later than 08:39, was ${journey.departure}", journey.departure.isAfter(at(8, 39)))
        assertEquals(at(9, 50), journey.arrival)
    }

    @Test
    fun usefulBusHopToFarDestinationIsNotPruned() {
        val airportBus = Journey(
            id = "ut-airport",
            from = ut,
            to = airport,
            legs = listOf(
                leg("ic-3525", TransitMode.INTERCITY, ut, ehv, at(7, 54), at(8, 44), Operator.NS, "IC 3525"),
                leg("walk-xfer", TransitMode.WALK, ehv, ehvBus, at(8, 44), at(8, 48), distanceMeters = 180),
                leg("bus-401", TransitMode.BUS, ehvBus, airport, at(8, 50), at(9, 5), Operator.HERMES, "Bus 401"),
            ),
        )
        val journey = JourneyPlanner(FixedRepo(listOf(airportBus)))
            .plan("ut", "ehv_air", at(7, 50), TimeMode.DEPART).single()

        assertEquals(1, journey.transfers)
        assertEquals(listOf("IC 3525", "Bus 401"), journey.transitLegs.map { it.lineName })
    }

    @Test
    fun stopsNearbyDoesNotPruneShortBusHopIntoLongWalk() {
        val doorstepBus = Journey(
            id = "ut-tue-nearby",
            from = ut,
            to = deRondom,
            legs = listOf(
                leg("ic-3525", TransitMode.INTERCITY, ut, ehv, at(7, 54), at(8, 44), Operator.NS, "IC 3525"),
                leg("walk-xfer", TransitMode.WALK, ehv, ehvBus, at(8, 44), at(8, 48), distanceMeters = 180),
                leg("bus-321", TransitMode.BUS, ehvBus, tueWielen, at(8, 48), at(8, 52), Operator.HERMES, "Bus 321"),
                leg("walk-short", TransitMode.WALK, tueWielen, deRondom, at(8, 52), at(8, 56), distanceMeters = 211),
            ),
        )
        val journey = JourneyPlanner(FixedRepo(listOf(doorstepBus)))
            .plan("ut", "de_rondom_1", at(7, 50), TimeMode.DEPART, JourneyOptions(stopsNearby = true)).single()

        assertEquals(1, journey.transfers)
        assertEquals(211, journey.lastMile?.distanceMeters)
    }

    @Test
    fun deduplicationPrefersRealPlannerDirectWalkWithGeometryOverPrunedCopy() {
        val streetShape = listOf(ehv.location!!, GeoPoint(51.4450, 5.4850), deRondom.location!!)
        val realDirect = Journey(
            id = "ut-ehv-direct-walk",
            from = ut,
            to = deRondom,
            legs = listOf(
                leg("ic-3525", TransitMode.INTERCITY, ut, ehv, at(7, 54), at(8, 44), Operator.NS, "IC 3525"),
                leg("walk-real", TransitMode.WALK, ehv, deRondom, at(8, 44), at(9, 1), distanceMeters = 1153, shape = streetShape),
            ),
        )
        val planner = JourneyPlanner(FixedRepo(listOf(eindhovenWastefulBusJourney(), realDirect)))
        val result = planner.plan("ut", "de_rondom_1", at(7, 50), TimeMode.DEPART)

        assertEquals(1, result.size)
        assertEquals("ut-ehv-direct-walk", result.single().id)
        assertEquals(1153, result.single().lastMile?.distanceMeters)
        assertEquals(streetShape, result.single().lastMile?.shape)
    }

    private fun journeyWithTransfers(id: String, dep: LocalDateTime, arr: LocalDateTime, transfers: Int): Journey {
        val legs = when (transfers) {
            0 -> listOf(leg("$id-1", TransitMode.INTERCITY, ut, ehv, dep, arr, Operator.NS, "IC Direct"))
            1 -> {
                val mid = dep.plusMinutes(25)
                listOf(
                    leg("$id-1", TransitMode.INTERCITY, ut, ht, dep, mid, Operator.NS, "IC 1"),
                    leg("$id-2", TransitMode.SPRINTER, ht, ehv, mid.plusMinutes(5), arr, Operator.NS, "SPR 2"),
                )
            }
            else -> {
                val m1 = dep.plusMinutes(20)
                val m2 = dep.plusMinutes(38)
                listOf(
                    leg("$id-1", TransitMode.SPRINTER, ut, ht, dep, m1, Operator.NS, "SPR 1"),
                    leg("$id-2", TransitMode.SPRINTER, ht, btl, m1.plusMinutes(4), m2, Operator.NS, "SPR 2"),
                    leg("$id-3", TransitMode.BUS, btl, ehv, m2.plusMinutes(4), arr, Operator.HERMES, "Bus 3"),
                )
            }
        }
        return Journey(id = id, from = ut, to = ehv, legs = legs)
    }

    @Test
    fun fewestTransfersChoosesMinimumTransfersForSameArrivalTime() {
        val twoTransfers = journeyWithTransfers("t2", at(8, 0), at(9, 0), transfers = 2)
        val zeroTransfers = journeyWithTransfers("t0", at(8, 2), at(9, 0), transfers = 0)
        val oneTransfer = journeyWithTransfers("t1", at(8, 5), at(9, 0), transfers = 1)
        val planner = JourneyPlanner(FixedRepo(listOf(twoTransfers, zeroTransfers, oneTransfer)))

        val normal = planner.plan("ut", "ehv", at(8, 0), TimeMode.DEPART, JourneyOptions(fewestTransfers = false))
        assertEquals(listOf("t0", "t1"), normal.map { it.id })

        val minimal = planner.plan("ut", "ehv", at(8, 0), TimeMode.DEPART, JourneyOptions(fewestTransfers = true))
        assertEquals(listOf("t0"), minimal.map { it.id })
        assertEquals(0, minimal.single().transfers)
    }

    @Test
    fun fewestTransfersPrefersComparableArrivalAndKeepsMuchFasterOption() {
        val slot1Transfer = journeyWithTransfers("s1-t1", at(8, 0), at(9, 0), transfers = 1)
        val slot1Direct = journeyWithTransfers("s1-t0", at(8, 3), at(9, 4), transfers = 0)
        val slot2FastTransfer = journeyWithTransfers("s2-t1", at(8, 30), at(9, 30), transfers = 1)
        val slot2VerySlowDirect = journeyWithTransfers("s2-t0", at(8, 30), at(10, 15), transfers = 0)
        val planner = JourneyPlanner(FixedRepo(listOf(slot1Transfer, slot1Direct, slot2FastTransfer, slot2VerySlowDirect)))

        val result = planner.plan("ut", "ehv", at(8, 0), TimeMode.DEPART, JourneyOptions(fewestTransfers = true))
        assertEquals(listOf("s1-t0", "s2-t1", "s2-t0"), result.map { it.id })
    }

    @Test
    fun fewestTransfersWorksInArriveMode() {
        val twoTransfers = journeyWithTransfers("arr-t2", at(8, 5), at(9, 0), transfers = 2)
        val zeroTransfers = journeyWithTransfers("arr-t0", at(8, 2), at(9, 0), transfers = 0)
        val planner = JourneyPlanner(FixedRepo(listOf(twoTransfers, zeroTransfers)))

        val result = planner.plan("ut", "ehv", at(9, 0), TimeMode.ARRIVE, JourneyOptions(fewestTransfers = true))
        assertEquals(listOf("arr-t0"), result.map { it.id })
    }

    @Test
    fun shortestTravelTimeFiltersOutSlowerRouteBetweenFasterOnes() {
        val fast1 = journeyWithTransfers("fast-1", at(8, 0), at(9, 20), transfers = 0)
        val slow = journeyWithTransfers("slow-mid", at(8, 15), at(10, 0), transfers = 1)
        val fast2 = journeyWithTransfers("fast-2", at(8, 30), at(9, 50), transfers = 0)
        val planner = JourneyPlanner(FixedRepo(listOf(fast1, slow, fast2)))

        val result = planner.plan("ut", "ehv", at(8, 0), TimeMode.DEPART, JourneyOptions(shortestTravelTime = true))
        assertEquals(listOf("fast-1", "fast-2"), result.map { it.id })
    }

    @Test
    fun shortestTravelTimePreservesDelayedShortestRoutesButDropsSlowRoutes() {
        val fast = journeyWithTransfers("fast", at(8, 0), at(9, 20), transfers = 0)
        val delayedShortest = Journey(
            id = "delayed-short",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("d-1", TransitMode.INTERCITY, ut, ehv, at(8, 30), at(9, 50), Operator.NS, "IC Direct")
                    .copy(arrivalDelayMin = 18),
            ),
        )
        val delayedConnection = Journey(
            id = "delayed-conn",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("dc-1", TransitMode.INTERCITY, ut, ht, at(8, 40), at(9, 5), Operator.NS, "IC 1")
                    .copy(arrivalDelayMin = 15),
                leg("dc-2", TransitMode.SPRINTER, ht, ehv, at(9, 25), at(10, 15), Operator.NS, "SPR 2"),
            ),
        )
        val slowWithTinyDelay = Journey(
            id = "slow-delay",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("sd-1", TransitMode.SPRINTER, ut, ehv, at(8, 15), at(10, 0), Operator.NS, "SPR")
                    .copy(arrivalDelayMin = 3),
            ),
        )
        val planner = JourneyPlanner(FixedRepo(listOf(fast, slowWithTinyDelay, delayedShortest, delayedConnection)))

        val result = planner.plan("ut", "ehv", at(8, 0), TimeMode.DEPART, JourneyOptions(shortestTravelTime = true))
        assertEquals(listOf("fast", "delayed-short", "delayed-conn"), result.map { it.id })
    }

    @Test
    fun shortestTravelTimeAlwaysPreservesDisruptedRoutes() {
        val disruption = Disruption("d1", DisruptionType.DISRUPTION, "Utrecht - Eindhoven", "Storing", "UT-EHV", "1 uur")
        val fast = journeyWithTransfers("fast", at(8, 0), at(9, 20), transfers = 0)
        val disruptedSlow = journeyWithTransfers("disrupted-slow", at(8, 15), at(10, 0), transfers = 1)
            .copy(disruptions = listOf(disruption))
        val normalSlow = journeyWithTransfers("normal-slow", at(8, 20), at(10, 5), transfers = 1)
        val planner = JourneyPlanner(FixedRepo(listOf(fast, disruptedSlow, normalSlow)))

        val result = planner.plan("ut", "ehv", at(8, 0), TimeMode.DEPART, JourneyOptions(shortestTravelTime = true))
        assertEquals(listOf("fast", "disrupted-slow"), result.map { it.id })
    }

    private fun walkTrip(
        id: String,
        dep: LocalDateTime,
        arr: LocalDateTime,
        firstM: Int,
        transferM: Int,
        lastM: Int,
        transfers: Int = 1,
    ): Journey {
        val home = Station("home_ut", "Maliebaan 1, Utrecht", "Maliebaan 1", location = GeoPoint(52.0850, 5.1200), isAddress = true)
        val firstMin = (firstM / 70L).coerceAtLeast(1L)
        val lastMin = (lastM / 70L).coerceAtLeast(1L)
        val rideStart = dep.plusMinutes(firstMin)
        val rideEnd = arr.minusMinutes(lastMin)
        val transit = when (transfers) {
            0 -> listOf(leg("$id-ic", TransitMode.INTERCITY, ut, ehv, rideStart, rideEnd, Operator.NS, "IC"))
            1 -> {
                val mid = rideStart.plusMinutes(20)
                val xferMin = (transferM / 70L).coerceAtLeast(1L)
                listOf(
                    leg("$id-ic", TransitMode.INTERCITY, ut, ht, rideStart, mid, Operator.NS, "IC"),
                    leg("$id-xw", TransitMode.WALK, ht, ht, mid, mid.plusMinutes(xferMin), distanceMeters = transferM),
                    leg("$id-spr", TransitMode.SPRINTER, ht, ehv, mid.plusMinutes(xferMin), rideEnd, Operator.NS, "SPR"),
                )
            }
            else -> {
                val m1 = rideStart.plusMinutes(15)
                val m2 = m1.plusMinutes(15)
                val xferMin = (transferM / 70L).coerceAtLeast(1L)
                listOf(
                    leg("$id-1", TransitMode.SPRINTER, ut, ht, rideStart, m1, Operator.NS, "SPR 1"),
                    leg("$id-xw", TransitMode.WALK, ht, ht, m1, m1.plusMinutes(xferMin), distanceMeters = transferM),
                    leg("$id-2", TransitMode.SPRINTER, ht, btl, m1.plusMinutes(xferMin), m2, Operator.NS, "SPR 2"),
                    leg("$id-3", TransitMode.BUS, btl, ehv, m2.plusMinutes(2), rideEnd, Operator.HERMES, "Bus 3"),
                )
            }
        }
        val legs = listOf(leg("$id-fw", TransitMode.WALK, home, ut, dep, rideStart, distanceMeters = firstM)) +
            transit +
            leg("$id-lw", TransitMode.WALK, ehv, deRondom, rideEnd, arr, distanceMeters = lastM)
        return Journey(id = id, from = home, to = deRondom, legs = legs)
    }

    @Test
    fun leastWalkingPrefersLessTotalWalkingAcrossFirstTransferAndLastMile() {
        val heavyWalk = walkTrip("heavy-walk", at(8, 0), at(9, 0), firstM = 500, transferM = 400, lastM = 450)
        val lightWalk = walkTrip("light-walk", at(8, 0), at(9, 8), firstM = 150, transferM = 100, lastM = 150)
        val slot2FastHeavy = walkTrip("slot2-fast-heavy", at(8, 30), at(9, 10), firstM = 450, transferM = 0, lastM = 450, transfers = 0)
        val slot2SlowLight = walkTrip("slot2-light", at(8, 30), at(9, 40), firstM = 100, transferM = 0, lastM = 100, transfers = 0)
        val planner = JourneyPlanner(FixedRepo(listOf(heavyWalk, lightWalk, slot2FastHeavy, slot2SlowLight)))

        val result = planner.plan("home_ut", "de_rondom_1", at(8, 0), TimeMode.DEPART, JourneyOptions(leastWalking = true))
        assertEquals(listOf("light-walk", "slot2-light", "slot2-fast-heavy"), result.map { it.id })
    }

    @Test
    fun leastWalkingDoesNotPruneShortTransitHopIntoLongerWalk() {
        val doorstepBus = Journey(
            id = "ut-tue-least-walk",
            from = ut,
            to = deRondom,
            legs = listOf(
                leg("ic-3525", TransitMode.INTERCITY, ut, ehv, at(7, 54), at(8, 44), Operator.NS, "IC 3525"),
                leg("walk-xfer", TransitMode.WALK, ehv, ehvBus, at(8, 44), at(8, 48), distanceMeters = 180),
                leg("bus-321", TransitMode.BUS, ehvBus, tueWielen, at(8, 48), at(8, 52), Operator.HERMES, "Bus 321"),
                leg("walk-short", TransitMode.WALK, tueWielen, deRondom, at(8, 52), at(8, 56), distanceMeters = 211),
            ),
        )
        val journey = JourneyPlanner(FixedRepo(listOf(doorstepBus)))
            .plan("ut", "de_rondom_1", at(7, 50), TimeMode.DEPART, JourneyOptions(leastWalking = true)).single()

        assertEquals(1, journey.transfers)
        assertEquals(211, journey.lastMile?.distanceMeters)
        assertEquals(391, journey.totalWalkMeters())
    }

    @Test
    fun combinedShortestTravelTimeFewestTransfersAndLeastWalkingComposeCleanly() {
        val slow = walkTrip("slow", at(8, 0), at(9, 45), firstM = 75, transferM = 0, lastM = 75, transfers = 0)
        val fastHeavy0 = walkTrip("fast-heavy-0", at(8, 0), at(9, 20), firstM = 550, transferM = 0, lastM = 550, transfers = 0)
        val fastLight2 = walkTrip("fast-light-2", at(8, 2), at(9, 22), firstM = 100, transferM = 50, lastM = 100, transfers = 2)
        val fastLight1 = walkTrip("fast-light-1", at(8, 0), at(9, 22), firstM = 100, transferM = 50, lastM = 100, transfers = 1)
        val options = JourneyOptions(shortestTravelTime = true, fewestTransfers = true, leastWalking = true)
        val planner = JourneyPlanner(FixedRepo(listOf(slow, fastHeavy0, fastLight2, fastLight1)))

        val result = planner.plan("home_ut", "de_rondom_1", at(8, 0), TimeMode.DEPART, options)
        assertEquals(listOf("fast-light-1"), result.map { it.id })
    }

    @Test
    fun journeyOptionsChangedCountIncludesAllRoutingOptionsAndCopyIsLocalized() {
        assertEquals(0, JourneyOptions.Default.changedCount)
        assertEquals(1, JourneyOptions(fewestTransfers = true).changedCount)
        assertEquals(1, JourneyOptions(shortestTravelTime = true).changedCount)
        assertEquals(1, JourneyOptions(leastWalking = true).changedCount)
        assertEquals(
            5,
            JourneyOptions(
                fewestTransfers = true,
                shortestTravelTime = true,
                leastWalking = true,
                stopsNearby = true,
                extraTransferMinutes = 5,
            ).changedCount,
        )

        val nl = stringsFor(AppLanguage.NL).routingOptions
        val en = stringsFor(AppLanguage.EN).routingOptions
        listOf(
            nl.fewestTransfersTitle to en.fewestTransfersTitle,
            nl.fewestTransfersSubtitle to en.fewestTransfersSubtitle,
            nl.shortestTravelTimeTitle to en.shortestTravelTimeTitle,
            nl.shortestTravelTimeSubtitle to en.shortestTravelTimeSubtitle,
            nl.leastWalkingTitle to en.leastWalkingTitle,
            nl.leastWalkingSubtitle to en.leastWalkingSubtitle,
        ).forEach { (nlCopy, enCopy) ->
            assertTrue(nlCopy.isNotBlank())
            assertTrue(enCopy.isNotBlank())
            assertNotEquals(nlCopy, enCopy)
        }
    }

    @Test
    fun pruningNeverPushesValidJourneyOutsideRequestedTimeWindow() {
        val nearHome = Station("near_ut", "Vredenburg, Utrecht", "Vredenburg", location = GeoPoint(52.0928, 5.1205), isAddress = true)
        val stopA = Station("stop_a", "Halte Vredenburg", "Vredenburg", isBusStop = true, location = GeoPoint(52.0925, 5.1195))
        // Direct walk ~12 min (> head segment 10 min by +2 min <= 3 min tolerance), which would start at 07:58 (< 07:59).
        val departTrip = Journey(
            id = "dep-boundary",
            from = nearHome,
            to = ehv,
            legs = listOf(
                leg("w1", TransitMode.WALK, nearHome, stopA, at(8, 0), at(8, 2), distanceMeters = 100),
                leg("b1", TransitMode.BUS, stopA, ut, at(8, 3), at(8, 7), Operator.UOV, "Bus 28"),
                leg("w2", TransitMode.WALK, ut, ut, at(8, 7), at(8, 10), distanceMeters = 120),
                leg("ic1", TransitMode.INTERCITY, ut, ehv, at(8, 10), at(8, 58), Operator.NS, "IC 3525"),
            ),
        )
        val result = JourneyPlanner(FixedRepo(listOf(departTrip)))
            .plan(nearHome.id, ehv.id, at(8, 0), TimeMode.DEPART)
        assertEquals("Journey must not vanish due to boundary-crossing pruning", 1, result.size)
        assertFalse(result.single().departure.isBefore(at(7, 59)))
    }

    @Test
    fun severelyDisruptedRouteNeverDominatesCleanAlternativeAndBrokenRouteIsDeprioritized() {
        val severe = Disruption("d-sev", DisruptionType.DISRUPTION, "Utrecht - Eindhoven", "Seinstoring", "UT-EHV", "1 uur")
        val disruptedFaster = journeyWithTransfers("disrupted", at(8, 2), at(8, 55), transfers = 0)
            .copy(disruptions = listOf(severe))
        val cleanAlt = journeyWithTransfers("clean", at(8, 0), at(8, 55), transfers = 0)
        val broken = Journey(
            id = "broken",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("b-1", TransitMode.INTERCITY, ut, ht, at(8, 0), at(8, 25), Operator.NS, "IC 1").copy(arrivalDelayMin = 10),
                leg("b-2", TransitMode.SPRINTER, ht, ehv, at(8, 30), at(8, 50), Operator.NS, "SPR 2"),
            ),
        )
        val planner = JourneyPlanner(FixedRepo(listOf(broken, disruptedFaster, cleanAlt)))
        val result = planner.plan("ut", "ehv", at(8, 0), TimeMode.DEPART)
        assertTrue("Clean alternative must survive dominance by disrupted train", result.any { it.id == "clean" })
        assertFalse("Broken connection should be dropped when valid comparable alternative exists", result.any { it.id == "broken" })
    }

    @Test
    fun brokenOnlyResultsStillShowSoTravellerSeesWarning() {
        val broken = Journey(
            id = "only-broken",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("b-1", TransitMode.INTERCITY, ut, ht, at(8, 0), at(8, 25), Operator.NS, "IC 1").copy(arrivalDelayMin = 12),
                leg("b-2", TransitMode.SPRINTER, ht, ehv, at(8, 30), at(8, 55), Operator.NS, "SPR 2"),
            ),
        )
        val result = JourneyPlanner(FixedRepo(listOf(broken))).plan("ut", "ehv", at(8, 0), TimeMode.DEPART)
        assertEquals(listOf("only-broken"), result.map { it.id })
        assertTrue(result.single().hasMissedConnection)
    }

    @Test
    fun longWalkRouteDoesNotStrictlyDominateShortWalkRoute() {
        val shortWalk = walkTrip("short-walk", at(8, 0), at(9, 0), firstM = 100, transferM = 0, lastM = 100, transfers = 0)
        val longWalk = walkTrip("long-walk", at(8, 2), at(9, 0), firstM = 700, transferM = 0, lastM = 700, transfers = 0)
        val result = JourneyPlanner(FixedRepo(listOf(shortWalk, longWalk)))
            .plan("home_ut", "de_rondom_1", at(8, 0), TimeMode.DEPART)
        assertEquals(listOf("short-walk", "long-walk"), result.map { it.id })
    }

    @Test
    fun tightTransferDoesNotDominateSaferTransferToSameFinalArrival() {
        val tramStop = Station("cs_plein", "Utrecht, CS Jaarbeursplein", "CS Jaarbeursplein", isBusStop = true, location = GeoPoint(52.0890, 5.1078))
        val busHub = Station("cs_zijde", "Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true, location = GeoPoint(52.0882, 5.1100))
        val dest = Station("ibb", "Utrecht, Ina Boudier-Bakkerlaan", "IBB", isBusStop = true, location = GeoPoint(52.0835, 5.1345))
        // Tram 20 -> 350m walk (5 min) -> Bus 341 with 6 min window -> tight 1-min slack!
        val tightTramToBus = Journey(
            id = "tram20-bus341",
            from = ut,
            to = dest,
            legs = listOf(
                leg("tram-20", TransitMode.TRAM, ut, tramStop, at(17, 39), at(17, 45), Operator.UOV, "Tram 20"),
                leg("walk-tight", TransitMode.WALK, tramStop, busHub, at(17, 45), at(17, 50), distanceMeters = 350),
                leg("bus-341-a", TransitMode.BUS, busHub, dest, at(17, 51), at(17, 56), Operator.UOV, "Bus 341"),
            ),
        )
        // Bus 184 -> same-hub platform hop C6->C3 (30m = 1 min) -> Bus 341 with 6 min window -> comfortable 5-min slack!
        val saferBusToBus = Journey(
            id = "bus184-bus341",
            from = ut,
            to = dest,
            legs = listOf(
                leg("bus-184", TransitMode.BUS, ut, busHub, at(17, 38), at(17, 45), Operator.UOV, "Bus 184"),
                leg("walk-hub", TransitMode.WALK, busHub, busHub, at(17, 45), at(17, 46), distanceMeters = 30),
                leg("bus-341-b", TransitMode.BUS, busHub, dest, at(17, 51), at(17, 56), Operator.UOV, "Bus 341"),
            ),
        )
        assertEquals(1, tightTramToBus.minTransferSlackMin)
        assertEquals(5, saferBusToBus.minTransferSlackMin)
        val result = JourneyPlanner(FixedRepo(listOf(tightTramToBus, saferBusToBus)))
            .plan(ut.id, dest.id, at(17, 34), TimeMode.DEPART)
        assertTrue("Safer Bus 184 -> 341 transfer must not be killed by tight Tram 20 -> 341", result.any { it.id == "bus184-bus341" })
        assertTrue(result.any { it.id == "tram20-bus341" })
    }

    @Test
    fun delayedDepartureDoesNotDominateOnTimeAlternative() {
        val delayed = Journey(
            id = "delayed-bus",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("d-bus", TransitMode.BUS, ut, ehv, at(17, 30), at(17, 55), Operator.UOV, "Bus 29")
                    .copy(departureDelayMin = 5, arrivalDelayMin = 5),
            ),
        )
        val onTime = Journey(
            id = "ontime-bus",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("o-bus", TransitMode.BUS, ut, ehv, at(17, 34), at(18, 0), Operator.UOV, "Bus 184"),
            ),
        )
        val result = JourneyPlanner(FixedRepo(listOf(delayed, onTime)))
            .plan("ut", "ehv", at(17, 34), TimeMode.DEPART)
        assertTrue("Delayed ride must not strictly dominate on-time alternative", result.any { it.id == "ontime-bus" })
    }

    @Test
    fun scheduledOnlyRouteDoesNotDominateLiveRealTimeRoute() {
        val scheduled = Journey(
            id = "sched-only",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("s-1", TransitMode.BUS, ut, ehv, at(17, 36), at(18, 0), Operator.UOV, "Bus 28")
                    .copy(isRealTime = false),
            ),
        )
        val live = Journey(
            id = "live-rt",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("l-1", TransitMode.BUS, ut, ehv, at(17, 35), at(18, 0), Operator.UOV, "Bus 184")
                    .copy(isRealTime = true),
            ),
        )
        val result = JourneyPlanner(FixedRepo(listOf(scheduled, live)))
            .plan("ut", "ehv", at(17, 34), TimeMode.DEPART)
        assertTrue("Live realtime route must survive dominance by scheduled-only route", result.any { it.id == "live-rt" })
    }

    @Test
    fun distinctBusLinesAtSameStopAndMinuteAreNotDeduplicated() {
        val bus28 = Journey(
            id = "bus-28",
            from = ehvBus,
            to = tueWielen,
            legs = listOf(leg("b28", TransitMode.BUS, ehvBus, tueWielen, at(8, 0), at(8, 10), Operator.HERMES, "Bus 28")),
        )
        val bus184 = Journey(
            id = "bus-184",
            from = ehvBus,
            to = tueWielen,
            legs = listOf(leg("b184", TransitMode.BUS, ehvBus, tueWielen, at(8, 0), at(8, 10), Operator.HERMES, "Bus 184")),
        )
        val result = JourneyPlanner(FixedRepo(listOf(bus28, bus184)))
            .plan(ehvBus.id, tueWielen.id, at(8, 0), TimeMode.DEPART)
        assertEquals(setOf("bus-28", "bus-184"), result.map { it.id }.toSet())
    }

    @Test
    fun shortestTravelTimeDropsEquallyShiftedSlowRoute() {
        val fast = journeyWithTransfers("fast", at(8, 0), at(9, 20), transfers = 0)
        // Planned 105 min (25 min slower than fast), shifted +15m at BOTH departure and arrival -> net delay overhead 0!
        val equallyShiftedSlow = Journey(
            id = "shifted-slow",
            from = ut,
            to = ehv,
            legs = listOf(
                leg("ss-1", TransitMode.SPRINTER, ut, ehv, at(8, 15), at(10, 0), Operator.NS, "SPR")
                    .copy(departureDelayMin = 15, arrivalDelayMin = 15),
            ),
        )
        val result = JourneyPlanner(FixedRepo(listOf(fast, equallyShiftedSlow)))
            .plan("ut", "ehv", at(8, 0), TimeMode.DEPART, JourneyOptions(shortestTravelTime = true))
        assertEquals(listOf("fast"), result.map { it.id })
    }
}
