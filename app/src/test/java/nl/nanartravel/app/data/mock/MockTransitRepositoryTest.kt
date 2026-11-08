package nl.nanartravel.app.data.mock

import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MockTransitRepositoryTest {

    private val repo = MockTransitRepository()
    private val sampleTime = LocalDateTime.of(2026, 11, 4, 9, 0)

    @Test
    fun requiredStationsAndOperatorsArePresent() {
        val names = repo.stations.map { it.name }
        assertTrue(names.contains("Utrecht Centraal"))
        assertTrue(names.contains("Eindhoven Centraal"))
        assertTrue(names.contains("Sittard"))
        assertTrue(names.contains("Den Haag Centraal"))
        assertTrue(names.contains("Amsterdam Zuid"))

        val utDepartures = repo.departures("ut", sampleTime, limit = 25)
        val ehvDepartures = repo.departures("ehv", sampleTime, limit = 25)

        assertTrue(utDepartures.any { it.operator == Operator.NS && it.mode == TransitMode.INTERCITY })
        assertTrue(utDepartures.any { it.operator == Operator.NS && it.mode == TransitMode.SPRINTER })
        assertTrue(utDepartures.any { it.operator == Operator.UOV && it.mode == TransitMode.BUS })
        assertTrue(ehvDepartures.any { it.operator == Operator.HERMES && it.mode == TransitMode.BUS })
    }

    @Test
    fun utrechtToEindhovenReturnsDirectIntercityWithSpoor15To5() {
        val journeys = repo.planJourneys("ut", "ehv", sampleTime, TimeMode.DEPART)
        assertFalse(journeys.isEmpty())

        val direct = journeys.first { it.transfers == 0 }
        val leg = direct.transitLegs.single()
        assertEquals(Operator.NS, leg.operator)
        assertEquals(TransitMode.INTERCITY, leg.mode)
        assertEquals("15", leg.plannedDeparturePlatform)
        assertEquals("5", leg.plannedArrivalPlatform)
    }

    @Test
    fun eindhovenToSittardAndTransferRoutesIncludeWalkLeg() {
        val ehvToStd = repo.planJourneys("ehv", "std", sampleTime, TimeMode.DEPART)
        assertFalse(ehvToStd.isEmpty())

        // Bus + Train transfer: Utrecht Science Park (U-OV) -> Eindhoven Centraal (NS IC)
        val uspToEhv = repo.planJourneys("usp", "ehv", sampleTime, TimeMode.DEPART)
        assertFalse(uspToEhv.isEmpty())
        val transferJourney = uspToEhv.first()
        assertEquals(1, transferJourney.transfers)

        val walkLeg = transferJourney.legs.firstOrNull { it.mode == TransitMode.WALK }
        assertNotNull(walkLeg)
        val leg1 = transferJourney.transitLegs[0]
        val leg2 = transferJourney.transitLegs[1]
        val windowMin = Duration.between(leg1.actualArrival, leg2.actualDeparture).toMinutes()
        assertTrue(windowMin >= walkLeg!!.durationMin)
    }

    @Test
    fun arriveModeReturnsJourneysArrivingBeforeTargetTime() {
        val targetArrival = LocalDateTime.of(2026, 11, 4, 12, 0)
        val journeys = repo.planJourneys("asdz", "ehv", targetArrival, TimeMode.ARRIVE)
        assertFalse(journeys.isEmpty())
        assertTrue(journeys.all { !it.arrival.isAfter(targetArrival) })
    }
}
