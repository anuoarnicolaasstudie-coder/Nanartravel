package nl.nanartravel.app.alerts

import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissedRidesTest {
    private val f = TripFixture
    private val atStop = f.between(f.stop, f.end, 0.0)

    @Test
    fun nothingIsMissedBeforeTheRideLeaves() {
        assertNull(MissedRides.check(f.journey, f.t.plusMinutes(11), f.home.location!!))
        // Within the grace after departure: the bus may be a little late.
        assertNull(MissedRides.check(f.journey, f.t.plusMinutes(12).plusSeconds(30), atStop))
    }

    @Test
    fun stillAtTheStopWhileTheBusHasGoneIsLeftBehind() {
        val miss = MissedRides.check(f.journey, f.t.plusMinutes(16), atStop)
        assertEquals("12", miss?.leg?.tripId)
        assertEquals(MissKind.LEFT_BEHIND, miss?.kind)
    }

    @Test
    fun onTheBusIsNotMissed() {
        assertNull(MissedRides.check(f.journey, f.t.plusMinutes(16), f.between(f.stop, f.end, 0.2)))
    }

    @Test
    fun farFromTheLineIsOffRoute() {
        val elsewhere = GeoPoint(52.05, 5.05)
        assertEquals(MissKind.OFF_ROUTE, MissedRides.check(f.journey, f.t.plusMinutes(16), elsewhere)?.kind)
    }

    @Test
    fun stillOnALateFirstRideLosesTheConnection() {
        val far = f.end.copy(id = "far", location = GeoPoint(52.3, 5.09))
        val journey = f.journey.copy(
            legs = listOf(
                f.leg("IC", f.home, f.stop, 0, 10, TransitMode.INTERCITY),
                f.leg("bus", f.stop, far, 14, 40, TransitMode.BUS),
            ),
        )
        // Halfway along the train's line when the bus leaves.
        val miss = MissedRides.check(journey, f.t.plusMinutes(16), f.between(f.home, f.stop, 0.5))
        assertEquals(MissKind.ON_PREVIOUS_RIDE, miss?.kind)
    }

    @Test
    fun longAfterDepartureNobodyIsLeftBehind() {
        assertNull(MissedRides.check(f.journey, f.t.plusMinutes(31), atStop))
    }

    @Test
    fun aFalseAlarmIsUndoneOnceTheTravellerIsAboard() {
        val bus = f.journey.transitLegs.first()
        assertFalse(MissedRides.isAboard(bus, atStop))
        assertTrue(MissedRides.isAboard(bus, f.between(f.stop, f.end, 0.3)))
    }
}
