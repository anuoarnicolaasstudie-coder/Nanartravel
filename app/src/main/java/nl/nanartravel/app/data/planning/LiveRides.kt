package nl.nanartravel.app.data.planning

import java.time.Duration
import kotlin.math.abs
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.stationNameKey

/**
 * Bringing a journey up to date ride by ride. A journey from the GPS position cannot be planned again as a whole once
 * the traveller has moved: the same search then starts somewhere else and never returns it. Each ride can be: asked
 * for from its own stop to its own stop, it is found again whatever the traveller did before or after it.
 */

private const val ACCESS_SYNC_TOLERANCE_MINUTES = 2L
private const val RAW_ACCESS_SYNC_TOLERANCE_MINUTES = 5L
private val VIA_SUFFIX_REGEX = Regex("\\s+via\\b.*", RegexOption.IGNORE_CASE)
private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
private val GENERIC_DIRECTION_TOKENS = setOf("station", "halte", "stop", "bus", "tram", "metro", "perron", "naar")

internal fun normalizedLineKey(lineName: String): String =
    lineName.lowercase()
        .removePrefix("bus ")
        .removePrefix("tram ")
        .removePrefix("metro ")
        .trim()

private fun normalizeDirectionCore(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    // Dutch bus headsigns often prefix the municipality ("Utrecht, Science Park" vs "Utrecht, Kanaleneiland").
    val core = trimmed.substringAfter(", ", trimmed)
    val withoutVia = VIA_SUFFIX_REGEX.replace(core, "")
    return withoutVia.lowercase()
        .replace(Regex("\\bcs\\b"), "centraal")
        .replace("a/d", "aan den")
        .replace("uithof", "science park")
        .trim()
}

/** True when two headsigns/destinations describe the same direction rather than opposite ends of a line. */
internal fun directionsCompatible(a: String, b: String): Boolean {
    val normA = normalizeDirectionCore(a)
    val normB = normalizeDirectionCore(b)
    if (normA.isEmpty() || normB.isEmpty()) return true
    val keyA = normA.stationNameKey()
    val keyB = normB.stationNameKey()
    if (keyA.isEmpty() || keyB.isEmpty()) return true
    if (keyA == keyB || keyA.contains(keyB) || keyB.contains(keyA)) return true
    val tokensA = normA.split(NON_ALNUM_REGEX).filter { it.length >= 3 && it !in GENERIC_DIRECTION_TOKENS }
    val tokensB = normB.split(NON_ALNUM_REGEX).filter { it.length >= 3 && it !in GENERIC_DIRECTION_TOKENS }.toSet()
    if (tokensA.isEmpty() || tokensB.isEmpty()) return false
    return tokensA.any { it in tokensB }
}

/** True when [other] is this ride in a fresh answer: it leaves at the same planned time and is the same vehicle. */
internal fun JourneyLeg.isSameRideAs(other: JourneyLeg): Boolean {
    if (!isTransit || !other.isTransit || plannedDeparture != other.plannedDeparture) return false
    val mine = trainNumber
    val theirs = other.trainNumber
    if (mine != null && theirs != null) {
        return TrainRun(mine, plannedDeparture).isSameAs(TrainRun(theirs, other.plannedDeparture))
    }
    if (tripId == other.tripId) return true
    if (mode != other.mode ||
        normalizedLineKey(lineName) != normalizedLineKey(other.lineName) ||
        !from.isSamePlaceAs(other.from)
    ) {
        return false
    }
    if (to.isSamePlaceAs(other.to)) return true
    return directionsCompatible(direction, other.direction)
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
        isRealTime = live.isRealTime,
    )
}

/**
 * Keeps [AccessRole.FIRST_MILE] and [AccessRole.LAST_MILE] walk/bike leg delays aligned with the first and last
 * transit rides so door-to-door departure and arrival times stay consistent after early departures, delays,
 * or NS train enrichment. Tolerates small boarding/alighting buffers instead of requiring exact minute equality.
 *
 * When [includeUnmarkedAccess] is true, leading/trailing non-transit legs that have not yet been tagged with an
 * [AccessRole] (such as raw MOTIS journeys before [withAccessLegs]) are also synchronized.
 */
internal fun Journey.syncAccessLegDelays(includeUnmarkedAccess: Boolean = false): Journey {
    val firstTransit = legs.firstOrNull { it.isTransit } ?: return this
    val lastTransit = legs.lastOrNull { it.isTransit } ?: return this
    val tolerance = if (includeUnmarkedAccess) RAW_ACCESS_SYNC_TOLERANCE_MINUTES else ACCESS_SYNC_TOLERANCE_MINUTES
    val synced = legs.mapIndexed { idx, leg ->
        when {
            idx == 0 && !leg.isTransit && (leg.accessRole == AccessRole.FIRST_MILE || includeUnmarkedAccess) ->
                syncFirstMile(leg, firstTransit, tolerance)
            idx == legs.lastIndex && !leg.isTransit && (leg.accessRole == AccessRole.LAST_MILE || includeUnmarkedAccess) ->
                syncLastMile(leg, lastTransit, tolerance)
            else -> leg
        }
    }
    return if (synced == legs) this else copy(legs = synced)
}

private fun syncFirstMile(leg: JourneyLeg, firstTransit: JourneyLeg, toleranceMin: Long): JourneyLeg {
    val targetDelay = firstTransit.departureDelayMin
    val gapToPlanned = abs(Duration.between(leg.plannedArrival, firstTransit.plannedDeparture).toMinutes())
    val gapToActual = abs(Duration.between(leg.plannedArrival, firstTransit.actualDeparture).toMinutes())
    // MOTIS sometimes bakes a transit leg's initial live delay into WALK.scheduledStartTime/EndTime
    // with 0 delay on the walk itself. Detect that BEFORE anchoredToPlanned so ±1..5m delays never double-shift.
    val bakedIntoScheduled = leg.departureDelayMin == 0 && leg.arrivalDelayMin == 0 && targetDelay != 0 &&
        gapToActual <= toleranceMin && gapToActual < gapToPlanned
    if (bakedIntoScheduled) {
        val walkMinutes = Duration.between(leg.plannedDeparture, leg.plannedArrival).toMinutes().coerceAtLeast(1L)
        val plannedArr = firstTransit.plannedDeparture
        return leg.copy(
            plannedDeparture = plannedArr.minusMinutes(walkMinutes),
            plannedArrival = plannedArr,
            departureDelayMin = targetDelay,
            arrivalDelayMin = targetDelay,
        )
    }
    if (gapToPlanned <= toleranceMin) {
        return if (leg.departureDelayMin == targetDelay && leg.arrivalDelayMin == targetDelay) {
            leg
        } else {
            leg.copy(departureDelayMin = targetDelay, arrivalDelayMin = targetDelay)
        }
    }
    return leg
}

private fun syncLastMile(leg: JourneyLeg, lastTransit: JourneyLeg, toleranceMin: Long): JourneyLeg {
    val targetDelay = lastTransit.arrivalDelayMin
    val gapToPlanned = abs(Duration.between(lastTransit.plannedArrival, leg.plannedDeparture).toMinutes())
    val gapToActual = abs(Duration.between(lastTransit.actualArrival, leg.plannedDeparture).toMinutes())
    val bakedIntoScheduled = leg.departureDelayMin == 0 && leg.arrivalDelayMin == 0 && targetDelay != 0 &&
        gapToActual <= toleranceMin && gapToActual < gapToPlanned
    if (bakedIntoScheduled) {
        val walkMinutes = Duration.between(leg.plannedDeparture, leg.plannedArrival).toMinutes().coerceAtLeast(1L)
        val plannedDep = lastTransit.plannedArrival
        return leg.copy(
            plannedDeparture = plannedDep,
            plannedArrival = plannedDep.plusMinutes(walkMinutes),
            departureDelayMin = targetDelay,
            arrivalDelayMin = targetDelay,
        )
    }
    if (gapToPlanned <= toleranceMin) {
        return if (leg.departureDelayMin == targetDelay && leg.arrivalDelayMin == targetDelay) {
            leg
        } else {
            leg.copy(departureDelayMin = targetDelay, arrivalDelayMin = targetDelay)
        }
    }
    return leg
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
    val updated = copy(legs = updatedRides).syncAccessLegDelays()
    val freshDisruptions = answers.flatMap { it.disruptions }.distinctBy { it.id }.filter { it.affectsJourney(updated) }
    return if (freshDisruptions.isNotEmpty()) updated.copy(disruptions = freshDisruptions) else updated
}

/** True when [dep] on a live departure board is this exact ride leaving at the same planned minute and direction. */
internal fun JourneyLeg.matchesDeparture(dep: Departure): Boolean {
    if (!isTransit || plannedDeparture != dep.plannedTime) return false
    val mine = trainNumber
    val theirs = dep.trainNumber
    if (mine != null && theirs != null) {
        return TrainRun(mine, plannedDeparture).isSameAs(TrainRun(theirs, dep.plannedTime))
    }
    return mode == dep.mode &&
        normalizedLineKey(lineName) == normalizedLineKey(dep.lineName) &&
        from.isSamePlaceAs(dep.station) &&
        directionsCompatible(direction, dep.destination)
}

/**
 * Updates rides not returned by trip planners (such as cancelled or early/late-departing rides) from live stop
 * departure boards so mid-trip cancellations, early departures, and delays propagate into active and saved journeys.
 */
internal fun Journey.withLiveDepartures(departures: List<Departure>): Journey? {
    if (departures.isEmpty()) return null
    var found = false
    val updatedLegs = legs.map { leg ->
        val dep = departures.firstOrNull { leg.matchesDeparture(it) } ?: return@map leg
        found = true
        val livePlatform = dep.platform.takeUnless { it == "—" || it.isBlank() }
        val plannedPlatform = dep.plannedPlatform.takeUnless { it == "—" || it.isBlank() }
        val applyTimes = dep.isRealTime || dep.cancelled || !leg.isRealTime
        val nextDepDelay = if (applyTimes) dep.delayMin else leg.departureDelayMin
        val deltaMin = nextDepDelay - leg.departureDelayMin
        val nextArrDelay = if (applyTimes) leg.arrivalDelayMin + deltaMin else leg.arrivalDelayMin
        leg.copy(
            departureDelayMin = nextDepDelay,
            arrivalDelayMin = nextArrDelay,
            departurePlatform = livePlatform ?: leg.departurePlatform,
            plannedDeparturePlatform = plannedPlatform ?: leg.plannedDeparturePlatform,
            crowd = dep.crowd ?: leg.crowd,
            cancelled = dep.cancelled || leg.cancelled,
            isRealTime = dep.isRealTime || leg.isRealTime,
        )
    }
    if (!found) return null
    return copy(legs = updatedLegs).syncAccessLegDelays()
}
