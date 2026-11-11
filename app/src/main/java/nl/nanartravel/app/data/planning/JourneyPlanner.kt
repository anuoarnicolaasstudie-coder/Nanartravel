package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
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

    private fun List<Journey>.prepared(time: LocalDateTime, mode: TimeMode, options: JourneyOptions): List<Journey> {
        val journeys = distinctBy { it.id }
            .map { it.withAccessLegs(options) }
            .filter { journey ->
                // The live API also returns trips around the requested time, on the wrong side of it too.
                when (mode) {
                    TimeMode.DEPART -> !journey.departure.isBefore(time.minusMinutes(1))
                    TimeMode.ARRIVE -> !journey.arrival.isAfter(time)
                }
            }
        return if (options.stopsNearby) preferNearbyStops(journeys) else journeys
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
        } else {
            null
        }
        return (whole ?: refreshedPerRide(journey, now))?.copy(id = journey.id)
    }

    /** One request per ride that has not arrived yet, from its own stop to its own stop. */
    private suspend fun refreshedPerRide(journey: Journey, now: LocalDateTime): Journey? {
        val answers = journey.transitLegs
            .filter { it.actualArrival.isAfter(now.minusMinutes(2)) }
            .flatMap { leg ->
                // A stop from a search is only known for one session.
                listOf(leg.from, leg.to).filter { transit.station(it.id) == null }.forEach(transit::registerDynamicStation)
                transit.fetchJourneys(leg.from.id, leg.to.id, leg.plannedDeparture.minusMinutes(1), TimeMode.DEPART)
            }
        return journey.withLiveRides(answers)
    }

    private fun List<Journey>.sameRidesAs(journey: Journey): Journey? {
        val firstRide = journey.transitLegs.firstOrNull() ?: return null
        val lastRide = journey.transitLegs.last()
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

    /** The next journeys after the last of [current], or nothing when the search finds no more. */
    fun later(current: List<Journey>, fromId: String, toId: String, options: JourneyOptions): List<Journey> {
        val last = current.lastOrNull() ?: return emptyList()
        var cursor = last.departure.plusMinutes(1)
        repeat(MAX_PAGE_ATTEMPTS) {
            val fresh = plan(fromId, toId, cursor, TimeMode.DEPART, options)
                .filter { candidate -> !candidate.departure.isBefore(last.departure) && current.none { it.id == candidate.id } }
            if (fresh.isNotEmpty()) return fresh
            // Empty because the answer is still on its way, not because nothing runs: looking further now would
            // start a request per step. The screen asks again when the answer is in.
            if (transit.isLoadingJourneys(fromId, toId, cursor, TimeMode.DEPART, options)) return emptyList()
            cursor = cursor.plusHours(PAGE_ATTEMPT_STEP_HOURS)
        }
        return emptyList()
    }

    /**
     * The journeys just before the first of [current], or nothing when the search finds no more. A search
     * returns only a few trips, so it looks back in a growing window: the smallest window with a result
     * gives the trips right next to the list, without a gap of skipped journeys.
     */
    fun earlier(current: List<Journey>, fromId: String, toId: String, options: JourneyOptions): List<Journey> {
        val first = current.firstOrNull() ?: return emptyList()
        var lookBackMinutes = FIRST_LOOK_BACK_MINUTES
        repeat(MAX_PAGE_ATTEMPTS) {
            val fresh = plan(fromId, toId, first.departure.minusMinutes(lookBackMinutes), TimeMode.DEPART, options)
                .filter { candidate -> candidate.departure.isBefore(first.departure) && current.none { it.id == candidate.id } }
            if (fresh.isNotEmpty()) return fresh.takeLast(EARLIER_PAGE_SIZE)
            val asked = first.departure.minusMinutes(lookBackMinutes)
            if (transit.isLoadingJourneys(fromId, toId, asked, TimeMode.DEPART, options)) return emptyList()
            lookBackMinutes *= 2
        }
        return emptyList()
    }

    private companion object {
        const val NEARBY_MAX_METERS = 500
        /** Enough to cross the night, when no service runs for several hours. */
        const val MAX_PAGE_ATTEMPTS = 5
        const val PAGE_ATTEMPT_STEP_HOURS = 2L
        const val FIRST_LOOK_BACK_MINUTES = 30L
        const val EARLIER_PAGE_SIZE = 4
    }
}
