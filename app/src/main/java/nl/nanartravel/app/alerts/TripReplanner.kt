package nl.nanartravel.app.alerts

import java.time.LocalDateTime
import kotlinx.coroutines.withTimeoutOrNull
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.isSameRideAs
import nl.nanartravel.app.ui.i18n.stringsFor

/**
 * The trip to take after a missed ride: from where the traveller is now, or, when a late ride cost the connection, from
 * the stop that ride is heading to. Through the same planner as a search, with real data only. Null without an answer
 * in time, and the notification then points to the planner instead.
 */
internal object TripReplanner {
    private const val TIMEOUT_MS = 12_000L

    suspend fun alternative(
        journey: Journey,
        miss: MissedRide,
        position: GeoPoint,
        now: LocalDateTime,
        container: AppContainer,
    ): Journey? = withTimeoutOrNull(TIMEOUT_MS) {
        val transit = container.transit
        // By ride match (or tripId): after a refresh the journey holds a newer copy of the same ride.
        val missIndex = journey.transitLegs.indexOfFirst { it.isSameRideAs(miss.leg) || it.tripId == miss.leg.tripId }
        val previous = journey.transitLegs.getOrNull(missIndex - 1)
        val (origin, at) = if (miss.kind == MissKind.ON_PREVIOUS_RIDE && previous != null) {
            previous.to to maxOf(now, previous.actualArrival)
        } else {
            here(position, container) to now
        }
        listOf(origin, journey.to).filter { transit.station(it.id) == null || it.isCurrentLocation }
            .forEach(transit::registerDynamicStation)
        transit.expireJourneys()
        val options = JourneyOptions(walkingSpeed = container.settings.defaultWalkingSpeed.value)
        val candidates = container.planner.fetch(origin.id, journey.to.id, at, TimeMode.DEPART, options, now = now)
            .filter { candidate ->
                // Not the ride that was just missed, and nothing that has left already.
                candidate.transitLegs.none { it.isSameRideAs(miss.leg) || it.tripId == miss.leg.tripId } &&
                    !candidate.isDeparted(now) &&
                    !candidate.departure.isBefore(now)
            }
        candidates.firstOrNull { !it.isCancelled && !it.hasMissedConnection } ?: candidates.firstOrNull()
    }

    private fun here(position: GeoPoint, container: AppContainer): Station {
        val label = stringsFor(container.settings.language.value).currentLocation
        return Station(
            id = Station.CURRENT_LOCATION_ID,
            name = label,
            shortName = label,
            location = position,
            isCurrentLocation = true,
        )
    }
}
