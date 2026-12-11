package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import kotlin.math.roundToInt
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.model.stationNameKey

private const val ACCESSIBLE_WALK_METERS_PER_MINUTE = 50

/** Two named stops this close are one and the same transfer point, like a station and its bus platforms. */
private const val SAME_PLACE_METERS = 200.0

/** Maximum distance for dropping an internal walk inside a requested stop when stop names differ. */
private const val SAME_STOP_INSIDE_METERS = 80.0

/** Sanity bound when matching two stations by normalized full name with known coordinates. */
private const val SAME_NAME_MAX_METERS = 1_000.0

/** Streets are longer than the straight line between two points. */
private const val STREET_ROUTE_FACTOR = 1.2

internal fun accessMinutes(meters: Int, mode: AccessMode, options: JourneyOptions): Int {
    val pace = when {
        mode == AccessMode.WALK && options.accessibleJourney -> ACCESSIBLE_WALK_METERS_PER_MINUTE
        mode == AccessMode.WALK -> options.walkingSpeed.metersPerMinute
        else -> mode.metersPerMinute
    }
    return (meters / pace.toFloat()).roundToInt().coerceAtLeast(1) + mode.handlingMinutes
}

internal fun Station.isSamePlaceAs(other: Station): Boolean {
    if (id.equals(other.id, ignoreCase = true)) return true
    if (!stopCode.isNullOrBlank() && stopCode.equals(other.stopCode, ignoreCase = true)) return true
    val here = location
    val there = other.location
    val distance = if (here != null && there != null) here.distanceMetersTo(there) else null
    if (distance != null && distance <= SAME_PLACE_METERS) return true
    val fullNameKey = name.stationNameKey()
    if (fullNameKey.isNotEmpty() && fullNameKey == other.name.stationNameKey()) {
        return distance == null || distance <= SAME_NAME_MAX_METERS
    }
    return false
}

/**
 * Tighter check for [withoutWalksInsideStops]: drops internal platform-to-building walks for the exact same stop
 * (matching id/stopCode/full name within 1 km, or <= 80 m), while keeping real 150-200 m walks between a train
 * concourse and an adjacent bus/tram hub visible.
 */
private fun Station.isInsideSameStopAs(other: Station): Boolean {
    if (id.equals(other.id, ignoreCase = true)) return true
    if (!stopCode.isNullOrBlank() && stopCode.equals(other.stopCode, ignoreCase = true)) return true
    val here = location
    val there = other.location
    val distance = if (here != null && there != null) here.distanceMetersTo(there) else null
    val fullNameKey = name.stationNameKey()
    if (fullNameKey.isNotEmpty() && fullNameKey == other.name.stationNameKey()) {
        return distance == null || distance <= SAME_NAME_MAX_METERS
    }
    return distance != null && distance <= SAME_STOP_INSIDE_METERS
}

/**
 * Drops a walk at either end that stays inside the station the traveller asked for. A planner that gets a
 * station's coordinates routes to that exact point, which adds a walk from the platform into the building.
 */
fun List<JourneyLeg>.withoutWalksInsideStops(from: Station, to: Station): List<JourneyLeg> {
    if (none { it.isTransit }) return this
    val first = first()
    val last = last()
    val dropFirst = !first.isTransit && from.isTransitStop && first.to.isInsideSameStopAs(from)
    val dropLast = !last.isTransit && to.isTransitStop && last.from.isInsideSameStopAs(to)
    return drop(if (dropFirst) 1 else 0).dropLast(if (dropLast) 1 else 0)
}

internal fun streetMeters(a: Station, b: Station): Int? {
    val here = a.location ?: return null
    val there = b.location ?: return null
    return (here.distanceMetersTo(there) * STREET_ROUTE_FACTOR).roundToInt().coerceAtLeast(50)
}

/** A planner's own walking time beats an estimate, unless the traveller walks slower or faster than usual. */
private fun keepsPlannerTiming(mode: AccessMode, options: JourneyOptions): Boolean =
    mode == AccessMode.WALK && !options.accessibleJourney && options.walkingSpeed == WalkingSpeed.NORMAL

internal fun accessLeg(
    id: String,
    role: AccessRole,
    mode: AccessMode,
    from: Station,
    to: Station,
    departure: LocalDateTime,
    arrival: LocalDateTime,
    delayMin: Int,
    meters: Int,
    shape: List<GeoPoint> = emptyList(),
) = JourneyLeg(
    tripId = id,
    mode = mode.legMode,
    operator = null,
    lineName = mode.labelNl,
    direction = to.shortName,
    from = from,
    to = to,
    plannedDeparture = departure,
    plannedArrival = arrival,
    departureDelayMin = delayMin,
    arrivalDelayMin = delayMin,
    shape = shape,
    distanceMeters = meters,
    accessRole = role,
    accessMode = mode,
)

private fun JourneyLeg.asAccess(role: AccessRole, mode: AccessMode) = copy(accessRole = role, accessMode = mode)

private fun plannerMode(leg: JourneyLeg): AccessMode = if (leg.isBike) AccessMode.BIKE else AccessMode.WALK

private val JourneyLeg.isBike: Boolean get() = mode == TransitMode.BIKE

/** True when an already-prepared access leg should be rebuilt because explicit non-default options changed it. */
private fun shouldRebuildPreparedAccess(raw: JourneyLeg, mode: AccessMode, options: JourneyOptions): Boolean {
    if (options == JourneyOptions.Default) return false
    if (raw.accessMode != mode) return true
    return mode == AccessMode.WALK && !keepsPlannerTiming(mode, options)
}

private fun Journey.firstMileLeg(raw: JourneyLeg?, options: JourneyOptions): JourneyLeg? {
    val role = AccessRole.FIRST_MILE
    if (raw?.accessRole != null && !shouldRebuildPreparedAccess(raw, options.firstMile, options)) return raw
    // From a stop there is nothing to add. What is left is a real walk to another stop.
    if (from.isTransitStop) return raw?.asAccess(role, plannerMode(raw))
    val mode = options.firstMile
    if (raw != null && raw.accessRole == null && keepsPlannerTiming(mode, options)) return raw.asAccess(role, mode)
    if (raw != null && raw.accessRole == null && raw.isBike && mode == AccessMode.BIKE) return raw.asAccess(role, mode)
    val boarding = transitLegs.first()
    val meters = raw?.distanceMeters ?: streetMeters(from, boarding.from) ?: return raw?.asAccess(role, plannerMode(raw))
    val preservedShape = if (raw != null && raw.mode == mode.legMode) raw.shape else emptyList()
    return accessLeg(
        id = "first-mile-${boarding.tripId}",
        role = role,
        mode = mode,
        from = from,
        to = boarding.from,
        departure = boarding.plannedDeparture.minusMinutes(accessMinutes(meters, mode, options).toLong()),
        arrival = boarding.plannedDeparture,
        delayMin = boarding.departureDelayMin,
        meters = meters,
        shape = preservedShape,
    )
}

private fun Journey.lastMileLeg(raw: JourneyLeg?, options: JourneyOptions): JourneyLeg? {
    val role = AccessRole.LAST_MILE
    if (raw?.accessRole != null && !shouldRebuildPreparedAccess(raw, options.lastMile, options)) return raw
    // To a stop there is nothing to add. What is left is a real walk from another stop.
    if (to.isTransitStop) return raw?.asAccess(role, plannerMode(raw))
    val mode = options.lastMile
    if (raw != null && raw.accessRole == null && keepsPlannerTiming(mode, options)) return raw.asAccess(role, mode)
    if (raw != null && raw.accessRole == null && raw.isBike && mode == AccessMode.BIKE) return raw.asAccess(role, mode)
    val alighting = transitLegs.last()
    val meters = raw?.distanceMeters ?: streetMeters(alighting.to, to) ?: return raw?.asAccess(role, plannerMode(raw))
    val preservedShape = if (raw != null && raw.mode == mode.legMode) raw.shape else emptyList()
    return accessLeg(
        id = "last-mile-${alighting.tripId}",
        role = role,
        mode = mode,
        from = alighting.to,
        to = to,
        departure = alighting.plannedArrival,
        arrival = alighting.plannedArrival.plusMinutes(accessMinutes(meters, mode, options).toLong()),
        delayMin = alighting.arrivalDelayMin,
        meters = meters,
        shape = preservedShape,
    )
}

/**
 * Prepares a journey for display: adds the stretch to or from an address or the GPS position, removes walks
 * inside a station the traveller asked for, synchronizes access-leg delays with live transit timing, and adds a fare.
 * A journey between two stops gets no extra legs, so [Journey.departure] and [Journey.arrival] are door-to-door
 * only where there is a door. Safe to call twice: calling again with default options keeps the chosen mode and fare.
 */
fun Journey.withAccessLegs(options: JourneyOptions = JourneyOptions.Default): Journey {
    if (transitLegs.isEmpty()) return this
    val trimmed = legs.withoutWalksInsideStops(from, to)
    val rawFirst = trimmed.first().takeUnless { it.isTransit }
    val rawLast = trimmed.last().takeUnless { it.isTransit }
    val rides = trimmed.drop(if (rawFirst != null) 1 else 0).dropLast(if (rawLast != null) 1 else 0)
    val prepared = listOfNotNull(firstMileLeg(rawFirst, options)) + rides + listOfNotNull(lastMileLeg(rawLast, options))
    val decorated = (if (prepared == legs) this else copy(legs = prepared)).syncAccessLegDelays()
    val liveFare = fareCents?.takeUnless { fareIsEstimate }
        ?: liveTrainFareCents?.takeIf { decorated.transitLegs.all { leg -> leg.mode.isTrain } }
    return if (liveFare != null) {
        val rental = FareEstimator.rentalCents(decorated)
        val expectedFare = liveFare + rental
        val expectedEstimate = rental > 0
        val expectedLiveTrainFare = liveFare.takeIf { rental > 0 && decorated.transitLegs.all { leg -> leg.mode.isTrain } }
            ?: decorated.liveTrainFareCents
        if (decorated.legs == legs &&
            fareCents == expectedFare &&
            fareIsEstimate == expectedEstimate &&
            liveTrainFareCents == expectedLiveTrainFare
        ) {
            this
        } else {
            decorated.copy(
                fareCents = expectedFare,
                fareIsEstimate = expectedEstimate,
                liveTrainFareCents = expectedLiveTrainFare,
            )
        }
    } else {
        val expectedFare = FareEstimator.estimateCents(decorated, options)
        if (decorated.legs == legs && fareCents == expectedFare && fareIsEstimate) {
            this
        } else {
            decorated.copy(fareCents = expectedFare, fareIsEstimate = true)
        }
    }
}
