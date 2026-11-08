package nl.nanartravel.app.data.remote

import nl.nanartravel.app.BuildConfig
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** The run of one train and its make-up, for the details of a departure. Apart from [NsApiService] to keep its fakes small. */
interface NsTrainInfoService {
    @GET("api/v2/journey")
    suspend fun getJourney(@Query("train") trainNumber: String): NsJourneyResponse

    /** A different API on the same gateway, so the path starts at the root. */
    @GET("/virtual-train-api/api/v1/trein/{number}")
    suspend fun getComposition(@Path("number") trainNumber: String): NsCompositionDto

    companion object {
        fun create(
            apiKeyProvider: () -> String = { BuildConfig.NS_API_KEY },
            languageProvider: () -> String = { "nl" },
        ): NsTrainInfoService =
            NsApiService.retrofit(apiKeyProvider, languageProvider).create(NsTrainInfoService::class.java)
    }
}

data class NsJourneyResponse(val payload: NsJourneyPayload? = null)

data class NsJourneyPayload(val stops: List<NsJourneyStopDto>? = null)

data class NsJourneyStopDto(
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
