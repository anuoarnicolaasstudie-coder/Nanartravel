package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.FareDiscount
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.TravelClass
import nl.nanartravel.app.data.model.WalkingSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessLegsTest {

    private val transit = MockTransitRepository()
    private val time = LocalDateTime.of(2026, 11, 4, 9, 0)
    private val raw = transit.planJourneys("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
    private val train = raw.transitLegs.single()
    private val ehv = transit.station("ehv")!!
    private val gps = Station(
        id = Station.CURRENT_LOCATION_ID,
        name = "Current location • Van Vollenhovenlaan, Utrecht",
        shortName = "Van Vollenhovenlaan, Utrecht",
        location = GeoPoint(52.0831, 5.1489),
        isCurrentLocation = true,
    )
    private val address = Station(
        id = "de rondom 1",
        name = "de Rondom 1",
        shortName = "de Rondom 1",
        location = GeoPoint(51.4465, 5.4902),
        isAddress = true,
    )

    private fun walkAfterTrain(from: Station, to: Station, meters: Int) = JourneyLeg(
        tripId = "walk-end",
        mode = TransitMode.WALK,
        operator = null,
        lineName = "Lopen",
        direction = to.name,
        from = from,
        to = to,
        plannedDeparture = train.plannedArrival,
        plannedArrival = train.plannedArrival.plusMinutes(5),
        distanceMeters = meters,
    )

    @Test
    fun aJourneyBetweenTwoStationsGetsNoWalks() {
        val journey = raw.withAccessLegs(JourneyOptions(firstMile = AccessMode.BIKE, lastMile = AccessMode.BIKE))
        assertNull(journey.firstMile)
        assertNull(journey.lastMile)
        assertEquals(train.actualDeparture, journey.departure)
        assertEquals(train.actualArrival, journey.arrival)
    }

    @Test
    fun theWalkFromThePlatformIntoTheDestinationStationIsDropped() {
        val platform = Station("de-delfi-1", "Eindhoven Centraal", "Eindhoven Centraal", location = GeoPoint(51.4430, 5.4796))
        val journey = raw.copy(legs = raw.legs + walkAfterTrain(platform, ehv, 224)).withAccessLegs()
        assertNull(journey.lastMile)
        assertEquals(train.actualArrival, journey.arrival)
    }

    @Test
    fun aRealWalkToTheDestinationStationStays() {
        val elsewhere = Station("far", "Eindhoven, Fellenoord", "Fellenoord", location = GeoPoint(51.4500, 5.4600))
        val journey = raw.copy(legs = raw.legs + walkAfterTrain(elsewhere, ehv, 1100)).withAccessLegs()
        assertEquals(AccessRole.LAST_MILE, journey.lastMile?.accessRole)
        assertEquals(1100, journey.lastMile?.distanceMeters)
    }

    @Test
    fun anAddressKeepsTheWalkToIt() {
        val journey = raw.copy(to = address, legs = raw.legs + walkAfterTrain(ehv, address, 1094)).withAccessLegs()
        assertEquals(1094, journey.lastMile?.distanceMeters)
        assertEquals(train.actualArrival.plusMinutes(5), journey.arrival)
    }

    @Test
    fun aWalkFromThePlannerIsNotAddedASecondTime() {
        val walk = walkAfterTrain(gps, train.from, 700).copy(
            plannedDeparture = train.plannedDeparture.minusMinutes(9),
            plannedArrival = train.plannedDeparture,
        )
        val journey = raw.copy(from = gps, legs = listOf(walk) + raw.legs).withAccessLegs()
        assertEquals(2, journey.legs.size)
        assertEquals(AccessRole.FIRST_MILE, journey.legs.first().accessRole)
        assertEquals(9, journey.firstMile!!.durationMin)
    }

    @Test
    fun aMissingStretchFromTheGpsPositionIsWorkedOutAndFollowsTheMode() {
        val fromGps = raw.copy(from = gps)
        val walk = fromGps.withAccessLegs().firstMile!!
        val bike = fromGps.withAccessLegs(JourneyOptions(firstMile = AccessMode.BIKE)).firstMile!!
        val slow = fromGps.withAccessLegs(JourneyOptions(accessibleJourney = true)).firstMile!!
        assertEquals(TransitMode.BIKE, bike.mode)
        assertTrue(bike.durationMin < walk.durationMin)
        assertTrue(slow.durationMin > walk.durationMin)
        assertEquals(train.plannedDeparture, walk.plannedArrival)
    }

    @Test
    fun preparingTwiceKeepsTheChosenMode() {
        val cycling = raw.copy(from = gps).withAccessLegs(JourneyOptions(firstMile = AccessMode.BIKE))
        assertSame(cycling, cycling.withAccessLegs())
    }

    @Test
    fun aJourneyBetweenStationsHasAFareAndPreparingItAgainChangesNothing() {
        val once = raw.withAccessLegs()
        assertTrue(once.fareCents != null)
        assertSame(once, once.withAccessLegs())
    }

    @Test
    fun isSamePlaceAsRejectsSameShortNameInDifferentCities() {
        val utCs = Station(
            id = "nl-ut-cs",
            name = "Utrecht, Centraal Station",
            shortName = "Centraal Station",
            isBusStop = true,
            location = GeoPoint(52.0894, 5.1102),
        )
        val ehvCs = Station(
            id = "nl-ehv-cs",
            name = "Eindhoven, Centraal Station",
            shortName = "Centraal Station",
            isBusStop = true,
            location = GeoPoint(51.4437, 5.4810),
        )
        assertFalse("Same shortName 80 km apart must never match", utCs.isSamePlaceAs(ehvCs))
    }

    @Test
    fun withoutWalksInsideStopsKeepsStationToBusHubWalkButDropsShortInternalWalk() {
        val utTrain = Station("ut", "Utrecht Centraal", "Utrecht C", location = GeoPoint(52.0894, 5.1102))
        val csBusHub = Station("ut-jaarbeurs", "Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true, location = GeoPoint(52.0882, 5.1090))
        val hubWalk = walkAfterTrain(csBusHub, utTrain, 160)
        val kept = (raw.legs + hubWalk).withoutWalksInsideStops(raw.from, utTrain)
        assertEquals("160m walk between distinct station and bus hub stays visible", raw.legs.size + 1, kept.size)

        val nearbyPlatform = Station("ut-plat", "Spoor 5", "Spoor 5", location = GeoPoint(52.0896, 5.1104))
        val internalWalk = walkAfterTrain(nearbyPlatform, utTrain, 35)
        val dropped = (raw.legs + internalWalk).withoutWalksInsideStops(raw.from, utTrain)
        assertEquals("Short <=80m internal walk is dropped", raw.legs.size, dropped.size)
    }

    @Test
    fun withAccessLegsRecomputesEstimatedFareWhenClassOrDiscountChanges() {
        val firstDiscounted = raw.withAccessLegs(
            JourneyOptions(travelClass = TravelClass.FIRST, discount = FareDiscount.PCT_40),
        )
        val secondFull = firstDiscounted.withAccessLegs(
            JourneyOptions(travelClass = TravelClass.SECOND, discount = FareDiscount.NONE),
        )
        val directSecondFull = raw.withAccessLegs(
            JourneyOptions(travelClass = TravelClass.SECOND, discount = FareDiscount.NONE),
        )
        assertEquals(directSecondFull.fareCents, secondFull.fareCents)
        assertNotEquals(firstDiscounted.fareCents, secondFull.fareCents)
    }

    @Test
    fun withAccessLegsPreservesWalkShapeWhenWalkingSpeedChanges() {
        val streetShape = listOf(gps.location!!, GeoPoint(52.0850, 5.1300), train.from.location!!)
        val walk = walkAfterTrain(gps, train.from, 700).copy(
            plannedDeparture = train.plannedDeparture.minusMinutes(9),
            plannedArrival = train.plannedDeparture,
            shape = streetShape,
        )
        val slow = raw.copy(from = gps, legs = listOf(walk) + raw.legs)
            .withAccessLegs(JourneyOptions(walkingSpeed = WalkingSpeed.SLOW))
        assertEquals(streetShape, slow.firstMile?.shape)
        assertTrue("Slow walking should take longer than 9 min", slow.firstMile!!.durationMin > 9L)
    }

    @Test
    fun withAccessLegsReanchorsMotisWalkWithBakedEarlyDelay() {
        val earlyBus = train.copy(
            tripId = "bus-29",
            mode = TransitMode.BUS,
            plannedDeparture = time.plusMinutes(36),
            plannedArrival = time.plusMinutes(45),
            departureDelayMin = -3,
            arrivalDelayMin = -3,
        )
        // MOTIS baked the -3m shift into WALK scheduled times (09:29..09:33) with delay=0.
        val bakedWalk = walkAfterTrain(gps, earlyBus.from, 300).copy(
            plannedDeparture = time.plusMinutes(29),
            plannedArrival = time.plusMinutes(33),
            departureDelayMin = 0,
            arrivalDelayMin = 0,
        )
        val prepared = Journey("baked", gps, earlyBus.to, listOf(bakedWalk, earlyBus)).withAccessLegs()
        assertEquals(time.plusMinutes(29), prepared.departure)
        assertEquals(time.plusMinutes(32), prepared.plannedDeparture)
        assertEquals(-3, prepared.firstMile!!.departureDelayMin)
    }
}
