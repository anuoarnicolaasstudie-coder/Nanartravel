package nl.nanartravel.app.alerts

import androidx.core.app.NotificationCompat
import java.time.LocalDateTime
import java.util.TimeZone
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.liquid
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.util.toNlEpochMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripLiveAndFixesTest {

    private val a = Station("a", "Utrecht, Kanaleneiland", "Kanaleneiland", isBusStop = true)
    private val b = Station("b", "Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true)
    private val t = LocalDateTime.of(2026, 11, 11, 17, 36)

    private fun journey(
        depDelay: Int = 0,
        arrDelay: Int = depDelay,
        cancelled: Boolean = false,
        missed: Boolean = false,
        isRealTime: Boolean = true,
    ): Journey = Journey(
        id = "j1",
        from = a,
        to = b,
        legs = listOf(
            JourneyLeg(
                tripId = "b29",
                mode = TransitMode.BUS,
                operator = Operator.UOV,
                lineName = "Bus 29",
                direction = "CS",
                from = a,
                to = b,
                plannedDeparture = t,
                plannedArrival = t.plusMinutes(15),
                departureDelayMin = depDelay,
                arrivalDelayMin = arrDelay,
                cancelled = cancelled,
                connectionMissed = missed,
                isRealTime = isRealTime,
            ),
        ),
    )

    @Test
    fun statusDescriptorHandlesEarlyDelayedCancelledMissedScheduledAndOnTime() {
        val en = stringsFor(AppLanguage.EN)

        val early = TripLiveTexts.statusDescriptor(journey(depDelay = -3), en)
        assertEquals(en.tripLive.delay(-3), early.label)
        assertEquals(NotificationCompat.SEMANTIC_STYLE_DANGER, early.style)

        val minorLate = TripLiveTexts.statusDescriptor(journey(depDelay = 2), en)
        assertEquals(en.tripLive.delay(2), minorLate.label)
        assertEquals(NotificationCompat.SEMANTIC_STYLE_CAUTION, minorLate.style)

        val majorLate = TripLiveTexts.statusDescriptor(journey(depDelay = 6), en)
        assertEquals(en.tripLive.delay(6), majorLate.label)
        assertEquals(NotificationCompat.SEMANTIC_STYLE_DANGER, majorLate.style)

        val cancelled = TripLiveTexts.statusDescriptor(journey(cancelled = true), en)
        assertEquals(en.cancelledLabel, cancelled.label)
        assertEquals(NotificationCompat.SEMANTIC_STYLE_DANGER, cancelled.style)

        val missed = TripLiveTexts.statusDescriptor(journey(missed = true), en)
        assertEquals(en.missedConnection, missed.label)
        assertEquals(NotificationCompat.SEMANTIC_STYLE_DANGER, missed.style)

        val scheduledOnly = TripLiveTexts.statusDescriptor(journey(isRealTime = false), en)
        assertEquals(en.liquid.scheduledOnlyLabel, scheduledOnly.label)
        assertEquals(NotificationCompat.SEMANTIC_STYLE_CAUTION, scheduledOnly.style)

        val onTime = TripLiveTexts.statusDescriptor(journey(isRealTime = true), en)
        assertEquals(en.onTime, onTime.label)
        assertEquals(NotificationCompat.SEMANTIC_STYLE_SAFE, onTime.style)
    }

    @Test
    fun trackingNeedLeaseExpiresBoundedRequestsSoRestartsAreNeverBlocked() {
        var elapsed = 10_000L
        val lease = TrackingNeedLease { elapsed }

        val checkDuration = TripFixes.durationFor(TrackingNeed.BOARDING_CHECK)!!
        lease.markStarted(TrackingNeed.BOARDING_CHECK, checkDuration)
        assertTrue(lease.isActive(TrackingNeed.BOARDING_CHECK))

        elapsed += checkDuration - 1L
        assertTrue(lease.isActive(TrackingNeed.BOARDING_CHECK))

        // At duration expiry Play Services stops delivering updates; lease must reset to NONE.
        elapsed += 1L
        assertFalse(lease.isActive(TrackingNeed.BOARDING_CHECK))
        assertEquals(TrackingNeed.NONE, lease.running)

        // Unbounded WALK stays active until explicitly stopped.
        lease.markStarted(TrackingNeed.WALK, TripFixes.durationFor(TrackingNeed.WALK))
        elapsed += 60 * 60_000L
        assertTrue(lease.isActive(TrackingNeed.WALK))
        lease.markStopped()
        assertEquals(TrackingNeed.NONE, lease.running)
    }

    @Test
    fun nextTripWidgetRedrawScheduleUsesNlTimezoneAndPollsCloseToDeparture() {
        val previousTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val now = LocalDateTime.of(2026, 7, 15, 17, 0) // CEST (UTC+2)
            val nowMs = now.toNlEpochMillis()

            // Far departure (45 min away) wakes at departure - 15 min (17:30 NL time).
            val farDep = now.plusMinutes(45)
            assertEquals(
                farDep.minusMinutes(15).toNlEpochMillis(),
                NextTripWidget.nextRedrawAtMs(farDep, now, nowMs),
            )

            // Near departure (8 min away) wakes every 2 min to catch early/delayed bus updates.
            val nearDep = now.plusMinutes(8)
            assertEquals(
                nowMs + 2 * 60_000L,
                NextTripWidget.nextRedrawAtMs(nearDep, now, nowMs),
            )

            // Imminent departure (1 min away) wakes 30s after departure (90s from now).
            val imminentDep = now.plusMinutes(1)
            assertEquals(
                imminentDep.toNlEpochMillis() + 30_000L,
                NextTripWidget.nextRedrawAtMs(imminentDep, now, nowMs),
            )
        } finally {
            TimeZone.setDefault(previousTz)
        }
    }
}
