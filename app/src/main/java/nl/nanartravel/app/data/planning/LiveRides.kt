package nl.nanartravel.app.data.planning

import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg

/**
 * Bringing a journey up to date ride by ride. A journey from the GPS position cannot be planned again as a whole once
 * the traveller has moved: the same search then starts somewhere else and never returns it. Each ride can be: asked
 * for from its own stop to its own stop, it is found again whatever the traveller did before or after it.
 */

/** True when [other] is this ride in a fresh answer: it leaves at the same planned time and is the same vehicle. */
internal fun JourneyLeg.isSameRideAs(other: JourneyLeg): Boolean {
    if (!isTransit || !other.isTransit || plannedDeparture != other.plannedDeparture) return false
    val mine = trainNumber
    val theirs = other.trainNumber
    if (mine != null && theirs != null) {
        return TrainRun(mine, plannedDeparture).isSameAs(TrainRun(theirs, other.plannedDeparture))
    }
    return tripId == other.tripId || lineName.equals(other.lineName, ignoreCase = true)
}

/** This ride with the times and platforms of [live]. Its arrival only when [live] ends at the same planned time. */
internal fun JourneyLeg.withLiveTimesOf(live: JourneyLeg): JourneyLeg {
    val sameEnd = live.plannedArrival == plannedArrival
    return copy(
        departureDelayMin = live.departureDelayMin,
        departurePlatform = live.departurePlatform ?: departurePlatform,
        plannedDeparturePlatform = live.plannedDeparturePlatform ?: plannedDeparturePlatform,
        arrivalDelayMin = if (sameEnd) live.arrivalDelayMin else arrivalDelayMin,
        arrivalPlatform = live.arrivalPlatform?.takeIf { sameEnd } ?: arrivalPlatform,
        plannedArrivalPlatform = live.plannedArrivalPlatform?.takeIf { sameEnd } ?: plannedArrivalPlatform,
        crowd = live.crowd ?: crowd,
    )
}

/**
 * The journey with every ride that [answers] mention brought up to date. Rides they do not mention, walks, the track
 * on the map and the journey's id stay as they were. Null when no ride was found at all: nothing is known then.
 */
internal fun Journey.withLiveRides(answers: List<Journey>): Journey? {
    val fresh = answers.flatMap { it.transitLegs }
    var found = false
    val updated = legs.map { leg ->
        val live = fresh.firstOrNull { leg.isSameRideAs(it) } ?: return@map leg
        found = true
        leg.withLiveTimesOf(live)
    }
    return if (found) copy(legs = updated) else null
}
