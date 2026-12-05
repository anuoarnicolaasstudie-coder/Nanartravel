package nl.nanartravel.app.data.planning

import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg

/**
 * Bringing a journey up to date ride by ride. A journey from the GPS position cannot be planned again as a whole once
 * the traveller has moved: the same search then starts somewhere else and never returns it. Each ride can be: asked
 * for from its own stop to its own stop, it is found again whatever the traveller did before or after it.
 */

private fun normalizedLineKey(lineName: String): String =
    lineName.lowercase()
        .removePrefix("bus ")
        .removePrefix("tram ")
        .removePrefix("metro ")
        .trim()

/** True when [other] is this ride in a fresh answer: it leaves at the same planned time and is the same vehicle. */
internal fun JourneyLeg.isSameRideAs(other: JourneyLeg): Boolean {
    if (!isTransit || !other.isTransit || plannedDeparture != other.plannedDeparture) return false
    val mine = trainNumber
    val theirs = other.trainNumber
    if (mine != null && theirs != null) {
        return TrainRun(mine, plannedDeparture).isSameAs(TrainRun(theirs, other.plannedDeparture))
    }
    if (tripId == other.tripId) return true
    return mode == other.mode &&
        normalizedLineKey(lineName) == normalizedLineKey(other.lineName) &&
        from.isSamePlaceAs(other.from)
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
        connectionMissed = live.connectionMissed,
        cancelled = live.cancelled,
        trainType = live.trainType ?: trainType,
    )
}

/**
 * The journey with every ride that [answers] mention brought up to date. Rides they do not mention, walks, the track
 * on the map and the journey's id stay as they were. Access-leg delays stay synced with the first/last ride so
 * door-to-door departure and arrival times remain accurate. Null when no ride was found at all.
 */
internal fun Journey.withLiveRides(answers: List<Journey>): Journey? {
    val fresh = answers.flatMap { it.transitLegs }
    var found = false
    val updatedRides = legs.map { leg ->
        val live = fresh.firstOrNull { leg.isSameRideAs(it) } ?: return@map leg
        found = true
        leg.withLiveTimesOf(live)
    }
    if (!found) return null
    val updatedFirstTransit = updatedRides.firstOrNull { it.isTransit }
    val updatedLastTransit = updatedRides.lastOrNull { it.isTransit }
    val synced = updatedRides.mapIndexed { idx, leg ->
        when {
            idx == 0 && leg.accessRole == AccessRole.FIRST_MILE && updatedFirstTransit != null &&
                leg.plannedArrival == updatedFirstTransit.plannedDeparture ->
                leg.copy(
                    departureDelayMin = updatedFirstTransit.departureDelayMin,
                    arrivalDelayMin = updatedFirstTransit.departureDelayMin,
                )
            idx == updatedRides.lastIndex && leg.accessRole == AccessRole.LAST_MILE && updatedLastTransit != null &&
                leg.plannedDeparture == updatedLastTransit.plannedArrival ->
                leg.copy(
                    departureDelayMin = updatedLastTransit.arrivalDelayMin,
                    arrivalDelayMin = updatedLastTransit.arrivalDelayMin,
                )
            else -> leg
        }
    }
    val updated = copy(legs = synced)
    val freshDisruptions = answers.flatMap { it.disruptions }.distinctBy { it.id }.filter { it.affectsJourney(updated) }
    return if (freshDisruptions.isNotEmpty()) updated.copy(disruptions = freshDisruptions) else updated
}

/** True when [dep] on a live departure board is this exact ride leaving at the same planned minute. */
internal fun JourneyLeg.matchesDeparture(dep: Departure): Boolean {
    if (!isTransit || plannedDeparture != dep.plannedTime) return false
    val mine = trainNumber
    val theirs = dep.trainNumber
    if (mine != null && theirs != null) {
        return TrainRun(mine, plannedDeparture).isSameAs(TrainRun(theirs, dep.plannedTime))
    }
    return mode == dep.mode &&
        normalizedLineKey(lineName) == normalizedLineKey(dep.lineName) &&
        from.isSamePlaceAs(dep.station)
}

/**
 * Updates rides not returned by trip planners (such as cancelled or late-departing rides) from live stop
 * departure boards so mid-trip cancellations and departure delays propagate into active and saved journeys.
 */
internal fun Journey.withLiveDepartures(departures: List<Departure>): Journey? {
    if (departures.isEmpty()) return null
    var found = false
    val updatedLegs = legs.map { leg ->
        val dep = departures.firstOrNull { leg.matchesDeparture(it) } ?: return@map leg
        found = true
        val livePlatform = dep.platform.takeUnless { it == "—" || it.isBlank() }
        val plannedPlatform = dep.plannedPlatform.takeUnless { it == "—" || it.isBlank() }
        leg.copy(
            departureDelayMin = dep.delayMin,
            departurePlatform = livePlatform ?: leg.departurePlatform,
            plannedDeparturePlatform = plannedPlatform ?: leg.plannedDeparturePlatform,
            crowd = dep.crowd ?: leg.crowd,
            cancelled = dep.cancelled,
        )
    }
    if (!found) return null
    val firstTransit = updatedLegs.firstOrNull { it.isTransit }
    val synced = updatedLegs.mapIndexed { idx, leg ->
        if (idx == 0 && leg.accessRole == AccessRole.FIRST_MILE && firstTransit != null &&
            leg.plannedArrival == firstTransit.plannedDeparture
        ) {
            leg.copy(departureDelayMin = firstTransit.departureDelayMin, arrivalDelayMin = firstTransit.departureDelayMin)
        } else {
            leg
        }
    }
    return copy(legs = synced)
}
