package nl.nanartravel.app.data.remote

data class NsStationsResponse(
    val payload: List<NsStationDto>? = null,
)

data class NsStationDto(
    val code: String? = null,
    /** Country: NL, D, B and so on. */
    val land: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val namen: NsStationNamesDto? = null,
    val synoniemen: List<String>? = null,
)

data class NsStationNamesDto(
    val kort: String? = null,
    val middel: String? = null,
    val lang: String? = null,
)

data class NsDeparturesResponse(
    val payload: NsDeparturesPayload? = null,
)

data class NsDeparturesPayload(
    val departures: List<NsDepartureDto>? = null,
)

data class NsDepartureDto(
    val direction: String? = null,
    val name: String? = null,
    val plannedDateTime: String? = null,
    val actualDateTime: String? = null,
    val plannedTrack: String? = null,
    val actualTrack: String? = null,
    val trainCategory: String? = null,
    val cancelled: Boolean? = null,
    val crowdForecast: String? = null,
    val routeStations: List<NsRouteStationDto>? = null,
    val product: NsProductDto? = null,
    val messages: List<NsMessageDto>? = null,
)

data class NsRouteStationDto(
    val uicCode: String? = null,
    val mediumName: String? = null,
)

data class NsProductDto(
    val number: String? = null,
    val categoryCode: String? = null,
    val shortCategoryName: String? = null,
    val longCategoryName: String? = null,
    val operatorCode: String? = null,
    val operatorName: String? = null,
    val type: String? = null,
)

data class NsMessageDto(
    val message: String? = null,
    val style: String? = null,
)

data class NsArrivalsResponse(
    val payload: NsArrivalsPayload? = null,
)

data class NsArrivalsPayload(
    val arrivals: List<NsArrivalDto>? = null,
)

data class NsArrivalDto(
    val origin: String? = null,
    val name: String? = null,
    val plannedDateTime: String? = null,
    val actualDateTime: String? = null,
    val plannedTrack: String? = null,
    val actualTrack: String? = null,
    val trainCategory: String? = null,
    val cancelled: Boolean? = null,
    val product: NsProductDto? = null,
    val messages: List<NsMessageDto>? = null,
)

data class NsTripsResponse(
    val trips: List<NsTripDto>? = null,
)

data class NsTripDto(
    val uid: String? = null,
    val idx: Int? = null,
    val plannedDurationInMinutes: Int? = null,
    val actualDurationInMinutes: Int? = null,
    val transfers: Int? = null,
    val status: String? = null,
    val crowdForecast: String? = null,
    val legs: List<NsLegDto>? = null,
    val productFare: NsProductFareDto? = null,
    val shareUrl: NsShareUrlDto? = null,
)

data class NsShareUrlDto(
    val uri: String? = null,
)

data class NsProductFareDto(
    val priceInCents: Int? = null,
)

data class NsLegDto(
    val idx: String? = null,
    val name: String? = null,
    val travelType: String? = null,
    val direction: String? = null,
    val cancelled: Boolean? = null,
    val changePossible: Boolean? = null,
    val reachable: Boolean? = null,
    val origin: NsLegStopDto? = null,
    val destination: NsLegStopDto? = null,
    val product: NsProductDto? = null,
    val crowdForecast: String? = null,
    val stops: List<NsStopDto>? = null,
)

data class NsLegStopDto(
    val name: String? = null,
    val stationCode: String? = null,
    val plannedDateTime: String? = null,
    val actualDateTime: String? = null,
    val plannedTrack: String? = null,
    val actualTrack: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val cancelled: Boolean? = null,
)

data class NsStopDto(
    val name: String? = null,
    val passing: Boolean? = null,
    val lat: Double? = null,
    val lng: Double? = null,
)

data class NsDisruptionDto(
    val id: String? = null,
    val type: String? = null,
    val title: String? = null,
    val isActive: Boolean? = null,
    val topic: String? = null,
    val period: String? = null,
    val summaryAdditionalTravelTime: NsLabelDto? = null,
    val timespans: List<NsTimespanDto>? = null,
    val publicationSections: List<NsPublicationSectionDto>? = null,
)

data class NsLabelDto(
    val label: String? = null,
    val shortLabel: String? = null,
)

data class NsTimespanDto(
    val cause: NsLabelDto? = null,
    val period: String? = null,
    val situation: NsLabelDto? = null,
    val additionalTravelTime: NsLabelDto? = null,
    val alternativeTransport: NsLabelDto? = null,
    val advices: List<String>? = null,
)

data class NsPublicationSectionDto(
    /** The whole line. */
    val section: NsSectionStationsDto? = null,
    /** The part of the line that is actually affected. */
    val consequence: NsConsequenceDto? = null,
)

data class NsConsequenceDto(
    val section: NsSectionStationsDto? = null,
)

data class NsSectionStationsDto(
    val stations: List<NsSectionStationDto>? = null,
)

data class NsSectionStationDto(
    val stationCode: String? = null,
    val name: String? = null,
)
