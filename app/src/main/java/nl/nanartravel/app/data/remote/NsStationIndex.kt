package nl.nanartravel.app.data.remote

import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.stationNameKey

/**
 * Finds the NS code of a train station that came from another source, so it gets NS's own departures, journeys
 * and service messages. By name first, which the two sources share, and else by position.
 */
internal class NsStationIndex(stations: List<NsStationDto>) {
    private val dutchStations = stations.filter { it.land == "NL" && !it.code.isNullOrBlank() }

    private val codeByName: Map<String, String> = buildMap {
        // Short names and synonyms never replace another station's real name.
        dutchStations.forEach { station ->
            (listOfNotNull(station.namen?.kort) + station.synoniemen.orEmpty()).forEach { name ->
                put(name.stationNameKey(), station.code.orEmpty())
            }
        }
        dutchStations.forEach { station ->
            listOfNotNull(station.namen?.middel, station.namen?.lang).forEach { name ->
                put(name.stationNameKey(), station.code.orEmpty())
            }
        }
    }

    fun codeFor(station: Station): String? {
        if (station.isBusStop || !station.isTransitStop) return null
        codeByName[station.name.stationNameKey()]?.let { return it }
        val position = station.location ?: return null
        return dutchStations
            .mapNotNull { candidate -> candidate.distanceMetersTo(position)?.let { candidate to it } }
            .filter { (_, meters) -> meters <= SAME_STATION_METERS }
            .minByOrNull { (_, meters) -> meters }
            ?.first?.code
    }

    private fun NsStationDto.distanceMetersTo(position: GeoPoint): Double? {
        val latitude = lat ?: return null
        val longitude = lng ?: return null
        return GeoPoint(latitude, longitude).distanceMetersTo(position)
    }

    private companion object {
        const val SAME_STATION_METERS = 300.0
    }
}
