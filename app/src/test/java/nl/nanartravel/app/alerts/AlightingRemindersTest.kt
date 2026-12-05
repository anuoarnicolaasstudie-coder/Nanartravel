package nl.nanartravel.app.alerts

import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlightingRemindersTest {
    private val f = TripFixture

    @Test
    fun disabledToggleNeverTriggers() {
        val trigger = AlightingReminders.evaluate(
            journey = f.journey,
            now = f.t.plusMinutes(31),
            position = f.between(f.stop, f.end, 0.9),
            enabled = false,
        )
        assertNull(trigger)
    }

    @Test
    fun walkLegAndWaitingBeforeDepartureNeverTrigger() {
        assertNull(
            AlightingReminders.evaluate(
                journey = f.journey,
                now = f.t.plusMinutes(9),
                position = f.between(f.home, f.stop, 0.95),
                enabled = true,
            ),
        )
        assertNull(
            AlightingReminders.evaluate(
                journey = f.journey,
                now = f.t.plusMinutes(11),
                position = null,
                enabled = true,
            ),
        )
    }

    @Test
    fun clockFallbackTriggersTwoMinutesBeforeArrivalWithoutGps() {
        assertNull(AlightingReminders.evaluate(f.journey, f.t.plusMinutes(27), position = null, enabled = true))
        val trigger = AlightingReminders.evaluate(f.journey, f.t.plusMinutes(30), position = null, enabled = true)
        assertNotNull(trigger)
        assertEquals(AlightingReason.CLOCK_FALLBACK, trigger!!.reason)
        assertEquals(1, trigger.legIndex)
        assertEquals(f.end.name, trigger.leg.to.name)
        assertNull(trigger.nextTransitLeg)
    }

    @Test
    fun shortRideScalesClockLeadTimeToHalfDuration() {
        val shortRide = Journey(
            id = "short",
            from = f.stop,
            to = f.end,
            legs = listOf(f.leg("short-bus", f.stop, f.end, 10, 12, TransitMode.BUS)),
        )
        assertNull(AlightingReminders.evaluate(shortRide, f.t.plusMinutes(10).plusSeconds(20), null, enabled = true))
        val trigger = AlightingReminders.evaluate(shortRide, f.t.plusMinutes(11), null, enabled = true)
        assertEquals(AlightingReason.CLOCK_FALLBACK, trigger?.reason)
    }

    @Test
    fun gpsApproachTriggersWithinOneKilometerEvenBeforeClockWindow() {
        // Bus 12 runs 5.5 km from minute 12 to 32; at 85% (~820 m left) at minute 26 it is early but approaching.
        val trigger = AlightingReminders.evaluate(
            journey = f.journey,
            now = f.t.plusMinutes(26),
            position = f.between(f.stop, f.end, 0.85),
            enabled = true,
        )
        assertEquals(AlightingReason.GPS_APPROACHING, trigger?.reason)
    }

    @Test
    fun gpsPassedPenultimateStopTriggersWhenWithinRange() {
        val mid1 = f.between(f.stop, f.end, 0.35)
        val penultimate = f.between(f.stop, f.end, 0.72)
        val busWithStops = f.journey.legs[1].copy(
            intermediateStops = listOf("Midden 1", "Voorlaatste halte"),
            path = listOf(mid1, penultimate),
        )
        val journey = f.journey.copy(legs = listOf(f.journey.legs[0], busWithStops))
        // Before penultimate stop: silent.
        assertNull(AlightingReminders.evaluate(journey, f.t.plusMinutes(24), f.between(f.stop, f.end, 0.60), enabled = true))
        // Just past penultimate stop (~1.3 km left, > 1 km threshold): triggers PENULTIMATE_STOP_PASSED.
        val trigger = AlightingReminders.evaluate(journey, f.t.plusMinutes(26), f.between(f.stop, f.end, 0.76), enabled = true)
        assertEquals(AlightingReason.PENULTIMATE_STOP_PASSED, trigger?.reason)
    }

    @Test
    fun longIntercityDoesNotTriggerTwentyMinutesEarlyAfterFarPenultimateStop() {
        val utrecht = Station("ut", "Utrecht Centraal", "Utrecht C.", location = GeoPoint(52.089, 5.110))
        val denBosch = GeoPoint(51.690, 5.294)
        val eindhoven = Station("ehv", "Eindhoven Centraal", "Eindhoven C.", location = GeoPoint(51.443, 5.479))
        val ic = JourneyLeg(
            tripId = "ic-3500",
            mode = TransitMode.INTERCITY,
            operator = null,
            lineName = "IC 3500",
            direction = "Venlo",
            from = utrecht,
            to = eindhoven,
            plannedDeparture = f.t,
            plannedArrival = f.t.plusMinutes(45),
            intermediateStops = listOf("'s-Hertogenbosch"),
            path = listOf(denBosch),
            arrivalPlatform = "5",
        )
        val journey = Journey("ut-ehv", utrecht, eindhoven, listOf(ic))
        // Just south of 's-Hertogenbosch (~28 km and 18 min before Eindhoven): must stay quiet.
        val afterDenBosch = GeoPoint(51.675, 5.305)
        assertNull(AlightingReminders.evaluate(journey, f.t.plusMinutes(27), afterDenBosch, enabled = true))
        // Within ~1.2 km of Eindhoven Centraal: fires GPS_APPROACHING.
        val approachingEhv = GeoPoint(51.452, 5.472)
        val trigger = AlightingReminders.evaluate(journey, f.t.plusMinutes(41), approachingEhv, enabled = true)
        assertEquals(AlightingReason.GPS_APPROACHING, trigger?.reason)
    }

    @Test
    fun delayedVehicleClearlyFarByGpsSuppressesPrematureClockFallback() {
        // 1 min before scheduled arrival, but fresh on-line GPS shows bus is still halfway (~2.7 km away).
        val midway = f.between(f.stop, f.end, 0.5)
        assertNull(AlightingReminders.evaluate(f.journey, f.t.plusMinutes(31), midway, enabled = true))
        // Once GPS is unavailable (tunnel / stale fix), clock fallback fires.
        val fallback = AlightingReminders.evaluate(f.journey, f.t.plusMinutes(31), position = null, enabled = true)
        assertEquals(AlightingReason.CLOCK_FALLBACK, fallback?.reason)
    }

    @Test
    fun deduplicatesPerTripKeyAndLegIndexWhileAllowingNextLegAndRestart() {
        val transferHub = Station("hub", "Utrecht Centraal", "Utrecht C.", location = GeoPoint(52.0, 5.05))
        val leg0 = f.leg("ic-1", f.stop, transferHub, 0, 15, TransitMode.INTERCITY)
            .copy(lineName = "IC 3500", arrivalPlatform = "7")
        val leg1 = f.leg("bus-12", transferHub, f.end, 20, 35, TransitMode.BUS)
            .copy(lineName = "Bus 12", departurePlatform = "C4")
        val journey = Journey("multi", f.stop, f.end, listOf(leg0, leg1))
        val alerted = mutableSetOf<String>()

        val first = AlightingReminders.evaluate(journey, f.t.plusMinutes(13), null, true, "run-1", alerted)
        assertNotNull(first)
        assertEquals(0, first!!.legIndex)
        assertEquals(leg1, first.nextTransitLeg)
        alerted.add(first.dedupKey)

        // Subsequent ticks on leg 0 must NOT re-trigger.
        assertNull(AlightingReminders.evaluate(journey, f.t.plusMinutes(13).plusSeconds(20), null, true, "run-1", alerted))
        assertNull(AlightingReminders.evaluate(journey, f.t.plusMinutes(14), null, true, "run-1", alerted))

        // Leg 1 still fires once.
        val second = AlightingReminders.evaluate(journey, f.t.plusMinutes(33), null, true, "run-1", alerted)
        assertNotNull(second)
        assertEquals(1, second!!.legIndex)
        assertNull(second.nextTransitLeg)
        alerted.add(second.dedupKey)
        assertNull(AlightingReminders.evaluate(journey, f.t.plusMinutes(34), null, true, "run-1", alerted))

        // Restarting the same journey with a new tripStartKey fires cleanly again.
        assertNotNull(AlightingReminders.evaluate(journey, f.t.plusMinutes(13), null, true, "run-2", alerted))
    }

    @Test
    fun missedRideSuppressesAlightingPing() {
        val trigger = AlightingReminders.evaluate(
            journey = f.journey,
            now = f.t.plusMinutes(30),
            position = null,
            enabled = true,
            missedRideTripId = "12",
        )
        assertNull(trigger)
    }

    @Test
    fun formatsLocalizedTransferAndDestinationCopyInDutchAndEnglish() {
        val hub = Station("ut", "Utrecht Centraal", "Utrecht C.", location = GeoPoint(52.0, 5.05))
        val dest = Station("ehv", "Eindhoven Centraal", "Eindhoven C.", location = GeoPoint(52.0, 5.09))
        val train = f.leg("ic-1", f.stop, hub, 0, 15, TransitMode.INTERCITY)
            .copy(lineName = "IC 3500", arrivalPlatform = "7")
        val bus = f.leg("bus-12", hub, dest, 20, 35, TransitMode.BUS)
            .copy(lineName = "Bus 12", departurePlatform = "C4", arrivalPlatform = "B2")
        val transferTrigger = AlightingTrigger(0, train, bus, AlightingReason.CLOCK_FALLBACK, "k#0")
        val destTrigger = AlightingTrigger(1, bus, null, AlightingReason.GPS_APPROACHING, "k#1")

        val nlTransfer = AlightingReminders.formatText(transferTrigger, stringsFor(AppLanguage.NL))
        assertTrue(nlTransfer.isTransfer)
        assertTrue(nlTransfer.title.contains("Utrecht Centraal"))
        assertTrue(nlTransfer.text.contains("Bus 12") && nlTransfer.text.contains("08:20") && nlTransfer.text.contains("Halte C4"))

        val enTransfer = AlightingReminders.formatText(transferTrigger, stringsFor(AppLanguage.EN))
        assertTrue(enTransfer.title.contains("Utrecht Centraal"))
        assertTrue(enTransfer.text.contains("Bus 12") && enTransfer.text.contains("08:20") && enTransfer.text.contains("Stop C4"))

        val nlDest = AlightingReminders.formatText(destTrigger, stringsFor(AppLanguage.NL))
        assertFalse(nlDest.isTransfer)
        assertTrue(nlDest.title.contains("Eindhoven Centraal"))
        assertTrue(nlDest.text.contains("08:35") && nlDest.text.contains("eindhalte"))

        val enDest = AlightingReminders.formatText(destTrigger, stringsFor(AppLanguage.EN))
        assertFalse(enDest.isTransfer)
        assertTrue(enDest.title.contains("Eindhoven Centraal"))
        assertTrue(enDest.text.contains("08:35") && enDest.text.contains("destination stop"))
    }

    @Test
    fun tripScheduleActivatesApproachGpsAndWakeThenStopsAfterAlert() {
        val midRide = f.t.plusMinutes(25)
        val approaching = f.t.plusMinutes(28)
        assertEquals(
            TrackingNeed.NONE,
            TripSchedule.need(f.journey, TripProgress.stepAt(f.journey, midRide), midRide, false, setOf("12"), true),
        )
        assertEquals(
            TrackingNeed.ALIGHTING_APPROACH,
            TripSchedule.need(f.journey, TripProgress.stepAt(f.journey, approaching), approaching, false, setOf("12"), true),
        )
        val alerted = setOf(AlightingReminders.dedupKey(f.journey.id, 1))
        assertEquals(
            TrackingNeed.NONE,
            TripSchedule.need(f.journey, TripProgress.stepAt(f.journey, approaching), approaching, false, setOf("12"), true, f.journey.id, alerted),
        )
        // At minute 28 (4 min before arrival), wake schedules the 2-min clock fallback at minute 30.
        assertEquals(
            f.t.plusMinutes(30),
            TripSchedule.nextWake(f.journey, TripProgress.stepAt(f.journey, approaching), approaching, true),
        )
    }
}
