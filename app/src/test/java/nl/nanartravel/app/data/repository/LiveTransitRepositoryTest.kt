package nl.nanartravel.app.data.repository

import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.NsArrivalsResponse
import nl.nanartravel.app.data.remote.NsDepartureDto
import nl.nanartravel.app.data.remote.NsDeparturesPayload
import nl.nanartravel.app.data.remote.NsDeparturesResponse
import nl.nanartravel.app.data.remote.NsDisruptionDto
import nl.nanartravel.app.data.remote.NsLegDto
import nl.nanartravel.app.data.remote.NsLegStopDto
import nl.nanartravel.app.data.remote.NsProductDto
import nl.nanartravel.app.data.remote.NsPublicationSectionDto
import nl.nanartravel.app.data.remote.NsSectionStationDto
import nl.nanartravel.app.data.remote.NsSectionStationsDto
import nl.nanartravel.app.data.remote.NsStationsResponse
import nl.nanartravel.app.data.remote.NsTripDto
import nl.nanartravel.app.data.remote.NsTripsResponse
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousGeocodeMatchDto
import nl.nanartravel.app.data.remote.TransitousItineraryDto
import nl.nanartravel.app.data.remote.TransitousPlanResponse
import nl.nanartravel.app.data.remote.TransitousStoptimesResponse
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class LiveTransitRepositoryTest {

    private val sampleTime = LocalDateTime.of(2026, 11, 4, 19, 30)

    private open class StubNsApi : NsApiService {
        override suspend fun getDepartures(stationCode: String, maxJourneys: Int) = NsDeparturesResponse()
        override suspend fun getArrivals(stationCode: String, maxJourneys: Int) = NsArrivalsResponse()
        override suspend fun getTrips(
            fromCode: String?,
            toCode: String?,
            dateTime: String?,
            searchForArrival: Boolean?,
            addChangeTime: Int?,
            searchForAccessibleTrip: Boolean?,
        ) = NsTripsResponse()
        override suspend fun getTripsWithOptions(
            fromCode: String?,
            toCode: String?,
            dateTime: String?,
            searchForArrival: Boolean?,
            addChangeTime: Int?,
            searchForAccessibleTrip: Boolean?,
            viaStation: String?,
            travelClass: String?,
            discount: String?,
        ) = getTrips(fromCode, toCode, dateTime, searchForArrival, addChangeTime, searchForAccessibleTrip)
        override suspend fun getStations() = NsStationsResponse()
        override suspend fun getDisruptions(isActive: Boolean) = emptyList<NsDisruptionDto>()
        override suspend fun getStationDisruptions(stationCode: String) = emptyList<NsDisruptionDto>()
    }

    @Test
    fun mapsLiveTripsAndFlagsTrackChangeAndCrowdForecast() {
        val fakeApi = object : StubNsApi() {
            override suspend fun getDepartures(stationCode: String, maxJourneys: Int) =
                NsDeparturesResponse(
                    NsDeparturesPayload(
                        listOf(
                            NsDepartureDto(
                                direction = "Eindhoven Centraal",
                                name = "NS 3500",
                                plannedDateTime = "2026-11-04T19:38:00+0100",
                                actualDateTime = "2026-11-04T19:41:00+0100",
                                plannedTrack = "15",
                                actualTrack = "14",
                                trainCategory = "IC",
                                crowdForecast = "HIGH",
                                product = NsProductDto(number = "3500", categoryCode = "IC"),
                            ),
                        ),
                    ),
                )

            override suspend fun getTrips(
                fromCode: String?,
                toCode: String?,
                dateTime: String?,
                searchForArrival: Boolean?,
                addChangeTime: Int?,
                searchForAccessibleTrip: Boolean?,
            ): NsTripsResponse {
                assertEquals("UT", fromCode)
                assertEquals("EHV", toCode)
                return NsTripsResponse(
                    trips = listOf(
                        NsTripDto(
                            uid = "live-ut-ehv-1",
                            crowdForecast = "MEDIUM",
                            legs = listOf(
                                NsLegDto(
                                    idx = "0",
                                    direction = "Heerlen",
                                    product = NsProductDto(number = "3500", categoryCode = "IC"),
                                    crowdForecast = "MEDIUM",
                                    origin = NsLegStopDto(
                                        name = "Utrecht Centraal",
                                        stationCode = "UT",
                                        plannedDateTime = "2026-11-04T19:38:00+01:00",
                                        actualDateTime = "2026-11-04T19:40:00+01:00",
                                        plannedTrack = "15",
                                        actualTrack = "18",
                                    ),
                                    destination = NsLegStopDto(
                                        name = "Eindhoven Centraal",
                                        stationCode = "EHV",
                                        plannedDateTime = "2026-11-04T20:26:00+01:00",
                                        actualDateTime = "2026-11-04T20:28:00+01:00",
                                        plannedTrack = "5",
                                        actualTrack = "5",
                                    ),
                                ),
                            ),
                        ),
                    ),
                )
            }

            override suspend fun getStations() = NsStationsResponse()

            override suspend fun getDisruptions(isActive: Boolean): List<NsDisruptionDto> = listOf(
                NsDisruptionDto(
                    id = "dis-1",
                    type = "DISRUPTION",
                    title = "Utrecht - Eindhoven",
                    isActive = true,
                    publicationSections = listOf(
                        NsPublicationSectionDto(
                            section = NsSectionStationsDto(
                                stations = listOf(
                                    NsSectionStationDto(stationCode = "UT", name = "Utrecht Centraal"),
                                    NsSectionStationDto(stationCode = "EHV", name = "Eindhoven Centraal"),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        val repo = LiveTransitRepository(nsApi = fakeApi, apiKeyProvider = { "test-key" })
        // forceRefresh starts disruptions in parallel; await population before asserting disruption attachment.
        runBlocking {
            repo.forceRefresh()
            withTimeout(2_000L) {
                while (repo.activeDisruptionDetails().isEmpty()) delay(5)
            }
        }
        val journeys = runBlocking { repo.fetchJourneys("ut", "ehv", sampleTime, TimeMode.DEPART) }
        assertEquals(1, journeys.size)
        assertEquals(DataSourceStatus.LIVE_NS, repo.dataSourceForRoute("ut", "ehv"))
        assertTrue(journeys.first().hasPlatformChange)
        assertEquals(CrowdLevel.MEDIUM, journeys.first().legs.first().crowd)
        assertEquals(1, journeys.first().disruptions.size)

        val deps = runBlocking { repo.fetchDepartures("ut", sampleTime) }
        assertEquals(1, deps.size)
        assertTrue(deps.first().platformChanged)
        assertEquals("14", deps.first().platform)
        assertEquals("15", deps.first().plannedPlatform)
        assertEquals(3, deps.first().delayMin)
        assertEquals(CrowdLevel.BUSY, deps.first().crowd)
    }

    @Test
    fun aNetworkErrorGivesNoJourneysAndSaysOffline() {
        val failingApi = object : NsApiService {
            override suspend fun getDepartures(stationCode: String, maxJourneys: Int) = throw IOException("offline")
            override suspend fun getArrivals(stationCode: String, maxJourneys: Int) = throw IOException("offline")
            override suspend fun getTrips(
                fromCode: String?,
                toCode: String?,
                dateTime: String?,
                searchForArrival: Boolean?,
                addChangeTime: Int?,
                searchForAccessibleTrip: Boolean?,
            ) = throw IOException("offline")
            override suspend fun getTripsWithOptions(
                fromCode: String?,
                toCode: String?,
                dateTime: String?,
                searchForArrival: Boolean?,
                addChangeTime: Int?,
                searchForAccessibleTrip: Boolean?,
                viaStation: String?,
                travelClass: String?,
                discount: String?,
            ) = throw IOException("offline")
            override suspend fun getDisruptions(isActive: Boolean) = throw IOException("offline")
            override suspend fun getStationDisruptions(stationCode: String) = throw IOException("offline")
            override suspend fun getStations() = throw IOException("offline")
        }

        val repo = LiveTransitRepository(nsApi = failingApi, apiKeyProvider = { "test-key" })
        assertTrue(runBlocking { repo.fetchJourneys("ut", "ehv", sampleTime, TimeMode.DEPART) }.isEmpty())
        assertEquals(DataSourceStatus.OFFLINE, repo.dataSourceForRoute("ut", "ehv"))

        assertTrue(runBlocking { repo.fetchJourneys("ut", "usp", sampleTime, TimeMode.DEPART) }.isEmpty())
        assertEquals(DataSourceStatus.OFFLINE, repo.dataSourceForRoute("ut", "usp"))
    }

    @Test
    fun transitousSearchSendsTransferMarginAndNeverSendsMinTransferTime() {
        data class PlanTransferParams(
            val additionalTransferTime: Int?,
            val minTransferTime: Int?,
            val maxPreTransitTime: Int?,
            val maxPostTransitTime: Int?,
            val numItineraries: Int?,
            val useRoutedTransfers: Boolean?,
            val preTransitModes: String?,
            val postTransitModes: String?,
            val pedestrianSpeed: Double?,
            val via: List<String>?,
        )
        val captured = mutableListOf<PlanTransferParams>()
        val recordingTransitous = object : TransitousApiService {
            override suspend fun plan(
                fromPlace: String,
                toPlace: String,
                time: String?,
                arriveBy: Boolean?,
                minTransferTime: Int?,
                additionalTransferTime: Int?,
                pedestrianProfile: String?,
                maxPreTransitTime: Int?,
                maxPostTransitTime: Int?,
                numItineraries: Int?,
                useRoutedTransfers: Boolean?,
                preTransitModes: String?,
                postTransitModes: String?,
                pedestrianSpeed: Double?,
                via: List<String>?,
            ): TransitousPlanResponse {
                captured += PlanTransferParams(
                    additionalTransferTime = additionalTransferTime,
                    minTransferTime = minTransferTime,
                    maxPreTransitTime = maxPreTransitTime,
                    maxPostTransitTime = maxPostTransitTime,
                    numItineraries = numItineraries,
                    useRoutedTransfers = useRoutedTransfers,
                    preTransitModes = preTransitModes,
                    postTransitModes = postTransitModes,
                    pedestrianSpeed = pedestrianSpeed,
                    via = via,
                )
                return TransitousPlanResponse(itineraries = emptyList())
            }

            override suspend fun geocode(text: String, language: String, place: String?, placeBias: Double?) =
                emptyList<TransitousGeocodeMatchDto>()

            override suspend fun stoptimes(stopId: String, time: String?, count: Int) = TransitousStoptimesResponse()
            override suspend fun nearbyStoptimes(center: String, radius: Int, count: Int) = TransitousStoptimesResponse()
            override suspend fun trip(tripId: String) = TransitousItineraryDto()
        }
        val repo = LiveTransitRepository(
            nsApi = StubNsApi(),
            transitousApi = recordingTransitous,
            apiKeyProvider = { "" },
        )
        val viaStop = Station("bus_v", "Halte V", "Halte V", isBusStop = true, location = GeoPoint(52.085, 5.115), stopCode = "nl-v")
        repo.registerDynamicStation(
            Station("bus_a", "Halte A", "Halte A", isBusStop = true, location = GeoPoint(52.08, 5.11), stopCode = "nl-a"),
        )
        repo.registerDynamicStation(
            Station("bus_b", "Halte B", "Halte B", isBusStop = true, location = GeoPoint(52.09, 5.12), stopCode = "nl-b"),
        )
        repo.registerDynamicStation(viaStop)

        runBlocking {
            repo.fetchJourneys("bus_a", "bus_b", sampleTime, TimeMode.DEPART, JourneyOptions())
            repo.fetchJourneys("bus_a", "bus_b", sampleTime, TimeMode.DEPART, JourneyOptions(extraTransferMinutes = 5))
            repo.fetchJourneys("bus_a", "bus_b", sampleTime, TimeMode.DEPART, JourneyOptions(accessibleJourney = true))
            repo.fetchJourneys("bus_a", "bus_b", sampleTime, TimeMode.DEPART, JourneyOptions(fewestTransfers = true))
            repo.fetchJourneys("bus_a", "bus_b", sampleTime, TimeMode.DEPART, JourneyOptions(stopsNearby = true))
            repo.fetchJourneys("bus_a", "bus_b", sampleTime, TimeMode.DEPART, JourneyOptions(shortestTravelTime = true))
            repo.fetchJourneys("bus_a", "bus_b", sampleTime, TimeMode.DEPART, JourneyOptions(leastWalking = true))
            repo.fetchJourneys(
                "bus_a",
                "bus_b",
                sampleTime,
                TimeMode.DEPART,
                JourneyOptions(
                    firstMile = AccessMode.BIKE,
                    lastMile = AccessMode.OV_FIETS,
                    walkingSpeed = WalkingSpeed.FAST,
                    viaStation = viaStop,
                ),
            )
            repo.fetchJourneys(
                "bus_a",
                "bus_b",
                sampleTime,
                TimeMode.DEPART,
                JourneyOptions(walkingSpeed = WalkingSpeed.SLOW),
            )
        }

        assertEquals(
            listOf(
                PlanTransferParams(2, null, 1_500, 1_500, 8, true, null, null, null, null),
                PlanTransferParams(7, null, 1_500, 1_500, 8, true, null, null, null, null),
                PlanTransferParams(7, null, null, null, 8, true, null, null, null, null),
                PlanTransferParams(2, null, 1_500, 1_500, 12, true, null, null, null, null),
                // stopsNearby tries 600s first and falls back to default (null) when empty
                PlanTransferParams(2, null, 600, 600, 8, true, null, null, null, null),
                PlanTransferParams(2, null, null, null, 8, true, null, null, null, null),
                PlanTransferParams(2, null, 1_500, 1_500, 12, true, null, null, null, null),
                // leastWalking tries 600s first with 12 itineraries and falls back to default (null) when empty
                PlanTransferParams(2, null, 600, 600, 12, true, null, null, null, null),
                PlanTransferParams(2, null, null, null, 12, true, null, null, null, null),
                // bike access, fast walking speed, and via station
                PlanTransferParams(2, null, 1_500, 1_500, 8, true, "BIKE", "BIKE", 1.47, listOf("nl-v")),
                // slow walking speed
                PlanTransferParams(2, null, 1_500, 1_500, 8, true, null, null, 0.92, null),
            ),
            captured,
        )
    }

    @Test
    fun nsApiServiceExecutesHttpRequestsForArrivalsTripsWithOptionsAndStationDisruptions() {
        val requests = mutableListOf<HttpUrl>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requests += request.url
                val json = if (request.url.encodedPath.contains("/disruptions/")) "[]" else "{}"
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val api = Retrofit.Builder()
            .baseUrl("https://example.test/")
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(NsApiService::class.java)

        runBlocking {
            api.getArrivals(stationCode = "UT", maxJourneys = 20)
            api.getTripsWithOptions(
                fromCode = "UT",
                toCode = "EHV",
                dateTime = "2026-11-14T06:20:00",
                searchForArrival = false,
                addChangeTime = 5,
                searchForAccessibleTrip = true,
                viaStation = "AH",
                travelClass = "FIRST_CLASS",
                discount = "DISCOUNT_40_PERCENT",
            )
            val disruptions = api.getStationDisruptions(stationCode = "UT")
            assertTrue(disruptions.isEmpty())
        }

        assertEquals(3, requests.size)
        assertEquals("/api/v2/arrivals", requests[0].encodedPath)
        assertEquals("UT", requests[0].queryParameter("station"))
        assertEquals("20", requests[0].queryParameter("maxJourneys"))

        assertEquals("/api/v3/trips", requests[1].encodedPath)
        assertEquals("UT", requests[1].queryParameter("fromStation"))
        assertEquals("EHV", requests[1].queryParameter("toStation"))
        assertEquals("2026-11-14T06:20:00", requests[1].queryParameter("dateTime"))
        assertEquals("false", requests[1].queryParameter("searchForArrival"))
        assertEquals("5", requests[1].queryParameter("addChangeTime"))
        assertEquals("true", requests[1].queryParameter("searchForAccessibleTrip"))
        assertEquals("AH", requests[1].queryParameter("viaStation"))
        assertEquals("FIRST_CLASS", requests[1].queryParameter("travelClass"))
        assertEquals("DISCOUNT_40_PERCENT", requests[1].queryParameter("discount"))

        assertEquals("/api/v3/disruptions/station/UT", requests[2].encodedPath)
    }
}
