package nl.nanartravel.app.data.remote

import com.google.gson.JsonObject
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.util.delayMinutesBetween
import okhttp3.Interceptor
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Path

/** Parsed KV78 pass preserving exact [expectedTime] alongside its mapped [departure] for GTFS-vs-KV78 matching. */
internal data class OvApiPass(
    val departure: Departure,
    val expectedTime: LocalDateTime,
)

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
        private val LIVE_TRIP_STOP_STATUSES = setOf("DRIVING", "ARRIVED", "PASSED", "CANCEL")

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

        /**
         * Parses both 1-level `/tpc/{tpc}` payloads (`{ tpc: { Passes: {...} } }`) and
         * 2-level `/stopareacode/{sac}` payloads (`{ sac: { tpc: { Passes: {...} } } }`).
         * Keeps `PASSED` entries (`departed = true, isRealTime = true`) and never filters by `LastUpdateTimeStamp`.
         */
        fun parseStopDepartures(root: JsonObject, station: Station): List<Departure> =
            parseStopPasses(root, station).map { it.departure }

        internal fun parseStopPasses(root: JsonObject, station: Station): List<OvApiPass> {
            val results = mutableListOf<OvApiPass>()
            for ((_, topElem) in root.entrySet()) {
                val topObj = topElem.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val directPasses = topObj.get("Passes")?.takeIf { it.isJsonObject }?.asJsonObject
                if (directPasses != null) {
                    parsePasses(directPasses, station, results)
                } else {
                    for ((_, nestedElem) in topObj.entrySet()) {
                        val nestedObj = nestedElem.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        val nestedPasses = nestedObj.get("Passes")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        parsePasses(nestedPasses, station, results)
                    }
                }
            }
            return results.sortedBy { it.departure.actualTime }
        }

        private fun parsePasses(passes: JsonObject, station: Station, results: MutableList<OvApiPass>) {
            for ((passKey, passElem) in passes.entrySet()) {
                val pass = passElem.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val targetDep = pass.stringOrNull("TargetDepartureTime")
                val expectedDep = pass.stringOrNull("ExpectedDepartureTime") ?: targetDep
                val planned = NsApiMappers.parseDateTime(targetDep) ?: continue
                val actual = NsApiMappers.parseDateTime(expectedDep) ?: planned
                val delay = delayMinutesBetween(planned, actual)
                val lineNum = pass.stringOrNull("LinePublicNumber").orEmpty()
                val dest = pass.stringOrNull("DestinationName50").orEmpty()
                val transportType = pass.stringOrNull("TransportType")
                val dataOwnerCode = pass.stringOrNull("DataOwnerCode")?.takeUnless { it.equals("NL", ignoreCase = true) }
                val operatorCode = pass.stringOrNull("OperatorCode")?.takeUnless { it.equals("NL", ignoreCase = true) }
                val effectiveOperator = operatorCode ?: dataOwnerCode
                val sideCode = pass.stringOrNull("SideCode")?.takeUnless { it == "-" } ?: "—"
                val mode = NsApiMappers.mapMode(transportType, null, transportType)
                val operator = NsApiMappers.mapOperator(effectiveOperator, effectiveOperator)
                val badge = lineNum.ifEmpty { mode.code }
                val status = pass.stringOrNull("TripStopStatus")?.uppercase()
                val isRealTime = status in LIVE_TRIP_STOP_STATUSES
                val dep = Departure(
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
                    cancelled = status == "CANCEL",
                    isRealTime = isRealTime,
                    departed = status == "PASSED",
                )
                results += OvApiPass(dep, expectedTime = actual)
            }
        }
    }
}
