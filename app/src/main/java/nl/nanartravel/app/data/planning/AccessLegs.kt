package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import kotlin.math.roundToInt
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.AccessRole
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
    val names = setOf(name.stationNameKey(), shortName.stationNameKey())
    if (other.name.stationNameKey() in names || other.shortName.stationNameKey() in names) return true
    val here = location ?: return false
    val there = other.location ?: return false
    return here.distanceMetersTo(there) <= SAME_PLACE_METERS
}

/**
 * Drops a walk at either end that stays inside the station the traveller asked for. A planner that gets a
 * station's coordinates routes to that exact point, which adds a walk from the platform into the building.
 */
fun List<JourneyLeg>.withoutWalksInsideStops(from: Station, to: Station): List<JourneyLeg> {
    if (none { it.isTransit }) return this
    val first = first()
    val last = last()
    val dropFirst = !first.isTransit && from.isTransitStop && first.to.isSamePlaceAs(from)
    val dropLast = !last.isTransit && to.isTransitStop && last.from.isSamePlaceAs(to)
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
    distanceMeters = meters,
    accessRole = role,
    accessMode = mode,
)

private fun JourneyLeg.asAccess(role: AccessRole, mode: AccessMode) = copy(accessRole = role, accessMode = mode)

private fun plannerMode(leg: JourneyLeg): AccessMode = if (leg.isBike) AccessMode.BIKE else AccessMode.WALK

private val JourneyLeg.isBike: Boolean get() = mode == TransitMode.BIKE

private fun Journey.firstMileLeg(raw: JourneyLeg?, options: JourneyOptions): JourneyLeg? {
    if (raw?.accessRole != null) return raw
    val role = AccessRole.FIRST_MILE
    // From a stop there is nothing to add. What is left is a real walk to another stop.
    if (from.isTransitStop) return raw?.asAccess(role, plannerMode(raw))
    val mode = options.firstMile
    if (raw != null && keepsPlannerTiming(mode, options)) return raw.asAccess(role, mode)
    val boarding = transitLegs.first()
    val meters = raw?.distanceMeters ?: streetMeters(from, boarding.from) ?: return raw?.asAccess(role, plannerMode(raw))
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
    )
}

private fun Journey.lastMileLeg(raw: JourneyLeg?, options: JourneyOptions): JourneyLeg? {
    if (raw?.accessRole != null) return raw
    val role = AccessRole.LAST_MILE
    // To a stop there is nothing to add. What is left is a real walk from another stop.
    if (to.isTransitStop) return raw?.asAccess(role, plannerMode(raw))
    val mode = options.lastMile
    if (raw != null && keepsPlannerTiming(mode, options)) return raw.asAccess(role, mode)
    val alighting = transitLegs.last()
    val meters = raw?.distanceMeters ?: streetMeters(alighting.to, to) ?: return raw?.asAccess(role, plannerMode(raw))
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
    )
}

/**
 * Prepares a journey for display: adds the stretch to or from an address or the GPS position, removes walks
 * inside a station the traveller asked for, and adds a fare. A journey between two stops gets no extra legs,
 * so [Journey.departure] and [Journey.arrival] are door-to-door only where there is a door.
 * Safe to call twice: legs that were prepared already keep their mode.
 */
fun Journey.withAccessLegs(options: JourneyOptions = JourneyOptions.Default): Journey {
    if (transitLegs.isEmpty()) return this
    val trimmed = legs.withoutWalksInsideStops(from, to)
    val rawFirst = trimmed.first().takeUnless { it.isTransit }
    val rawLast = trimmed.last().takeUnless { it.isTransit }
    val rides = trimmed.drop(if (rawFirst != null) 1 else 0).dropLast(if (rawLast != null) 1 else 0)
    val prepared = listOfNotNull(firstMileLeg(rawFirst, options)) + rides + listOfNotNull(lastMileLeg(rawLast, options))
    if (prepared == legs && fareCents != null &&
        (!fareIsEstimate || (options.travelClass == nl.nanartravel.app.data.model.TravelClass.SECOND && options.discount == nl.nanartravel.app.data.model.FareDiscount.NONE))
    ) return this
    val decorated = copy(legs = prepared)
    val liveFare = fareCents?.takeUnless { fareIsEstimate }
        ?: liveTrainFareCents?.takeIf { decorated.transitLegs.all { leg -> leg.mode.isTrain } }
    return if (liveFare != null) {
        val rental = FareEstimator.rentalCents(decorated)
        decorated.copy(
            fareCents = liveFare + rental,
            fareIsEstimate = rental > 0,
            liveTrainFareCents = liveFare.takeIf { rental > 0 && decorated.transitLegs.all { leg -> leg.mode.isTrain } }
                ?: decorated.liveTrainFareCents,
        )
    } else {
        decorated.copy(fareCents = FareEstimator.estimateCents(decorated, options), fareIsEstimate = true)
    }
}
