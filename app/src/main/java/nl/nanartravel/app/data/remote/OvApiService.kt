package nl.nanartravel.app.data.remote

import com.google.gson.JsonObject
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Station
import okhttp3.Interceptor
import retrofit2.Retrofit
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
            val client = NsApiService.sharedHttpClient.newBuilder()
                .addInterceptor(headerInterceptor)
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.SECONDS)
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(NsApiService.sharedGsonConverter)
                .build()
                .create(OvApiService::class.java)
        }

        private fun JsonObject.stringOrNull(key: String): String? =
            get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }

        fun parseStopDepartures(root: JsonObject, station: Station): List<Departure> {
            val results = mutableListOf<Departure>()
            for ((_, stopElem) in root.entrySet()) {
                val obj = stopElem.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val passes = obj.get("Passes")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                for ((passKey, passElem) in passes.entrySet()) {
                    val pass = passElem.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val targetDep = pass.stringOrNull("TargetDepartureTime")
                    val expectedDep = pass.stringOrNull("ExpectedDepartureTime") ?: targetDep
                    val planned = NsApiMappers.parseDateTime(targetDep) ?: continue
                    val actual = NsApiMappers.parseDateTime(expectedDep) ?: planned
                    val delay = Duration.between(planned, actual).toMinutes().toInt().coerceAtLeast(0)
                    val lineNum = pass.stringOrNull("LinePublicNumber").orEmpty()
                    val dest = pass.stringOrNull("DestinationName50").orEmpty()
                    val transportType = pass.stringOrNull("TransportType")
                    val operatorCode = pass.stringOrNull("DataOwnerCode")
                    val sideCode = pass.stringOrNull("SideCode")?.takeUnless { it == "-" } ?: "—"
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
                        platform = sideCode.take(4),
                        plannedPlatform = sideCode.take(4),
                        crowd = null,
                        cancelled = pass.stringOrNull("TripStopStatus") == "CANCEL",
                    )
                }
            }
            return results.sortedBy { it.actualTime }
        }
    }
}
