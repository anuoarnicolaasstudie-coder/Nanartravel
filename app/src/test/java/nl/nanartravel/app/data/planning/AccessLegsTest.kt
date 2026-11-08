package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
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
        assertEquals(train.plannedArrival.plusMinutes(5), journey.arrival)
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
}
