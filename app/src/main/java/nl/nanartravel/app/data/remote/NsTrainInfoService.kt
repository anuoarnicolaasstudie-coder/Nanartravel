package nl.nanartravel.app.data.remote

import nl.nanartravel.app.BuildConfig
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** The run of one train and its make-up, for the details of a departure. Apart from [NsApiService] to keep its fakes small. */
interface NsTrainInfoService {
    @GET("api/v2/journey")
    suspend fun getJourney(@Query("train") trainNumber: String): NsJourneyResponse

    /**
     * The rails between a row of neighbouring stations, as GeoJSON. Every station on the way has to be named, also
     * the ones a train passes without stopping: for two stations that are not neighbours the answer is empty.
     */
    @GET("/Spoorkaart-API/api/v1/traject.geojson")
    suspend fun getTrack(@Query("stations") stationCodes: String): NsTrackResponse

    /** A different API on the same gateway, so the path starts at the root. */
    @GET("/virtual-train-api/api/v1/trein/{number}")
    suspend fun getComposition(@Path("number") trainNumber: String): NsCompositionDto

    /** Live positions of running NS trains across the Netherlands. */
    @GET("/virtual-train-api/api/vehicle")
    suspend fun getVehicles(): NsVehiclesResponse

    /** Live OV-fiets rental bike stock at a station. */
    @GET("/places-api/v2/ovfiets")
    suspend fun getOvFiets(@Query("station_code") stationCode: String): NsOvFietsResponse

    /** Station facilities and places near a station. */
    @GET("/places-api/v2/places")
    suspend fun getStationPlaces(
        @Query("type") type: String = "stationV2",
        @Query("q") query: String,
    ): NsPlacesResponse

    companion object {
        fun create(
            apiKeyProvider: () -> String = { BuildConfig.NS_API_KEY },
            languageProvider: () -> String = { "nl" },
        ): NsTrainInfoService =
            NsApiService.retrofit(apiKeyProvider, languageProvider).create(NsTrainInfoService::class.java)
    }
}

data class NsOvFietsResponse(val payload: List<NsOvFietsLocationDto>? = null)

data class NsOvFietsLocationDto(
    val stationCode: String? = null,
    val locations: List<NsOvFietsPointDto>? = null,
    val extra: NsOvFietsExtraDto? = null,
)

data class NsOvFietsPointDto(
    val name: String? = null,
    val description: String? = null,
    val extra: NsOvFietsExtraDto? = null,
)

data class NsOvFietsExtraDto(
    val rentalBikes: String? = null,
)

data class NsPlacesResponse(val payload: List<NsPlaceGroupDto>? = null)

data class NsPlaceGroupDto(
    val name: String? = null,
    val locations: List<NsPlaceLocationDto>? = null,
    val identifiers: List<String>? = null,
)

data class NsPlaceLocationDto(
    val name: String? = null,
)

data class NsVehiclesResponse(val payload: NsVehiclesPayload? = null)

data class NsVehiclesPayload(val treinen: List<NsVehicleDto>? = null)

data class NsVehicleDto(
    val treinNummer: Int? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val snelheid: Double? = null,
    val richting: Double? = null,
)

data class NsJourneyResponse(val payload: NsJourneyPayload? = null)

data class NsJourneyPayload(val stops: List<NsJourneyStopDto>? = null)

data class NsTrackResponse(val features: List<NsTrackFeatureDto>? = null)

data class NsTrackFeatureDto(val geometry: NsTrackGeometryDto? = null)

/** A line of `[longitude, latitude]` pairs. */
data class NsTrackGeometryDto(val coordinates: List<List<Double>>? = null)

data class NsJourneyStopDto(
    /** The station code and a counter, such as `UT_0`. */
    val id: String? = null,
    val stop: NsJourneyStopInfo? = null,
    /** ORIGIN, STOP, PASSING or DESTINATION. */
    val status: String? = null,
    val arrivals: List<NsJourneyEventDto>? = null,
    val departures: List<NsJourneyEventDto>? = null,
)

data class NsJourneyStopInfo(val name: String? = null)

data class NsJourneyEventDto(
    val plannedTime: String? = null,
    val actualTime: String? = null,
    val plannedTrack: String? = null,
    val actualTrack: String? = null,
    val cancelled: Boolean? = null,
)

data class NsCompositionDto(
    val materieeldelen: List<NsTrainPartDto>? = null,
    val ingekort: Boolean? = null,
    val lengteInMeters: Int? = null,
)

data class NsTrainPartDto(
    val type: String? = null,
    /** Such as WIFI, TOILET, STILTE (quiet zone), FIETS (bikes), TOEGANKELIJK. */
    val faciliteiten: List<String>? = null,
    val zitplaatsen: NsSeatsDto? = null,
)

data class NsSeatsDto(
    val zitplaatsEersteKlas: Int? = null,
    val zitplaatsTweedeKlas: Int? = null,
    val fietsplekken: Int? = null,
)
