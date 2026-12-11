package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.util.formatEuro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FareEstimatorTest {

    private val transit = MockTransitRepository()
    private val planner = JourneyPlanner(transit)
    private val time = LocalDateTime.of(2026, 11, 4, 9, 0)

    @Test
    fun railFareGrowsButGetsCheaperPerKilometre() {
        val near = FareEstimator.railFareCents(20.0)
        val middle = FareEstimator.railFareCents(100.0)
        val far = FareEstimator.railFareCents(200.0)
        assertTrue(near < middle && middle < far)
        assertTrue((far - middle) < (middle - near))
    }

    @Test
    fun longRailJourneyIsInARealisticRange() {
        val direct = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        assertTrue(direct.fareIsEstimate)
        val fare = direct.fareCents!!
        assertTrue("fare was $fare", fare in 1200..2500)
        assertEquals("Rounded to 10 cents", 0, fare % 10)
    }

    @Test
    fun shortBusRideIsCheaperThanLongTrain() {
        val bus = planner.plan("ut", "usp", time, TimeMode.DEPART).first()
        val train = planner.plan("ut", "ehv", time, TimeMode.DEPART).first()
        assertTrue(bus.fareCents!! in 100..600)
        assertTrue(bus.fareCents!! < train.fareCents!!)
    }

    @Test
    fun ovFietsAddsTheRental() {
        val gps = Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", location = GeoPoint(52.08, 5.15), isCurrentLocation = true)
        val raw = transit.planJourneys("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }.copy(from = gps)
        val walking = raw.withAccessLegs()
        val cycling = raw.withAccessLegs(JourneyOptions(firstMile = AccessMode.OV_FIETS))
        // The rental is 485 cents, and the total is rounded to 10 cents after adding it.
        val difference = cycling.fareCents!! - walking.fareCents!!
        assertTrue("difference was $difference", difference in 480..490)
    }

    @Test
    fun anOvFietsThatIsNotPartOfTheJourneyCostsNothing() {
        val plain = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        val options = JourneyOptions(firstMile = AccessMode.OV_FIETS)
        val chosen = planner.plan("ut", "ehv", time, TimeMode.DEPART, options).first { it.id == plain.id }
        assertEquals(plain.fareCents, chosen.fareCents)
    }

    @Test
    fun aFareFromTheApiIsKeptAndNotMarkedAsAnEstimate() {
        val raw = transit.planJourneys("ut", "ehv", time, TimeMode.DEPART).first()
        val live = raw.copy(fareCents = 1730, fareIsEstimate = false).withAccessLegs()
        assertEquals(1730, live.fareCents)
        assertFalse(live.fareIsEstimate)
    }

    @Test
    fun formatsEurosTheDutchWay() {
        assertEquals("€ 12,40", formatEuro(1240))
        assertEquals("€ 9,05", formatEuro(905))
        assertEquals("€ 0,50", formatEuro(50))
    }

    @Test
    fun travelClassAndDiscountScaleRailFareEstimate() {
        val second = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        val first = planner.plan("ut", "ehv", time, TimeMode.DEPART, JourneyOptions(travelClass = nl.nanartravel.app.data.model.TravelClass.FIRST)).first { it.id == second.id }
        val discounted = planner.plan("ut", "ehv", time, TimeMode.DEPART, JourneyOptions(discount = nl.nanartravel.app.data.model.FareDiscount.PCT_40)).first { it.id == second.id }
        assertTrue(first.fareCents!! > second.fareCents!!)
        assertTrue(discounted.fareCents!! < second.fareCents!!)
    }

    @Test
    fun continuousBtmTransferWithin35MinChargesBaseFeeOnce() {
        val s1 = Station("s1", "Kanaleneiland", "Kanaleneiland", isBusStop = true, location = GeoPoint(52.0750, 5.0950))
        val s2 = Station("s2", "CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true, location = GeoPoint(52.0894, 5.1102))
        val s3 = Station("s3", "Ina Boudier-Bakkerlaan", "IBB", isBusStop = true, location = GeoPoint(52.0835, 5.1345))
        val tram = JourneyLeg(
            tripId = "tram-20", mode = TransitMode.TRAM, operator = Operator.UOV,
            lineName = "Tram 20", direction = "CS", from = s1, to = s2,
            plannedDeparture = time, plannedArrival = time.plusMinutes(6),
        )
        val busShortTransfer = JourneyLeg(
            tripId = "bus-341", mode = TransitMode.BUS, operator = Operator.UOV,
            lineName = "Bus 341", direction = "IBB", from = s2, to = s3,
            plannedDeparture = time.plusMinutes(12), plannedArrival = time.plusMinutes(17),
        )
        val singleTram = FareEstimator.transitFareCents(Journey("t", s1, s2, listOf(tram)))
        val singleBus = FareEstimator.transitFareCents(Journey("b", s2, s3, listOf(busShortTransfer)))
        val combined = FareEstimator.transitFareCents(Journey("tb", s1, s3, listOf(tram, busShortTransfer)))
        assertEquals(
            "Transfer within 35 min must waive second 108c BTM base fee",
            singleTram + singleBus - 108,
            combined,
        )

        val busLongTransfer = busShortTransfer.copy(
            plannedDeparture = time.plusMinutes(50),
            plannedArrival = time.plusMinutes(55),
        )
        val separated = FareEstimator.transitFareCents(Journey("tb-long", s1, s3, listOf(tram, busLongTransfer)))
        assertEquals(
            "Transfer over 35 min must charge BTM base fee again",
            singleTram + singleBus,
            separated,
        )
    }

    @Test
    fun railBetweenTwoBusesBreaksContinuousBtmChain() {
        val s1 = Station("b1", "Stop 1", "Stop 1", isBusStop = true, location = GeoPoint(52.0800, 5.1000))
        val ut = Station("ut", "Utrecht Centraal", "Utrecht", location = GeoPoint(52.0894, 5.1102))
        val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven", location = GeoPoint(51.4430, 5.4796))
        val s2 = Station("b2", "Stop 2", "Stop 2", isBusStop = true, location = GeoPoint(51.4500, 5.4900))
        val bus1 = JourneyLeg("b1", TransitMode.BUS, Operator.UOV, "Bus 1", "Utrecht", s1, ut, time, time.plusMinutes(5))
        val rail = JourneyLeg("ic", TransitMode.INTERCITY, Operator.NS, "IC", "Eindhoven", ut, ehv, time.plusMinutes(10), time.plusMinutes(30))
        val bus2 = JourneyLeg("b2", TransitMode.BUS, Operator.HERMES, "Bus 2", "Stop 2", ehv, s2, time.plusMinutes(35), time.plusMinutes(40))
        val bus1Cents = FareEstimator.transitFareCents(Journey("j1", s1, ut, listOf(bus1)))
        val railCents = FareEstimator.transitFareCents(Journey("j2", ut, ehv, listOf(rail)))
        val bus2Cents = FareEstimator.transitFareCents(Journey("j3", ehv, s2, listOf(bus2)))
        val full = FareEstimator.transitFareCents(Journey("all", s1, s2, listOf(bus1, rail, bus2)))
        assertEquals(bus1Cents + railCents + bus2Cents, full)
    }
}
