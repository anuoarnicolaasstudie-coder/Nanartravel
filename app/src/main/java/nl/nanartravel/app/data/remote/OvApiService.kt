package nl.nanartravel.app.data.remote

import com.google.gson.JsonObject
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Station
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path

/**
 * KV78/NDOV live regional stop departure client (`http://v0.ovapi.nl/`).
 */
interface OvApiService {

    @GET("tpc/{tpc}")
    suspend fun getTpcDepartures(@Path("tpc") tpc: String): JsonObject

    @GET("stopareacode/{sac}")
    suspend fun getStopAreaDepartures(@Path("sac") sac: String): JsonObject

    companion object {
        const val BASE_URL = "http://v0.ovapi.nl/"

        fun create(): OvApiService {
            val headerInterceptor = Interceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", NsApiService.USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            val client = OkHttpClient.Builder()
                .addInterceptor(headerInterceptor)
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(OvApiService::class.java)
        }

        fun parseStopDepartures(root: JsonObject, station: Station): List<Departure> {
            val results = mutableListOf<Departure>()
            for ((_, stopElem) in root.entrySet()) {
                val obj = stopElem.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val passes = obj.getAsJsonObject("Passes") ?: continue
                for ((passKey, passElem) in passes.entrySet()) {
                    val pass = passElem.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val targetDep = pass.get("TargetDepartureTime")?.asString
                    val expectedDep = pass.get("ExpectedDepartureTime")?.asString ?: targetDep
                    val planned = NsApiMappers.parseDateTime(targetDep) ?: continue
                    val actual = NsApiMappers.parseDateTime(expectedDep) ?: planned
                    val delay = Duration.between(planned, actual).toMinutes().toInt().coerceAtLeast(0)
                    val lineNum = pass.get("LinePublicNumber")?.asString?.trim().orEmpty()
                    val dest = pass.get("DestinationName50")?.asString?.trim().orEmpty()
                    val transportType = pass.get("TransportType")?.asString
                    val operatorCode = pass.get("DataOwnerCode")?.asString
                    val sideCode = pass.get(" TimingPointWheelChairAccessible")?.asString ?: "A"
                    val mode = NsApiMappers.mapMode(transportType, null, transportType)
                    val operator = NsApiMappers.mapOperator(operatorCode, operatorCode)
                    val badge = lineNum.ifEmpty { mode.code }
                    results += Departure(
                        tripId = "${station.id}-$passKey-$planned",
                        station = station,
                        plannedTime = planned,
                        delayMin = delay,
                        mode = mode,
                        operator = operator,
                        badgeLabel = badge,
                        lineName = "${mode.code} $badge".trim(),
                        destination = dest,
                        via = null,
                        platform = sideCode.take(3).ifEmpty { "A" },
                        plannedPlatform = sideCode.take(3).ifEmpty { "A" },
                        crowd = null,
                        cancelled = pass.get("TripStopStatus")?.takeIf { it.isJsonPrimitive }?.asString == "CANCEL",
                    )
                }
            }
            return results.sortedBy { it.actualTime }
        }
    }
}
