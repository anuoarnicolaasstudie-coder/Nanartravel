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
    /** Approaching the alighting stop of an active transit leg: brief GPS for get-off alerts. */
    ALIGHTING_APPROACH,
}

/**
 * When a started trip needs the phone to do something, kept as low as it can be: GPS for a whole trip cost 5% of a
 * battery in two hours. Pure, so the rules are unit-tested.
 */
object TripSchedule {
    /** How long after a ride's grace the phone looks for the traveller on it. */
    const val CHECK_WINDOW_SECONDS = 240L

    private val MIN_REFRESH: Duration = Duration.ofMinutes(1)
    private val BOARDING_MIN_REFRESH: Duration = Duration.ofMinutes(1)
    private val NEAR_BOARDING_WINDOW: Duration = Duration.ofMinutes(10)
    private val MAX_REFRESH: Duration = Duration.ofMinutes(15)

    /**
     * How long live times can wait: half the time to the next step, down to 1 minute near boarding so early
     * departures and sudden urban bus delays are caught in time, and up to 15 minutes in the middle of a long ride.
     */
    fun refreshDelay(untilNextEvent: Duration): Duration {
        val floor = if (untilNextEvent <= NEAR_BOARDING_WINDOW) BOARDING_MIN_REFRESH else MIN_REFRESH
        return untilNextEvent.dividedBy(2).coerceIn(floor, MAX_REFRESH)
    }

    /**
     * The next moment to wake the phone for this trip: its step ends, a ride has just gone (see [rideToCheck]),
     * an alighting reminder is due, or the live times are due.
     */
    fun nextWake(
        journey: Journey,
        step: TripStep,
        now: LocalDateTime,
        alightingRemindersEnabled: Boolean = false,
        tripKey: String = journey.id,
        alertedAlighting: Set<String> = emptySet(),
    ): LocalDateTime {
        val untilEvent = step.nextEventAt?.let { Duration.between(now, it) } ?: MAX_REFRESH
        val alightingWake = if (alightingRemindersEnabled) {
            AlightingReminders.nextWake(journey, now, tripKey, alertedAlighting)
        } else {
            null
        }
        val liveRefreshWake = if (untilEvent > MIN_REFRESH) now.plus(refreshDelay(untilEvent)) else null
        val moments = listOfNotNull(
            step.nextEventAt?.plusSeconds(5),
            journey.transitLegs.map(::checkStart).filter { it.isAfter(now) }.minOrNull(),
            alightingWake,
            liveRefreshWake,
        )
        return maxOf(moments.min(), now.plusSeconds(15))
    }

    /** The ride whose departure is being checked at [now], unless it is in [settled] (aboard, or said so). */
    fun rideToCheck(journey: Journey, now: LocalDateTime, settled: Set<String>): JourneyLeg? =
        journey.transitLegs.firstOrNull { leg ->
            val from = checkStart(leg)
            leg.tripId !in settled && !now.isBefore(from) && now.isBefore(from.plusSeconds(CHECK_WINDOW_SECONDS))
        }

    fun need(
        journey: Journey,
        step: TripStep,
        now: LocalDateTime,
        screenOn: Boolean,
        settled: Set<String>,
        alightingRemindersEnabled: Boolean = false,
        tripKey: String = journey.id,
        alertedAlighting: Set<String> = emptySet(),
        missedRideTripId: String? = null,
    ): TrackingNeed {
        if (rideToCheck(journey, now, settled) != null) return TrackingNeed.BOARDING_CHECK
        if (
            alightingRemindersEnabled &&
            AlightingReminders.needsApproachGps(journey, now, tripKey, alertedAlighting, missedRideTripId)
        ) {
            return TrackingNeed.ALIGHTING_APPROACH
        }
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
