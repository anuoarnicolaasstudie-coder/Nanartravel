package nl.nanartravel.app.data.model

import java.time.LocalDateTime
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsCompositionDto
import nl.nanartravel.app.data.remote.NsJourneyResponse

/** A stop still to come on a train's run. */
data class UpcomingStop(
    val name: String,
    val plannedTime: LocalDateTime,
    val delayMin: Int,
    val platform: String?,
    val cancelled: Boolean,
)

/** What the board shows when a train departure is opened: where it stops next, and what kind of train it is. */
data class TrainDetails(
    val stops: List<UpcomingStop> = emptyList(),
    val carriages: Int? = null,
    val lengthMeters: Int? = null,
    val shortened: Boolean = false,
    /** NS codes such as WIFI, TOILET, STILTE, FIETS, TOEGANKELIJK. */
    val facilities: Set<String> = emptySet(),
    val bikeSpots: Int? = null,
) {
    companion object {
        /** Stops after [fromStationName] where the train stops. Passing stations are left out. */
        fun of(journey: NsJourneyResponse?, composition: NsCompositionDto?, fromStationName: String): TrainDetails {
            val all = journey?.payload?.stops.orEmpty()
            val here = all.indexOfFirst { it.stop?.name.equals(fromStationName, ignoreCase = true) }
            val stops = all.drop(here + 1)
                .filter { it.status == "STOP" || it.status == "DESTINATION" }
                .mapNotNull { stop ->
                    val event = stop.arrivals?.firstOrNull() ?: stop.departures?.firstOrNull() ?: return@mapNotNull null
                    val planned = NsApiMappers.parseDateTime(event.plannedTime) ?: return@mapNotNull null
                    val actual = NsApiMappers.parseDateTime(event.actualTime) ?: planned
                    UpcomingStop(
                        name = stop.stop?.name ?: return@mapNotNull null,
                        plannedTime = planned,
                        delayMin = java.time.Duration.between(planned, actual).toMinutes().toInt().coerceAtLeast(0),
                        platform = event.actualTrack ?: event.plannedTrack,
                        cancelled = event.cancelled == true,
                    )
                }
            val parts = composition?.materieeldelen.orEmpty()
            return TrainDetails(
                stops = stops,
                carriages = parts.size.takeIf { it > 0 },
                lengthMeters = composition?.lengteInMeters?.takeIf { it > 0 },
                shortened = composition?.ingekort == true,
                facilities = parts.flatMap { it.faciliteiten.orEmpty() }.toSet(),
                bikeSpots = parts.sumOf { it.zitplaatsen?.fietsplekken ?: 0 }.takeIf { it > 0 },
            )
        }
    }
}
