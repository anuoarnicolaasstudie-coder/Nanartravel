package nl.nanartravel.app.data.remote

import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Multimodal Dutch & European transit client powered by Transitous (MOTIS / NDOV GTFS-RT).
 * Base URL: https://api.transitous.org/
 */
interface TransitousApiService {

    @GET("api/v1/plan")
    suspend fun plan(
        @Query("fromPlace") fromPlace: String,
        @Query("toPlace") toPlace: String,
        @Query("time") time: String? = null,
        @Query("arriveBy") arriveBy: Boolean? = null,
        @Query("minTransferTime") minTransferTime: Int? = null,
        @Query("additionalTransferTime") additionalTransferTime: Int? = null,
        @Query("pedestrianProfile") pedestrianProfile: String? = null,
        @Query("maxPreTransitTime") maxPreTransitTime: Int? = null,
        @Query("maxPostTransitTime") maxPostTransitTime: Int? = null,
        @Query("numItineraries") numItineraries: Int? = null,
        @Query("useRoutedTransfers") useRoutedTransfers: Boolean? = null,
        @Query("preTransitModes") preTransitModes: String? = null,
        @Query("postTransitModes") postTransitModes: String? = null,
        @Query("pedestrianSpeed") pedestrianSpeed: Double? = null,
        @Query("via") via: List<String>? = null,
    ): TransitousPlanResponse

    @GET("api/v1/geocode")
    suspend fun geocode(
        @Query("text") text: String,
        @Query("language") language: String = "nl",
        /** "lat,lon": results near this place rank higher. */
        @Query("place") place: String? = null,
        @Query("placeBias") placeBias: Double? = null,
    ): List<TransitousGeocodeMatchDto>

    @GET("api/v1/stoptimes")
    suspend fun stoptimes(
        @Query("stopId") stopId: String,
        @Query("time") time: String? = null,
        @Query("n") count: Int = 30,
    ): TransitousStoptimesResponse

    /** Departures from every stop within [radius] metres of [center] ("lat,lon"), in one list. */
    @GET("api/v1/stoptimes")
    suspend fun nearbyStoptimes(
        @Query("center") center: String,
        @Query("radius") radius: Int,
        @Query("n") count: Int = 30,
    ): TransitousStoptimesResponse

    @GET("api/v1/trip")
    suspend fun trip(@Query("tripId") tripId: String): TransitousItineraryDto

    companion object {
        const val BASE_URL = "https://api.transitous.org/"

        fun create(): TransitousApiService {
            val headerInterceptor = Interceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", NsApiService.USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            val client = NsApiService.sharedHttpClient.newBuilder()
                .addInterceptor(headerInterceptor)
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(12, TimeUnit.SECONDS)
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(NsApiService.sharedGsonConverter)
                .build()
                .create(TransitousApiService::class.java)
        }
    }
}
