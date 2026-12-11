package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The fixture walks from minute 0 to 10 and rides bus 12 from minute 12 to 32. */
class TripScheduleTest {
    private val f = TripFixture

    private fun need(minute: Long, screenOn: Boolean, settled: Set<String> = emptySet()): TrackingNeed {
        val now = f.t.plusMinutes(minute)
        return TripSchedule.need(f.journey, TripProgress.stepAt(f.journey, now), now, screenOn, settled)
    }

    @Test
    fun gpsOnlyRunsWhileWalkingWithTheScreenOn() {
        assertEquals(TrackingNeed.WALK, need(1, screenOn = true))
        assertEquals(TrackingNeed.NONE, need(1, screenOn = false))
        // Started ten minutes early: nobody is walking yet.
        assertEquals(TrackingNeed.NONE, need(-10, screenOn = true))
    }

    @Test
    fun aRideIsCheckedForAFewMinutesAfterItLeavesAlsoWithTheScreenOff() {
        assertEquals(TrackingNeed.NONE, need(13, screenOn = false))
        assertEquals(TrackingNeed.BOARDING_CHECK, need(15, screenOn = false))
        assertEquals(TrackingNeed.NONE, need(19, screenOn = false))
    }

    @Test
    fun aSettledRideIsNotCheckedAgain() {
        assertEquals(TrackingNeed.NONE, need(15, screenOn = false, settled = setOf("12")))
        assertNull(TripSchedule.rideToCheck(f.journey, f.t.plusMinutes(15), setOf("12")))
    }

    @Test
    fun theRestOfARideNeedsNoGps() {
        assertEquals(TrackingNeed.NONE, need(25, screenOn = true))
        assertEquals(TrackingNeed.NONE, need(25, screenOn = false))
    }

    @Test
    fun liveTimesAreCheckedMoreOftenCloseToAStep() {
        assertEquals(Duration.ofMinutes(15), TripSchedule.refreshDelay(Duration.ofMinutes(60)))
        assertEquals(Duration.ofMinutes(5), TripSchedule.refreshDelay(Duration.ofMinutes(10)))
        assertEquals(Duration.ofMinutes(2), TripSchedule.refreshDelay(Duration.ofMinutes(4)))
        assertEquals(Duration.ofMinutes(1), TripSchedule.refreshDelay(Duration.ofMinutes(2)))
        assertEquals(Duration.ofMinutes(1), TripSchedule.refreshDelay(Duration.ofMinutes(1)))
    }

    @Test
    fun thePhoneWakesForTheNextThingThatMatters() {
        fun wake(now: LocalDateTime) = TripSchedule.nextWake(f.journey, TripProgress.stepAt(f.journey, now), now)
        // Walking, nine minutes to go: the times are due before the walk ends.
        assertEquals(f.t.plusMinutes(5).plusSeconds(30), wake(f.t.plusMinutes(1)))
        // Waiting for the bus: its departure is the next step.
        assertEquals(f.t.plusMinutes(12).plusSeconds(5), wake(f.t.plusMinutes(11)))
        // Just left: time to check the traveller is on it.
        assertEquals(f.t.plusMinutes(14), wake(f.t.plusMinutes(12).plusSeconds(30)))
    }
}
