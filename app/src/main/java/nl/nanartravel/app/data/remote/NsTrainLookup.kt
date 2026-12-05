package nl.nanartravel.app.data.remote

import java.io.IOException
import kotlinx.coroutines.CancellationException
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.planning.NsTrainAnswer
import nl.nanartravel.app.data.planning.trainStretches

/**
 * Asks NS about the trains of routes that another planner made. One answer lists several trips, so routes in
 * departure order mostly reuse the previous one and a search costs a few requests rather than one per route.
 * Stops on network failure so an outage does not trigger repeated retries; skips single-stretch errors.
 */
internal suspend fun NsApiService.answersForTrainsOf(
    journeys: List<Journey>,
    index: NsStationIndex,
    stationLookup: (String) -> Station?,
    travelClass: String? = null,
    discount: String? = null,
): List<NsTrainAnswer> {
    val answers = mutableMapOf<Pair<String, String>, MutableList<NsTrainAnswer>>()
    val stretches = journeys.sortedBy { it.plannedDeparture }.flatMap { it.trainStretches() }
    for (stretch in stretches) {
        val fromCode = index.codeFor(stretch.first().from) ?: continue
        val toCode = index.codeFor(stretch.last().to) ?: continue
        val known = answers.getOrPut(fromCode to toCode) { mutableListOf() }
        if (known.any { it.knows(stretch) }) continue
        val answer = try {
            answerFor(stretch, fromCode, toCode, stationLookup, travelClass, discount)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            break
        } catch (_: Exception) {
            continue
        }
        known += answer
    }
    return answers.values.flatten()
}

private suspend fun NsApiService.answerFor(
    stretch: List<JourneyLeg>,
    fromCode: String,
    toCode: String,
    stationLookup: (String) -> Station?,
    travelClass: String?,
    discount: String?,
): NsTrainAnswer {
    val dt = NsApiMappers.formatQueryDateTime(stretch.first().plannedDeparture)
    val response = if (travelClass != null || discount != null) {
        getTripsWithOptions(
            fromCode = fromCode,
            toCode = toCode,
            dateTime = dt,
            travelClass = travelClass,
            discount = discount,
        )
    } else {
        getTrips(fromCode = fromCode, toCode = toCode, dateTime = dt)
    }
    val trips = response.trips.orEmpty()
    return NsTrainAnswer(
        trips = trips.mapNotNull { NsApiMappers.mapTrip(it, stretch.first().from, stretch.last().to, stationLookup) },
        cancelled = trips.flatMap(NsApiMappers::cancelledTrains),
    )
}
