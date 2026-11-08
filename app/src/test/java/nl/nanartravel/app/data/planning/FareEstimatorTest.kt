package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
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
}
