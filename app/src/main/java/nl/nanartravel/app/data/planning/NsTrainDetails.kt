package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg

/** One run of a train: its number is only unique together with the time. */
data class TrainRun(val number: String, val plannedDeparture: LocalDateTime) {
    /** NS sometimes puts 30 before the number that Transitous has, as with 303941 for train 3941. */
    fun isSameAs(other: TrainRun): Boolean = plannedDeparture == other.plannedDeparture &&
        (number == other.number || number == "30${other.number}" || other.number == "30$number")
}

private val JourneyLeg.run: TrainRun?
    get() = trainNumber?.let { TrainRun(it, plannedDeparture) }

/** NS may ride the same train further: then its arrival is another station's, and not to be copied. */
private fun JourneyLeg.withDetailsOf(ns: JourneyLeg): JourneyLeg {
    val sameEnd = ns.plannedArrival == plannedArrival
    return copy(
        mode = ns.mode,
        operator = ns.operator,
        operatorName = ns.operatorName,
        lineName = ns.lineName,
        crowd = ns.crowd,
        connectionMissed = ns.connectionMissed,
        cancelled = ns.cancelled || cancelled,
        departureDelayMin = ns.departureDelayMin,
        departurePlatform = ns.departurePlatform ?: departurePlatform,
        plannedDeparturePlatform = ns.plannedDeparturePlatform ?: plannedDeparturePlatform,
        arrivalDelayMin = if (sameEnd) ns.arrivalDelayMin else arrivalDelayMin,
        arrivalPlatform = ns.arrivalPlatform?.takeIf { sameEnd } ?: arrivalPlatform,
        plannedArrivalPlatform = ns.plannedArrivalPlatform?.takeIf { sameEnd } ?: plannedArrivalPlatform,
        trainType = ns.trainType ?: trainType,
        isRealTime = ns.isRealTime,
    )
}

private fun JourneyLeg.isSameTrainAs(other: JourneyLeg): Boolean {
    val mine = run ?: return false
    val theirs = other.run ?: return false
    return mine.isSameAs(theirs)
}

/** What NS says about the trains between two stations around one moment. */
internal data class NsTrainAnswer(val trips: List<Journey>, val cancelled: List<TrainRun> = emptyList()) {
    private val legs: List<JourneyLeg> = trips.flatMap { it.transitLegs }

    fun legFor(leg: JourneyLeg): JourneyLeg? = legs.firstOrNull { it.isSameTrainAs(leg) }

    /** The NS trip that takes exactly these trains, and only that one has a price for them. */
    fun tripWith(stretch: List<JourneyLeg>): Journey? = trips.firstOrNull { trip ->
        trip.transitLegs.size == stretch.size &&
            trip.transitLegs.zip(stretch).all { (ns, mine) -> ns.isSameTrainAs(mine) }
    }

    fun hasCancelled(leg: JourneyLeg): Boolean {
        val run = leg.run ?: return false
        return cancelled.any { it.isSameAs(run) }
    }

    fun knows(stretch: List<JourneyLeg>): Boolean = stretch.all { legFor(it) != null || hasCancelled(it) }
}

/**
 * The trains that follow each other without another vehicle in between. Each stretch is one question to NS and
 * one train ticket, as NS only plans between stations and refuses a GPS position or address.
 */
internal fun Journey.trainStretches(): List<List<JourneyLeg>> {
    val stretches = mutableListOf<MutableList<JourneyLeg>>()
    var open = false
    transitLegs.forEach { leg ->
        if (leg.mode.isTrain && leg.trainNumber != null) {
            if (!open) stretches += mutableListOf<JourneyLeg>()
            stretches.last() += leg
            open = true
        } else {
            open = false
        }
    }
    return stretches
}

/**
 * Adds what NS knows to the trains of a route planned elsewhere: crowd, platforms, delays and the real type of
 * train. Returns null when NS has called off one of the trains unless [keepCancelled] is true (used during live
 * refresh so cancelled saved/active journeys surface as cancelled instead of disappearing). Also shifts adjacent
 * first/last-mile access walks to stay in sync with NS train delays.
 */
internal fun Journey.withNsTrains(
    answers: List<NsTrainAnswer>,
    keepCancelled: Boolean = false,
): Journey? {
    if (answers.isEmpty()) return this
    val stretches = trainStretches()
    val hasCancelledTrain = stretches.flatten().any { leg -> answers.any { it.hasCancelled(leg) } }
    if (hasCancelledTrain && !keepCancelled) return null
    val detailed = legs.map { leg ->
        val cancelledByNs = answers.any { it.hasCancelled(leg) }
        val enriched = answers.firstNotNullOfOrNull { it.legFor(leg) }?.let(leg::withDetailsOf) ?: leg
        if (cancelledByNs) enriched.copy(cancelled = true) else enriched
    }
    val fares = stretches.map { stretch ->
        answers.firstNotNullOfOrNull { it.tripWith(stretch) }?.takeUnless { it.fareIsEstimate }?.fareCents
    }
    val everyTrainPriced = fares.isNotEmpty() && null !in fares &&
        stretches.sumOf { it.size } == transitLegs.count { it.mode.isTrain }
    val trainFare = fares.filterNotNull().sum().takeIf { everyTrainPriced }
    val updated = when {
        trainFare == null -> copy(legs = detailed)
        transitLegs.all { it.mode.isTrain } -> copy(legs = detailed, fareCents = trainFare, fareIsEstimate = false)
        else -> copy(legs = detailed, liveTrainFareCents = trainFare)
    }
    return updated.syncAccessLegDelays(includeUnmarkedAccess = true)
}
