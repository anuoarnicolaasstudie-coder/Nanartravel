package nl.nanartravel.app.data.remote

data class TransitousPlanResponse(
    val itineraries: List<TransitousItineraryDto>? = null,
    val direct: List<TransitousItineraryDto>? = null,
)

data class TransitousItineraryDto(
    val duration: Int? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val transfers: Int? = null,
    val legs: List<TransitousLegDto>? = null,
)

data class TransitousLegDto(
    val mode: String? = null,
    val from: TransitousPlaceDto? = null,
    val to: TransitousPlaceDto? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val scheduledStartTime: String? = null,
    val scheduledEndTime: String? = null,
    val realTime: Boolean? = null,
    val headsign: String? = null,
    val routeShortName: String? = null,
    val agencyName: String? = null,
    val tripId: String? = null,
    val distance: Double? = null,
    val intermediateStops: List<TransitousPlaceDto>? = null,
    val cancelled: Boolean? = null,
    /** The train number for trains, the same one NS uses. */
    val tripShortName: String? = null,
    /** Six-digit hex line colour from GTFS, such as "0066CC". */
    val routeColor: String? = null,
    /** The line the ride follows over the ground. */
    val legGeometry: TransitousGeometryDto? = null,
)

/** An encoded polyline. [precision] is the number of decimals, 7 at the time of writing. */
data class TransitousGeometryDto(
    val points: String? = null,
    val precision: Int? = null,
)

data class TransitousPlaceDto(
    val name: String? = null,
    val stopId: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val arrival: String? = null,
    val departure: String? = null,
    val scheduledArrival: String? = null,
    val scheduledDeparture: String? = null,
    val track: String? = null,
    val scheduledTrack: String? = null,
    val cancelled: Boolean? = null,
)

data class TransitousGeocodeMatchDto(
    val type: String? = null,
    val id: String? = null,
    val name: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val modes: List<String>? = null,
    /** Two-letter code, such as NL. */
    val country: String? = null,
    val areas: List<TransitousAreaDto>? = null,
)

/** A region around a search result, from country (low [adminLevel]) down to municipality and town. */
data class TransitousAreaDto(
    val name: String? = null,
    val adminLevel: Int? = null,
)

data class TransitousStoptimesResponse(
    val stopTimes: List<TransitousStopEventDto>? = null,
    val place: TransitousPlaceDto? = null,
)

data class TransitousStopEventDto(
    val place: TransitousPlaceDto? = null,
    val mode: String? = null,
    val realTime: Boolean? = null,
    val headsign: String? = null,
    val agencyName: String? = null,
    val routeShortName: String? = null,
    val tripId: String? = null,
    /** Not calling here: either this stop is skipped or, with [tripCancelled], the whole trip is off. */
    val cancelled: Boolean? = null,
    val tripCancelled: Boolean? = null,
    val routeColor: String? = null,
)
