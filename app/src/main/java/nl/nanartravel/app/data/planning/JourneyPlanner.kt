package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.repository.TransitRepository

/**
 * Planning on top of a [TransitRepository]: prepares each journey for display (see [withAccessLegs]),
 * applies the options the search itself cannot, and pages to earlier and later journeys.
 */
class JourneyPlanner(private val transit: TransitRepository) {

    fun plan(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions = JourneyOptions.Default,
    ): List<Journey> = transit.planJourneys(fromId, toId, time, mode, options).prepared(time, mode, options)

    /** [plan], but waits for fresh times instead of giving what is known now. For work without a screen. */
    suspend fun fetch(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions = JourneyOptions.Default,
    ): List<Journey> = transit.fetchJourneys(fromId, toId, time, mode, options).prepared(time, mode, options)

    /** Best next upcoming journey using the full optimization pipeline, preferring viable non-missed connections. */
    fun next(
        fromId: String,
        toId: String,
        now: LocalDateTime,
        options: JourneyOptions = JourneyOptions.Default,
    ): Journey? {
        val candidates = plan(fromId, toId, now, TimeMode.DEPART, options).filter { !it.departure.isBefore(now) }
        return candidates.firstOrNull { !it.isCancelled && !it.hasMissedConnection } ?: candidates.firstOrNull()
    }

    private fun List<Journey>.prepared(time: LocalDateTime, mode: TimeMode, options: JourneyOptions): List<Journey> {
        val journeys = distinctBy { it.id }
            .map { it.withAccessLegs(options) }
            .pruneAndDeduplicateAccessHops(options, time, mode)
            .filter { journey ->
                // The live API also returns trips around the requested time, on the wrong side of it too.
                when (mode) {
                    TimeMode.DEPART -> !journey.departure.isBefore(time.minusMinutes(1))
                    TimeMode.ARRIVE -> !journey.arrival.isAfter(time)
                }
            }
        val nearby = if (options.stopsNearby) preferNearbyStops(journeys) else journeys
        val shortest = if (options.shortestTravelTime) nearby.filterShortestTravelTime() else nearby
        val optimal = shortest.dropStrictlyDominated(options.stopsNearby, options.leastWalking)
        val lowWalk = if (options.leastWalking) optimal.preferLeastWalking(mode) else optimal
        val ranked = if (options.fewestTransfers) lowWalk.preferFewestTransfers(mode) else lowWalk
        return ranked.sortedWith(
            compareBy<Journey> { it.isCancelled || it.hasMissedConnection }
                .thenBy { it.departure }
                .thenBy { if (options.leastWalking) it.totalWalkMeters() else 0 }
                .thenBy { it.arrival }
                .thenBy { it.transfers },
        )
    }

    /**
     * The same journey as it stands now, for a saved trip whose delays and platforms may have changed. Null when the
     * search no longer returns it: that can mean several things, so the caller keeps what it had.
     */
    fun refreshed(journey: Journey, options: JourneyOptions = JourneyOptions.Default): Journey? {
        if (journey.transitLegs.isEmpty()) return null
        return plan(journey.from.id, journey.to.id, journey.plannedDeparture.minusMinutes(1), TimeMode.DEPART, options)
            .sameRidesAs(journey)
    }

    /**
     * [refreshed], but waits for fresh times: for a notification, a background check or the refresh button. A journey
     * between two fixed places is first asked for as a whole. One from or to the GPS position cannot be (the same
     * search now starts where the traveller is by now), and neither can one the search no longer returns: those are
     * brought up to date ride by ride ([withLiveRides]). The journey keeps its id either way.
     */
    suspend fun refreshedLive(
        journey: Journey,
        options: JourneyOptions = JourneyOptions.Default,
        now: LocalDateTime = LocalDateTime.now(),
    ): Journey? {
        if (journey.transitLegs.isEmpty()) return null
        // By id as well: a stored journey may have lost the flag.
        val fixedEnds = listOf(journey.from, journey.to)
            .none { it.isCurrentLocation || it.id == Station.CURRENT_LOCATION_ID }
        val whole = if (fixedEnds) {
            fetch(journey.from.id, journey.to.id, journey.plannedDeparture.minusMinutes(1), TimeMode.DEPART, options)
                .sameRidesAs(journey)
                ?.withPreservedDetailsFrom(journey)
        } else {
            null
        }
        return (whole ?: refreshedPerRide(journey, now))?.copy(id = journey.id)
    }

    /**
     * One request per ride that has not arrived yet, run in parallel. Rides absent from trip results
     * (e.g. cancelled mid-trip) fall back to their origin stop's live departure board so cancellations propagate.
     */
    private suspend fun refreshedPerRide(journey: Journey, now: LocalDateTime): Journey? {
        val pending = journey.transitLegs.filter { it.actualArrival.isAfter(now.minusMinutes(2)) }
        if (pending.isEmpty()) return null
        val answers = coroutineScope {
            pending.map { leg ->
                async {
                    listOf(leg.from, leg.to).filter { transit.station(it.id) == null }.forEach(transit::registerDynamicStation)
                    transit.fetchJourneys(leg.from.id, leg.to.id, leg.plannedDeparture.minusMinutes(1), TimeMode.DEPART)
                }
            }.awaitAll().flatten()
        }
        val fromTrips = journey.withLiveRides(answers)
        val freshRideLegs = answers.flatMap { it.transitLegs }
        val unmatched = pending.filter { leg -> freshRideLegs.none { leg.isSameRideAs(it) } }
        if (unmatched.isEmpty()) return fromTrips
        val boardDepartures = coroutineScope {
            unmatched.map { leg ->
                async {
                    if (transit.station(leg.from.id) == null) transit.registerDynamicStation(leg.from)
                    transit.fetchDepartures(leg.from.id, leg.plannedDeparture.minusMinutes(2), limit = 30)
                }
            }.awaitAll().flatten()
        }
        val base = fromTrips ?: journey
        return base.withLiveDepartures(boardDepartures) ?: fromTrips
    }

    private fun Journey.withPreservedDetailsFrom(previous: Journey): Journey {
        val prevTransit = previous.transitLegs
        val mergedLegs = legs.map { leg ->
            if (!leg.isTransit) return@map leg
            val match = prevTransit.firstOrNull { it.isSameRideAs(leg) } ?: return@map leg
            leg.copy(
                shape = leg.shape.ifEmpty { match.shape },
                trainType = leg.trainType ?: match.trainType,
            )
        }
        return if (mergedLegs == legs) this else copy(legs = mergedLegs)
    }

    private fun List<Journey>.sameRidesAs(journey: Journey): Journey? {
        val wanted = journey.transitLegs
        if (wanted.isEmpty()) return null
        firstOrNull { candidate ->
            val rides = candidate.transitLegs
            rides.size == wanted.size && rides.zip(wanted).all { (fresh, old) -> old.isSameRideAs(fresh) }
        }?.let { return it }
        val firstRide = wanted.first()
        val lastRide = wanted.last()
        return firstOrNull { candidate ->
            candidate.transitLegs.firstOrNull()?.plannedDeparture == firstRide.plannedDeparture &&
                candidate.transitLegs.lastOrNull()?.plannedArrival == lastRide.plannedArrival
        }
    }

    /** "Haltes dichtbij": keeps journeys with a short stretch at both ends, when there are any. */
    private fun preferNearbyStops(journeys: List<Journey>): List<Journey> =
        journeys
            .filter { journey ->
                listOfNotNull(journey.firstMile, journey.lastMile).all { (it.distanceMeters ?: 0) <= NEARBY_MAX_METERS }
            }
            .ifEmpty { journeys }

    /** The next journeys after the chronologically latest departure of [current], or nothing when no more run. */
    fun later(current: List<Journey>, fromId: String, toId: String, options: JourneyOptions): List<Journey> {
        val last = current.maxByOrNull { it.departure } ?: return emptyList()
        val existingIds = current.mapTo(HashSet()) { it.id }
        val existingSigs = current.mapTo(HashSet()) { it.transitLegSignatures() }
        var cursor = last.departure.plusMinutes(1)
        for (attemptIndex in LATER_STEP_MINUTES.indices) {
            val fresh = plan(fromId, toId, cursor, TimeMode.DEPART, options)
                .filter { candidate ->
                    !candidate.departure.isBefore(last.departure) &&
                        candidate.id !in existingIds &&
                        candidate.transitLegSignatures() !in existingSigs
                }
            if (fresh.isNotEmpty()) return fresh
            // Empty because the answer is still on its way, not because nothing runs: looking further now would
            // start a request per step. The screen asks again when the answer is in.
            if (transit.isLoadingJourneys(fromId, toId, cursor, TimeMode.DEPART, options)) return emptyList()
            cursor = cursor.plusMinutes(LATER_STEP_MINUTES[attemptIndex])
        }
        return emptyList()
    }

    /**
     * The journeys just before the chronologically earliest departure of [current], or nothing when no more run.
     * Looks back in a growing window so the smallest window with a result avoids skipping journeys.
     */
    fun earlier(current: List<Journey>, fromId: String, toId: String, options: JourneyOptions): List<Journey> {
        val first = current.minByOrNull { it.departure } ?: return emptyList()
        val existingIds = current.mapTo(HashSet()) { it.id }
        val existingSigs = current.mapTo(HashSet()) { it.transitLegSignatures() }
        var lookBackMinutes = FIRST_LOOK_BACK_MINUTES
        repeat(MAX_PAGE_ATTEMPTS) {
            val asked = first.departure.minusMinutes(lookBackMinutes)
            val fresh = plan(fromId, toId, asked, TimeMode.DEPART, options)
                .filter { candidate ->
                    candidate.departure.isBefore(first.departure) &&
                        candidate.id !in existingIds &&
                        candidate.transitLegSignatures() !in existingSigs
                }
            if (fresh.isNotEmpty()) return fresh.takeLast(EARLIER_PAGE_SIZE)
            if (transit.isLoadingJourneys(fromId, toId, asked, TimeMode.DEPART, options)) return emptyList()
            lookBackMinutes *= 2
        }
        return emptyList()
    }

    private companion object {
        const val NEARBY_MAX_METERS = 500
        /** Enough to cross the night, when no service runs for several hours. */
        const val MAX_PAGE_ATTEMPTS = 5
        /** Progressive steps avoid skipping 2 hours when Transitous bucketing overlaps the previous page. */
        val LATER_STEP_MINUTES = longArrayOf(20L, 45L, 120L, 120L, 120L)
        const val FIRST_LOOK_BACK_MINUTES = 30L
        const val EARLIER_PAGE_SIZE = 4
    }
}
