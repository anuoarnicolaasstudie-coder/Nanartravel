package nl.nanartravel.app.alerts

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg

/** Why a ride looks missed. */
enum class MissKind {
    /** Still at (or short of) the stop while the ride has gone on. */
    LEFT_BEHIND,
    /** Nowhere near the ride's line. */
    OFF_ROUTE,
    /** Still on the ride before it, which is running late: the connection is lost. */
    ON_PREVIOUS_RIDE,
}

data class MissedRide(val leg: JourneyLeg, val kind: MissKind)

/**
 * Whether the traveller is on the ride the trip expects, judged from one position. Pure and cautious: it only looks
 * once a ride has left ([GRACE_SECONDS] after its live departure), and the caller confirms with a second fix.
 */
object MissedRides {
    /** A vehicle can leave a little late, and the phone's clock and the feed can differ. */
    const val GRACE_SECONDS = 75L

    /** After this long on board nobody is "left behind" any more: the trip has moved on. */
    private const val WINDOW_MINUTES = 15L

    /** Within this of the stop, along the line, counts as still at the stop. */
    private const val AT_STOP_METERS = 200.0

    /** How far the ride must have gone by the timetable before staying put means missing it. */
    private const val GONE_METERS = 500.0

    fun check(journey: Journey, now: LocalDateTime, position: GeoPoint): MissedRide? {
        val rides = journey.transitLegs
        val ride = rides.firstOrNull { leg ->
            !now.isBefore(leg.actualDeparture.plusSeconds(GRACE_SECONDS)) &&
                now.isBefore(leg.actualDeparture.plusMinutes(WINDOW_MINUTES))
        } ?: return null
        val line = TripGeometry.project(position, TripGeometry.lineOf(ride)) ?: return null
        val offRoute = line.offLineMeters > TripGeometry.toleranceMeters(ride, line.lengthMeters)
        val expected = TripTracks.timeFraction(ride, now) * line.lengthMeters
        val leftBehind = line.alongMeters <= AT_STOP_METERS && expected - line.alongMeters >= GONE_METERS
        if (!offRoute && !leftBehind) return null
        // Still on the ride before, short of its last stop: that ride ran late and the connection is lost.
        val previous = rides.getOrNull(rides.indexOf(ride) - 1)
        val onPrevious = previous?.let { TripGeometry.project(position, TripGeometry.lineOf(it)) }
            ?.let {
                it.offLineMeters <= TripGeometry.toleranceMeters(previous, it.lengthMeters) &&
                    it.lengthMeters - it.alongMeters > AT_STOP_METERS
            } == true
        val kind = when {
            onPrevious -> MissKind.ON_PREVIOUS_RIDE
            offRoute -> MissKind.OFF_ROUTE
            else -> MissKind.LEFT_BEHIND
        }
        return MissedRide(ride, kind)
    }

    /** True when the traveller turns out to be on [ride] after all: a missed alert was a false alarm. */
    fun isAboard(ride: JourneyLeg, position: GeoPoint): Boolean {
        val line = TripGeometry.project(position, TripGeometry.lineOf(ride)) ?: return false
        return line.offLineMeters <= TripGeometry.toleranceMeters(ride, line.lengthMeters) &&
            line.alongMeters > AT_STOP_METERS * 2
    }
}
