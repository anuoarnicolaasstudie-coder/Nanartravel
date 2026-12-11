package nl.nanartravel.app.data.planning

import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.stationNameKey

private const val MAX_WASTEFUL_HOP_MINUTES = 8L
private const val BASE_PRUNE_TOLERANCE_MIN = 3L
private const val FEWEST_TRANSFERS_PRUNE_TOLERANCE_MIN = 5L
private const val CLEAR_TIME_SAVING_MIN = 3L
private const val SHORT_DIRECT_WALK_METERS = 600
private const val MAX_FEWEST_TRANSFERS_WALK_METERS = 1_200
private const val FAST_WALK_MAX_METERS = 1_500
private const val MAX_DIRECT_WALK_METERS = 2_000
private const val MAX_DIRECT_BIKE_METERS = 5_000
private const val MAX_SLOWER_DIRECT_WALK_METERS = 1_200
private const val MAX_SLOWER_DIRECT_BIKE_METERS = 2_000
private const val MAX_ACCESSIBLE_WALK_METERS = 1_200
private const val TIGHT_TRANSFER_SLACK_MIN = 1
private const val NEARBY_MAX_METERS = 500
private const val SIGNIFICANT_EXTRA_WALK_METERS = 500
private const val BROKEN_REPLACE_WINDOW_MIN = 15L
private const val WALK_METERS_PER_MIN_FALLBACK = 70
private const val ARRIVAL_SLACK_PER_TRANSFER_MIN = 10
private const val MAX_ARRIVAL_SLACK_MIN = 15
private const val MAX_EARLIER_DEPARTURE_MIN = 15L
private const val MAX_EARLIER_FOR_LATER_ARRIVAL_MIN = 10L
private const val SHORTEST_TRAVEL_SLACK_MIN = 5L
private const val LEAST_WALK_SIGNIFICANT_METERS = 250
private const val LEAST_WALK_SIGNIFICANT_MINUTES = 3L
private const val LEAST_WALK_ARRIVAL_SLACK_MIN = 15L
private const val LEAST_WALK_MAX_EARLIER_DEP_MIN = 15L
private const val LEAST_WALK_MAX_EARLIER_FOR_LATER_ARR_MIN = 10L

private fun JourneyLeg.estimatedWalkMeters(): Int =
    distanceMeters ?: streetMeters(from, to) ?: (durationMin.toInt().coerceAtLeast(0) * WALK_METERS_PER_MIN_FALLBACK)

private fun maxDirectMeters(mode: AccessMode, options: JourneyOptions): Int = when {
    mode != AccessMode.WALK -> MAX_DIRECT_BIKE_METERS
    options.accessibleJourney -> MAX_ACCESSIBLE_WALK_METERS
    else -> MAX_DIRECT_WALK_METERS
}

private fun shouldPruneShortHop(
    hop: JourneyLeg,
    directMeters: Int,
    directMin: Int,
    segmentDurationMin: Long,
    existingWalkMeters: Int,
    mode: AccessMode,
    options: JourneyOptions,
): Boolean {
    if (hop.mode == TransitMode.INTERCITY || hop.durationMin > MAX_WASTEFUL_HOP_MINUTES) return false
    if (hop.mode.isTrain && mode != AccessMode.WALK) return false
    val maxMeters = maxDirectMeters(mode, options)
    if (directMeters > maxMeters) return false
    if (options.stopsNearby && directMeters > NEARBY_MAX_METERS) return false
    if ((options.accessibleJourney || options.leastWalking) && mode == AccessMode.WALK && directMeters > existingWalkMeters) {
        return false
    }
    val tolerance = if (options.fewestTransfers) FEWEST_TRANSFERS_PRUNE_TOLERANCE_MIN else BASE_PRUNE_TOLERANCE_MIN
    if (directMin > segmentDurationMin + tolerance) return false
    val maxSlowerMeters = if (mode == AccessMode.WALK) MAX_SLOWER_DIRECT_WALK_METERS else MAX_SLOWER_DIRECT_BIKE_METERS
    if (directMin > segmentDurationMin && directMeters > maxSlowerMeters) return false
    val wastefulWalkRemains = existingWalkMeters >= directMeters / 2
    val fastLimit = if (mode == AccessMode.WALK) FAST_WALK_MAX_METERS else MAX_DIRECT_BIKE_METERS
    val clearlyFasterDirect = directMin <= segmentDurationMin - CLEAR_TIME_SAVING_MIN && directMeters <= fastLimit
    val fewestTransfersWalkOk = options.fewestTransfers &&
        (mode != AccessMode.WALK || directMeters <= MAX_FEWEST_TRANSFERS_WALK_METERS)
    return wastefulWalkRemains || clearlyFasterDirect || directMeters <= SHORT_DIRECT_WALK_METERS || fewestTransfersWalkOk
}

private fun Journey.withRecomputedFare(options: JourneyOptions): Journey {
    val rental = FareEstimator.rentalCents(this)
    val liveTrains = liveTrainFareCents
    return if (liveTrains != null && transitLegs.all { it.mode.isTrain }) {
        copy(
            fareCents = liveTrains + rental,
            fareIsEstimate = rental > 0,
            liveTrainFareCents = liveTrains.takeIf { rental > 0 },
        )
    } else {
        copy(fareCents = FareEstimator.estimateCents(this, options), fareIsEstimate = true)
    }
}

private fun Journey.pruneLastHop(options: JourneyOptions, time: LocalDateTime?, mode: TimeMode?): Journey? {
    if (to.isTransitStop || to.isBlank) return null
    val transitIndices = legs.indices.filter { legs[it].isTransit }
    if (transitIndices.size < 2) return null
    val prevIdx = transitIndices[transitIndices.size - 2]
    val lastIdx = transitIndices.last()
    val prevRide = legs[prevIdx]
    val lastRide = legs[lastIdx]
    val directMeters = streetMeters(prevRide.to, to) ?: return null
    val directMin = accessMinutes(directMeters, options.lastMile, options)
    val tailLegs = legs.subList(prevIdx + 1, legs.size)
    val tailDurationMin = Duration.between(prevRide.actualArrival, arrival).toMinutes()
    val existingWalkMeters = tailLegs.filterNot { it.isTransit }.sumOf { it.estimatedWalkMeters() }
    if (!shouldPruneShortHop(lastRide, directMeters, directMin, tailDurationMin, existingWalkMeters, options.lastMile, options)) {
        return null
    }
    val directLeg = accessLeg(
        id = "last-mile-${prevRide.tripId}",
        role = AccessRole.LAST_MILE,
        mode = options.lastMile,
        from = prevRide.to,
        to = to,
        departure = prevRide.plannedArrival,
        arrival = prevRide.plannedArrival.plusMinutes(directMin.toLong()),
        delayMin = prevRide.arrivalDelayMin,
        meters = directMeters,
    )
    if (mode == TimeMode.ARRIVE && time != null && !arrival.isAfter(time) && directLeg.actualArrival.isAfter(time)) {
        return null
    }
    return copy(legs = legs.subList(0, prevIdx + 1) + directLeg).withRecomputedFare(options)
}

private fun Journey.pruneFirstHop(options: JourneyOptions, time: LocalDateTime?, mode: TimeMode?): Journey? {
    if (from.isTransitStop || from.isBlank) return null
    val transitIndices = legs.indices.filter { legs[it].isTransit }
    if (transitIndices.size < 2) return null
    val firstIdx = transitIndices.first()
    val nextIdx = transitIndices[1]
    val firstRide = legs[firstIdx]
    val nextRide = legs[nextIdx]
    val directMeters = streetMeters(from, nextRide.from) ?: return null
    val directMin = accessMinutes(directMeters, options.firstMile, options)
    val headLegs = legs.subList(0, nextIdx)
    val headDurationMin = Duration.between(departure, nextRide.actualDeparture).toMinutes()
    val existingWalkMeters = headLegs.filterNot { it.isTransit }.sumOf { it.estimatedWalkMeters() }
    if (!shouldPruneShortHop(firstRide, directMeters, directMin, headDurationMin, existingWalkMeters, options.firstMile, options)) {
        return null
    }
    val directLeg = accessLeg(
        id = "first-mile-${nextRide.tripId}",
        role = AccessRole.FIRST_MILE,
        mode = options.firstMile,
        from = from,
        to = nextRide.from,
        departure = nextRide.plannedDeparture.minusMinutes(directMin.toLong()),
        arrival = nextRide.plannedDeparture,
        delayMin = nextRide.departureDelayMin,
        meters = directMeters,
    )
    if (mode == TimeMode.DEPART && time != null && !departure.isBefore(time.minusMinutes(1)) &&
        directLeg.actualDeparture.isBefore(time.minusMinutes(1))
    ) {
        return null
    }
    return copy(legs = listOf(directLeg) + legs.subList(nextIdx, legs.size)).withRecomputedFare(options)
}

/**
 * Replaces wasteful short first/last transit hops (such as a 2-minute bus ride followed by a 15-minute walk)
 * with a direct access leg when walking/cycling directly to or from the hub is faster or comparable.
 */
internal fun Journey.pruneWastefulAccessHops(
    options: JourneyOptions,
    time: LocalDateTime? = null,
    mode: TimeMode? = null,
): Journey {
    var current = this
    repeat(transitLegs.size) {
        val next = current.pruneLastHop(options, time, mode) ?: current.pruneFirstHop(options, time, mode) ?: return current
        current = next
    }
    return current
}

private data class TransitLegSignature(
    val mode: TransitMode,
    val vehicleKey: String,
    val fromKey: String,
    val toKey: String,
    val plannedDeparture: LocalDateTime,
    val plannedArrival: LocalDateTime,
)

private data class PrunedCandidate(val journey: Journey, val pruned: Boolean)

internal fun Journey.transitLegSignatures(): List<Any> =
    transitLegs.takeIf { it.isNotEmpty() }?.map { leg ->
        val vehicleKey = leg.trainNumber?.let { if (it.length == 6 && it.startsWith("30")) it.drop(2) else it }
            ?: normalizedLineKey(leg.lineName)
        TransitLegSignature(
            mode = leg.mode,
            vehicleKey = vehicleKey,
            fromKey = leg.from.name.stationNameKey(),
            toKey = leg.to.name.stationNameKey(),
            plannedDeparture = leg.plannedDeparture,
            plannedArrival = leg.plannedArrival,
        )
    } ?: listOf(id)

internal fun List<Journey>.pruneAndDeduplicateAccessHops(
    options: JourneyOptions,
    time: LocalDateTime? = null,
    mode: TimeMode? = null,
): List<Journey> {
    if (isEmpty()) return this
    val candidates = map { journey ->
        val pruned = journey.pruneWastefulAccessHops(options, time, mode)
        PrunedCandidate(journey = pruned, pruned = pruned !== journey)
    }
    return candidates
        .groupBy { it.journey.transitLegSignatures() }
        .values
        .map { group ->
            if (group.size == 1) {
                group.first().journey
            } else {
                group.minWith(
                    compareBy<PrunedCandidate> { it.pruned }
                        .thenBy { it.journey.fareIsEstimate }
                        .thenBy { it.journey.legs.none { leg -> leg.shape.isNotEmpty() } }
                        .thenBy { it.journey.arrival }
                        .thenByDescending { it.journey.departure },
                ).journey
            }
        }
}

private fun Journey.maxAccessMeters(): Int =
    listOfNotNull(firstMile, lastMile).maxOfOrNull { it.distanceMeters ?: 0 } ?: 0

internal fun Journey.totalWalkMeters(): Int =
    legs.filter { it.mode == TransitMode.WALK }.sumOf { it.estimatedWalkMeters() }

internal fun Journey.totalWalkMinutes(): Long =
    legs.filter { it.mode == TransitMode.WALK }.sumOf { it.durationMin.coerceAtLeast(0L) }

private fun Journey.plannedDurationMin(): Long =
    Duration.between(plannedDeparture, plannedArrival).toMinutes().coerceAtLeast(1L)

private val Journey.isUnviable: Boolean
    get() = isCancelled || hasMissedConnection

private val Journey.hasSevereDisruption: Boolean
    get() = disruptions.any { it.type.isSevere }

/**
 * Keeps routes close to the shortest planned travel time, while preserving delayed shortest routes
 * and any disrupted/rerouted trips so travellers are never left without options during disruptions.
 */
internal fun List<Journey>.filterShortestTravelTime(): List<Journey> {
    if (size < 2) return this
    val baseline = filterNot { it.isUnviable }.ifEmpty { this }
    val minPlannedMin = baseline.minOf { minOf(it.plannedDurationMin(), it.durationMin.coerceAtLeast(1L)) }
    val limit = minPlannedMin + SHORTEST_TRAVEL_SLACK_MIN
    return filter { journey ->
        val planned = journey.plannedDurationMin()
        val actual = journey.durationMin.coerceAtLeast(1L)
        // Credit only net in-ride/transfer delay overhead (arrival delayed more than departure),
        // not an equal shift of both departure and arrival on a genuinely slow route.
        val delayOverheadMin = journey.transitLegs.ifEmpty { journey.legs }
            .sumOf { (it.arrivalDelayMin - it.departureDelayMin).coerceAtLeast(0).toLong() }
        planned <= limit ||
            actual <= limit ||
            journey.disruptions.isNotEmpty() ||
            (delayOverheadMin > 0L && (actual - delayOverheadMin) <= limit)
    }.ifEmpty { this }
}

private fun Journey.strictlyDominates(
    candidate: Journey,
    stopsNearby: Boolean,
    leastWalking: Boolean,
): Boolean {
    if (hasSevereDisruption && !candidate.hasSevereDisruption) return false
    if (!hasRealTime && candidate.hasRealTime) return false
    val mySlack = minTransferSlackMin
    val candSlack = candidate.minTransferSlackMin
    if (mySlack != null && mySlack <= TIGHT_TRANSFER_SLACK_MIN &&
        (candSlack == null || candSlack > mySlack)
    ) {
        return false
    }
    if (firstTransitDepartureDelayMin > candidate.firstTransitDepartureDelayMin &&
        plannedDeparture.isBefore(candidate.plannedDeparture)
    ) {
        return false
    }
    if (departure.isBefore(candidate.departure) || arrival.isAfter(candidate.arrival)) return false
    if (transfers > candidate.transfers) return false
    if (stopsNearby && maxAccessMeters() > candidate.maxAccessMeters()) return false
    if (leastWalking && totalWalkMeters() > candidate.totalWalkMeters()) return false
    if (!leastWalking && totalWalkMeters() - candidate.totalWalkMeters() > SIGNIFICANT_EXTRA_WALK_METERS) return false
    return departure.isAfter(candidate.departure) ||
        arrival.isBefore(candidate.arrival) ||
        transfers < candidate.transfers
}

private fun Journey.replacesUnviable(broken: Journey): Boolean {
    val depDiff = Duration.between(broken.departure, departure).toMinutes()
    val arrDiff = Duration.between(broken.arrival, arrival).toMinutes()
    return depDiff >= -BROKEN_REPLACE_WINDOW_MIN && arrDiff <= BROKEN_REPLACE_WINDOW_MIN
}

internal fun List<Journey>.dropStrictlyDominated(
    stopsNearby: Boolean,
    leastWalking: Boolean = false,
): List<Journey> {
    if (size < 2) return this
    return filter { candidate ->
        none { other ->
            other !== candidate &&
                !other.isUnviable &&
                ((candidate.isUnviable && other.replacesUnviable(candidate)) ||
                    other.strictlyDominates(candidate, stopsNearby, leastWalking))
        }
    }.ifEmpty { this }
}

private fun Journey.outclassesForFewestTransfers(candidate: Journey, mode: TimeMode): Boolean {
    if (this === candidate || isUnviable || transfers >= candidate.transfers) return false
    if (hasSevereDisruption && !candidate.hasSevereDisruption) return false
    val saved = candidate.transfers - transfers
    val maxLaterArrival = (saved * ARRIVAL_SLACK_PER_TRANSFER_MIN).coerceAtMost(MAX_ARRIVAL_SLACK_MIN).toLong()
    val arrivalDiff = Duration.between(candidate.arrival, arrival).toMinutes()
    val departureDiff = Duration.between(candidate.departure, departure).toMinutes()
    return when (mode) {
        TimeMode.DEPART ->
            (arrivalDiff <= 0L && departureDiff >= -MAX_EARLIER_DEPARTURE_MIN) ||
                (arrivalDiff in 1L..maxLaterArrival && departureDiff >= -MAX_EARLIER_FOR_LATER_ARRIVAL_MIN)
        TimeMode.ARRIVE ->
            (departureDiff >= 0L && arrivalDiff <= maxLaterArrival) ||
                (departureDiff in -MAX_EARLIER_DEPARTURE_MIN..-1L && arrivalDiff in -maxLaterArrival..maxLaterArrival)
    }
}

/**
 * Drops itineraries with more transfers when another valid itinerary reaches the destination at the same
 * or a comparable time with strictly fewer transfers. Keeps chronological order.
 */
internal fun List<Journey>.preferFewestTransfers(mode: TimeMode): List<Journey> {
    if (size < 2) return this
    return filter { candidate ->
        none { better -> better.outclassesForFewestTransfers(candidate, mode) }
    }.ifEmpty { this }
}


private fun Journey.outclassesForLeastWalking(candidate: Journey, mode: TimeMode): Boolean {
    if (this === candidate || isUnviable) return false
    if (hasSevereDisruption && !candidate.hasSevereDisruption) return false
    val myMeters = totalWalkMeters()
    val candMeters = candidate.totalWalkMeters()
    val myMinutes = totalWalkMinutes()
    val candMinutes = candidate.totalWalkMinutes()
    val strictlyLessWalk = myMeters < candMeters || (myMeters == candMeters && myMinutes < candMinutes)
    if (!strictlyLessWalk) return false
    val savedMeters = candMeters - myMeters
    val savedMinutes = candMinutes - myMinutes
    val meaningfullyLessWalk = savedMeters > LEAST_WALK_SIGNIFICANT_METERS ||
        (savedMeters >= 0 && savedMinutes > LEAST_WALK_SIGNIFICANT_MINUTES)
    if (!meaningfullyLessWalk) return false
    val arrivalDiff = Duration.between(candidate.arrival, arrival).toMinutes()
    val departureDiff = Duration.between(candidate.departure, departure).toMinutes()
    return when (mode) {
        TimeMode.DEPART ->
            (arrivalDiff <= 0L && departureDiff >= -LEAST_WALK_MAX_EARLIER_DEP_MIN) ||
                (arrivalDiff in 1L..LEAST_WALK_ARRIVAL_SLACK_MIN && departureDiff >= -LEAST_WALK_MAX_EARLIER_FOR_LATER_ARR_MIN)
        TimeMode.ARRIVE ->
            (departureDiff >= 0L && arrivalDiff <= LEAST_WALK_ARRIVAL_SLACK_MIN) ||
                (departureDiff in -LEAST_WALK_MAX_EARLIER_DEP_MIN..-1L &&
                    arrivalDiff in -LEAST_WALK_ARRIVAL_SLACK_MIN..LEAST_WALK_ARRIVAL_SLACK_MIN)
    }
}

/**
 * Drops itineraries that require significantly more total walking when another valid itinerary
 * reaches the destination at the same or a comparable time with less walking.
 */
internal fun List<Journey>.preferLeastWalking(mode: TimeMode): List<Journey> {
    if (size < 2) return this
    return filter { candidate ->
        none { better -> better.outclassesForLeastWalking(candidate, mode) }
    }.ifEmpty { this }
}
