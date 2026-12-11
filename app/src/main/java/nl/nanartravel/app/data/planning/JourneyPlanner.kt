package nl.nanartravel.app.data.planning

import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.util.nlNow

/**
 * Finds the journey in this list representing the same sequence of transit rides as [journey].
 * Prefers exact ride-by-ride matches ([isSameRideAs]) and falls back to matching ride count plus
 * first/last planned times, modes, and lines so unrelated routes cannot cross-match.
 */
fun List<Journey>.findSameRidesAs(journey: Journey): Journey? {
    val wanted = journey.transitLegs
    if (wanted.isEmpty()) return null
    firstOrNull { candidate ->
        val rides = candidate.transitLegs
        rides.size == wanted.size && rides.zip(wanted).all { (fresh, old) -> old.isSameRideAs(fresh) }
    }?.let { return it }
    val firstRide = wanted.first()
    val lastRide = wanted.last()
    return firstOrNull { candidate ->
        val rides = candidate.transitLegs
        rides.size == wanted.size &&
            rides.firstOrNull()?.let { f ->
                f.plannedDeparture == firstRide.plannedDeparture &&
                    f.mode == firstRide.mode &&
                    normalizedLineKey(f.lineName) == normalizedLineKey(firstRide.lineName)
            } == true &&
            rides.lastOrNull()?.let { l ->
                l.plannedArrival == lastRide.plannedArrival &&
                    l.mode == lastRide.mode &&
                    normalizedLineKey(l.lineName) == normalizedLineKey(lastRide.lineName)
            } == true
    }
}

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
        now: LocalDateTime = nlNow(),
    ): List<Journey> = transit.planJourneys(fromId, toId, time, mode, options).prepared(time, mode, options, now)

    /** [plan], but waits for fresh times instead of giving what is known now. For work without a screen. */
    suspend fun fetch(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions = JourneyOptions.Default,
        now: LocalDateTime = nlNow(),
    ): List<Journey> = transit.fetchJourneys(fromId, toId, time, mode, options).prepared(time, mode, options, now)

    /** Best next upcoming journey using the full optimization pipeline, preferring viable non-missed connections. */
    fun next(
        fromId: String,
        toId: String,
        now: LocalDateTime = nlNow(),
        options: JourneyOptions = JourneyOptions.Default,
    ): Journey? {
        val nowMin = now.truncatedTo(ChronoUnit.MINUTES)
        val candidates = plan(fromId, toId, now, TimeMode.DEPART, options, now = now)
            .filter { !it.isDeparted(now) && !it.departure.isBefore(nowMin) }
        return candidates.firstOrNull { !it.isCancelled && !it.hasMissedConnection } ?: candidates.firstOrNull()
    }

    /** [next], waiting for fresh network results through the full planning pipeline (for widgets & alerts). */
    suspend fun fetchNext(
        fromId: String,
        toId: String,
        now: LocalDateTime = nlNow(),
        options: JourneyOptions = JourneyOptions.Default,
    ): Journey? {
        val nowMin = now.truncatedTo(ChronoUnit.MINUTES)
        val candidates = fetch(fromId, toId, now, TimeMode.DEPART, options, now = now)
            .filter { !it.isDeparted(now) && !it.departure.isBefore(nowMin) }
        return candidates.firstOrNull { !it.isCancelled && !it.hasMissedConnection } ?: candidates.firstOrNull()
    }

    private fun List<Journey>.prepared(
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
        now: LocalDateTime,
    ): List<Journey> {
        val nearNow = abs(Duration.between(now, time).toMinutes()) <= NEAR_NOW_WINDOW_MINUTES
        val journeys = distinctBy { it.id }
            .map { it.withAccessLegs(options) }
            .pruneAndDeduplicateAccessHops(options, time, mode)
            .filter { journey ->
                // The live API also returns trips around the requested time, on the wrong side of it too.
                when (mode) {
                    TimeMode.DEPART -> {
                        val onRequestedSide = !journey.departure.isBefore(time.minusMinutes(1))
                        val stillBoardable = !nearNow || !journey.isDeparted(now)
                        onRequestedSide && stillBoardable
                    }
                    TimeMode.ARRIVE -> {
                        val onRequestedSide = !journey.arrival.isAfter(time)
                        val stillBoardable = !time.isAfter(now) || !journey.isDeparted(now)
                        onRequestedSide && stillBoardable
                    }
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
            .findSameRidesAs(journey)
    }

    /**
     * [refreshed], but waits for fresh times: for a notification, a background check or the refresh button. A journey
     * between two fixed places is first asked for as a whole (including early-departing and cancelled trips before
     * past-time filtering). One from or to the GPS position cannot be (the same search now starts where the traveller
     * is by now), and neither can one the search no longer returns: those are brought up to date ride by ride
     * ([withLiveRides]). The journey keeps its id either way.
     */
    suspend fun refreshedLive(
        journey: Journey,
        options: JourneyOptions = JourneyOptions.Default,
        now: LocalDateTime = nlNow(),
    ): Journey? {
        if (journey.transitLegs.isEmpty()) return null
        // By id as well: a stored journey may have lost the flag.
        val fixedEnds = listOf(journey.from, journey.to)
            .none { it.isCurrentLocation || it.id == Station.CURRENT_LOCATION_ID }
        val whole = if (fixedEnds) {
            transit.fetchJourneysForRefresh(
                journey.from.id,
                journey.to.id,
                journey.plannedDeparture.minusMinutes(REFRESH_LOOKBACK_MINUTES),
                TimeMode.DEPART,
                options,
            )
                .findSameRidesAs(journey)
                ?.withAccessLegs(options)
                ?.withPreservedDetailsFrom(journey)
        } else {
            null
        }
        return (whole ?: refreshedPerRide(journey, now))?.copy(id = journey.id)
    }

    /**
     * One request per ride that has not arrived yet, run in parallel. Rides absent from trip results
     * (e.g. cancelled or early-departed mid-trip) fall back to their origin stop's live departure board so
     * cancellations and early shifts propagate.
     */
    private suspend fun refreshedPerRide(journey: Journey, now: LocalDateTime): Journey? {
        val pending = journey.transitLegs.filter {
            it.actualArrival.isAfter(now.minusMinutes(2)) || it.plannedArrival.isAfter(now.minusMinutes(2))
        }
        if (pending.isEmpty()) return null
        val answers = coroutineScope {
            pending.map { leg ->
                async {
                    listOf(leg.from, leg.to).filter { transit.station(it.id) == null }.forEach(transit::registerDynamicStation)
                    transit.fetchJourneysForRefresh(
                        leg.from.id,
                        leg.to.id,
                        leg.plannedDeparture.minusMinutes(REFRESH_LOOKBACK_MINUTES),
                        TimeMode.DEPART,
                    )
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
                    transit.fetchDepartures(leg.from.id, leg.plannedDeparture.minusMinutes(BOARD_LOOKBACK_MINUTES), limit = 30)
                }
            }.awaitAll().flatten()
        }
        val base = fromTrips ?: journey
        return base.withLiveDepartures(boardDepartures) ?: fromTrips
    }

    private fun Journey.withPreservedDetailsFrom(previous: Journey): Journey {
        val prevTransit = previous.transitLegs
        val mergedLegs = legs.map { leg ->
            if (!leg.isTransit) {
                val prevAccess = previous.legs.firstOrNull {
                    !it.isTransit && it.accessRole != null && it.accessRole == leg.accessRole
                }
                return@map if (prevAccess != null && leg.shape.isEmpty() && prevAccess.shape.isNotEmpty()) {
                    leg.copy(shape = prevAccess.shape)
                } else {
                    leg
                }
            }
            val match = prevTransit.firstOrNull { it.isSameRideAs(leg) } ?: return@map leg
            leg.copy(
                shape = leg.shape.ifEmpty { match.shape },
                trainType = leg.trainType ?: match.trainType,
            )
        }
        return if (mergedLegs == legs) this else copy(legs = mergedLegs)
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
     * Looks back in a growing window so the smallest window with a result avoids skipping journeys, preferring
     * viable journeys over broken ones sorted to the end.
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
            if (fresh.isNotEmpty()) {
                val (broken, viable) = fresh.partition { it.isCancelled || it.hasMissedConnection }
                val picked = if (viable.isNotEmpty()) {
                    val chosenViable = viable.takeLast(EARLIER_PAGE_SIZE)
                    val extraBroken = broken.takeLast((EARLIER_PAGE_SIZE - chosenViable.size).coerceAtLeast(0))
                    chosenViable + extraBroken
                } else {
                    broken.takeLast(EARLIER_PAGE_SIZE)
                }
                return picked
            }
            if (transit.isLoadingJourneys(fromId, toId, asked, TimeMode.DEPART, options)) return emptyList()
            lookBackMinutes *= 2
        }
        return emptyList()
    }

    private companion object {
        const val NEARBY_MAX_METERS = 500
        const val NEAR_NOW_WINDOW_MINUTES = 2L
        const val REFRESH_LOOKBACK_MINUTES = 10L
        const val BOARD_LOOKBACK_MINUTES = 5L
        /** Enough to cross the night, when no service runs for several hours. */
        const val MAX_PAGE_ATTEMPTS = 5
        /** Progressive steps avoid skipping 2 hours when Transitous bucketing overlaps the previous page. */
        val LATER_STEP_MINUTES = longArrayOf(20L, 45L, 120L, 120L, 120L)
        const val FIRST_LOOK_BACK_MINUTES = 30L
        const val EARLIER_PAGE_SIZE = 4
    }
}
