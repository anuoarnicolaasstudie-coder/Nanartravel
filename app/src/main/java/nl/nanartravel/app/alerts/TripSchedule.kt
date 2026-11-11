package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg

/** What the phone's position is needed for at one moment of a started trip. */
enum class TrackingNeed {
    /** Nothing: the trip runs on the timetable and live times. No GPS. */
    NONE,
    /** Walking with the screen on: the walker moves along the line and the distance to go counts down. */
    WALK,
    /** A ride has just left: a few minutes of fixes settle whether the traveller is on it. */
    BOARDING_CHECK,
}

/**
 * When a started trip needs the phone to do something, kept as low as it can be: GPS for a whole trip cost 5% of a
 * battery in two hours. Pure, so the rules are unit-tested.
 */
object TripSchedule {
    /** How long after a ride's grace the phone looks for the traveller on it. */
    const val CHECK_WINDOW_SECONDS = 240L

    private val MIN_REFRESH: Duration = Duration.ofMinutes(3)
    private val MAX_REFRESH: Duration = Duration.ofMinutes(15)

    /**
     * How long live times can wait: half the time to the next step, so they are checked more often as a departure or
     * arrival comes closer (15, 7, 3 minutes before) and seldom in the middle of a long ride.
     */
    fun refreshDelay(untilNextEvent: Duration): Duration =
        untilNextEvent.dividedBy(2).coerceIn(MIN_REFRESH, MAX_REFRESH)

    /**
     * The next moment to wake the phone for this trip: its step ends, a ride has just gone (see [rideToCheck]), or
     * the live times are due.
     */
    fun nextWake(journey: Journey, step: TripStep, now: LocalDateTime): LocalDateTime {
        val untilEvent = step.nextEventAt?.let { Duration.between(now, it) } ?: MAX_REFRESH
        val moments = listOfNotNull(
            step.nextEventAt?.plusSeconds(5),
            journey.transitLegs.map(::checkStart).filter { it.isAfter(now) }.minOrNull(),
            now.plus(refreshDelay(untilEvent)),
        )
        return maxOf(moments.min(), now.plusSeconds(15))
    }

    /** The ride whose departure is being checked at [now], unless it is in [settled] (aboard, or said so). */
    fun rideToCheck(journey: Journey, now: LocalDateTime, settled: Set<String>): JourneyLeg? =
        journey.transitLegs.firstOrNull { leg ->
            val from = checkStart(leg)
            leg.tripId !in settled && !now.isBefore(from) && now.isBefore(from.plusSeconds(CHECK_WINDOW_SECONDS))
        }

    fun need(journey: Journey, step: TripStep, now: LocalDateTime, screenOn: Boolean, settled: Set<String>): TrackingNeed {
        if (rideToCheck(journey, now, settled) != null) return TrackingNeed.BOARDING_CHECK
        val leg = step.leg ?: return TrackingNeed.NONE
        val walking = when (step.kind) {
            // Started early: nobody is walking yet.
            TripStepKind.GO_TO_STOP -> !now.isBefore(journey.departure.minusMinutes(2))
            TripStepKind.MOVING -> !leg.isTransit
            else -> false
        }
        return if (walking && screenOn) TrackingNeed.WALK else TrackingNeed.NONE
    }

    private fun checkStart(leg: JourneyLeg): LocalDateTime = leg.actualDeparture.plusSeconds(MissedRides.GRACE_SECONDS)
}
