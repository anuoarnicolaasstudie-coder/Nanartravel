package nl.nanartravel.app.data.remote

import java.util.concurrent.TimeUnit
import nl.nanartravel.app.BuildConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Retrofit client for the official NS Reisinformatie API.
 * Base URL: https://gateway.apiportal.ns.nl/reisinformatie-api/
 */
interface NsApiService {

    @GET("api/v2/departures")
    suspend fun getDepartures(
        @Query("station") stationCode: String,
        @Query("maxJourneys") maxJourneys: Int = 35,
    ): NsDeparturesResponse

    @GET("api/v2/arrivals")
    suspend fun getArrivals(
        @Query("station") stationCode: String,
        @Query("maxJourneys") maxJourneys: Int = 35,
    ): NsArrivalsResponse

    @GET("api/v3/trips")
    suspend fun getTrips(
        @Query("fromStation") fromCode: String? = null,
        @Query("toStation") toCode: String? = null,
        @Query("dateTime") dateTime: String? = null,
        @Query("searchForArrival") searchForArrival: Boolean? = null,
        @Query("addChangeTime") addChangeTime: Int? = null,
        @Query("searchForAccessibleTrip") searchForAccessibleTrip: Boolean? = null,
    ): NsTripsResponse

    @GET("api/v3/trips")
    suspend fun getTripsWithOptions(
        @Query("fromStation") fromCode: String? = null,
        @Query("toStation") toCode: String? = null,
        @Query("dateTime") dateTime: String? = null,
        @Query("searchForArrival") searchForArrival: Boolean? = null,
        @Query("addChangeTime") addChangeTime: Int? = null,
        @Query("searchForAccessibleTrip") searchForAccessibleTrip: Boolean? = null,
        @Query("viaStation") viaStation: String? = null,
        @Query("travelClass") travelClass: String? = null,
        @Query("discount") discount: String? = null,
    ): NsTripsResponse

    @GET("api/v2/stations")
    suspend fun getStations(): NsStationsResponse

    @GET("api/v3/disruptions")
    suspend fun getDisruptions(
        @Query("isActive") isActive: Boolean = true,
    ): List<NsDisruptionDto>

    @GET("api/v3/disruptions/station/{code}")
    suspend fun getStationDisruptions(
        @retrofit2.http.Path("code") stationCode: String,
    ): List<NsDisruptionDto>

    companion object {
        const val BASE_URL = "https://gateway.apiportal.ns.nl/reisinformatie-api/"
        val USER_AGENT: String = buildString {
            append("Nanartravel/${BuildConfig.VERSION_NAME} (Android; nl.nanartravel.app")
            BuildConfig.REQUEST_CONTACT.takeIf { it.isNotBlank() }?.let { append("; ").append(it) }
            append(")")
        }

        /** Single shared connection pool and dispatcher reused across all remote API clients. */
        internal val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .writeTimeout(6, TimeUnit.SECONDS)
                .callTimeout(12, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }

        internal val sharedGsonConverter: GsonConverterFactory by lazy { GsonConverterFactory.create() }

        /** @param languageProvider "nl" or "en": NS translates disruptions and messages when asked to. */
        fun create(
            apiKeyProvider: () -> String = { BuildConfig.NS_API_KEY },
            languageProvider: () -> String = { "nl" },
        ): NsApiService = retrofit(apiKeyProvider, languageProvider).create(NsApiService::class.java)

        /** The NS gateway with the key, language and User-Agent on every request. Shared by all NS services. */
        internal fun retrofit(apiKeyProvider: () -> String, languageProvider: () -> String): Retrofit {
            val authInterceptor = Interceptor { chain ->
                val language = languageProvider()
                val url = chain.request().url.newBuilder().addQueryParameter("lang", language).build()
                val request = chain.request().newBuilder()
                    .url(url)
                    .header("Accept-Language", language)
                    .header("User-Agent", USER_AGENT)
                    .header("Ocp-Apim-Subscription-Key", apiKeyProvider())
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            val client = sharedHttpClient.newBuilder()
                .addInterceptor(authInterceptor)
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(sharedGsonConverter)
                .build()
        }
    }
}
