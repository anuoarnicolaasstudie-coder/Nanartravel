package nl.nanartravel.app.data.repository

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.remote.CachingNsTrainInfoService
import nl.nanartravel.app.data.remote.GtfsRtSource
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.NsArrivalsResponse
import nl.nanartravel.app.data.remote.NsCompositionDto
import nl.nanartravel.app.data.remote.NsDeparturesResponse
import nl.nanartravel.app.data.remote.NsDisruptionDto
import nl.nanartravel.app.data.remote.NsJourneyResponse
import nl.nanartravel.app.data.remote.NsLegDto
import nl.nanartravel.app.data.remote.NsLegStopDto
import nl.nanartravel.app.data.remote.NsOvFietsResponse
import nl.nanartravel.app.data.remote.NsPlacesResponse
import nl.nanartravel.app.data.remote.NsProductDto
import nl.nanartravel.app.data.remote.NsPublicationSectionDto
import nl.nanartravel.app.data.remote.NsSectionStationDto
import nl.nanartravel.app.data.remote.NsSectionStationsDto
import nl.nanartravel.app.data.remote.NsStationsResponse
import nl.nanartravel.app.data.remote.NsTrackResponse
import nl.nanartravel.app.data.remote.NsTrainInfoService
import nl.nanartravel.app.data.remote.NsTripDto
import nl.nanartravel.app.data.remote.NsTripsResponse
import nl.nanartravel.app.data.remote.NsVehiclesResponse
import nl.nanartravel.app.data.remote.OvApiService
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousGeocodeMatchDto
import nl.nanartravel.app.data.remote.TransitousItineraryDto
import nl.nanartravel.app.data.remote.TransitousLegDto
import nl.nanartravel.app.data.remote.TransitousPlaceDto
import nl.nanartravel.app.data.remote.TransitousPlanResponse
import nl.nanartravel.app.data.remote.TransitousStopEventDto
import nl.nanartravel.app.data.remote.TransitousStoptimesResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveDepartureSourceAndRepoFixesTest {

    private open class StubNsApi : NsApiService {
        override suspend fun getDepartures(stationCode: String, maxJourneys: Int) = NsDeparturesResponse()
        override suspend fun getArrivals(stationCode: String, maxJourneys: Int) = NsArrivalsResponse()
        override suspend fun getTrips(
            fromCode: String?, toCode: String?, dateTime: String?, searchForArrival: Boolean?,
            addChangeTime: Int?, searchForAccessibleTrip: Boolean?,
        ) = NsTripsResponse()
        override suspend fun getTripsWithOptions(
            fromCode: String?, toCode: String?, dateTime: String?, searchForArrival: Boolean?,
            addChangeTime: Int?, searchForAccessibleTrip: Boolean?, viaStation: String?,
            travelClass: String?, discount: String?,
        ) = getTrips(fromCode, toCode, dateTime, searchForArrival, addChangeTime, searchForAccessibleTrip)
        override suspend fun getStations() = NsStationsResponse()
        override suspend fun getDisruptions(isActive: Boolean) = emptyList<NsDisruptionDto>()
        override suspend fun getStationDisruptions(stationCode: String) = emptyList<NsDisruptionDto>()
    }

    private open class StubTransitous : TransitousApiService {
        override suspend fun plan(
            fromPlace: String, toPlace: String, time: String?, arriveBy: Boolean?,
            minTransferTime: Int?, additionalTransferTime: Int?, pedestrianProfile: String?,
            maxPreTransitTime: Int?, maxPostTransitTime: Int?, numItineraries: Int?,
            useRoutedTransfers: Boolean?, preTransitModes: String?, postTransitModes: String?,
            pedestrianSpeed: Double?, via: List<String>?,
        ) = TransitousPlanResponse()
        override suspend fun geocode(text: String, language: String, place: String?, placeBias: Double?) =
            emptyList<TransitousGeocodeMatchDto>()
        override suspend fun stoptimes(stopId: String, time: String?, count: Int) = TransitousStoptimesResponse()
        override suspend fun nearbyStoptimes(center: String, radius: Int, count: Int) = TransitousStoptimesResponse()
        override suspend fun trip(tripId: String) = TransitousItineraryDto()
    }

    @Test
    fun ovApiTpcAcceptsOnlyEightDigitBisonTpcsAndRejectsStopIdsAndStopPlaces() {
        assertEquals("50002410", LiveDepartureSource.ovApiTpc("50002410"))
        assertEquals("50002410", LiveDepartureSource.ovApiTpc("nl-OpenOV_50002410"))
        assertNull("7-digit OpenOV stop_id must never be sent to /tpc/", LiveDepartureSource.ovApiTpc("nl-OpenOV_3111012"))
        assertNull("NL:S: StopPlace ID must never be sent to /tpc/", LiveDepartureSource.ovApiTpc("nl-OpenOV_NL:S:50002410"))
        assertNull("stoparea ID must never be sent to /tpc/", LiveDepartureSource.ovApiTpc("nl-OpenOV_stoparea:12345678"))
    }

    @Test
    fun directionsCompatibleMatchesSameDirectionAndSeparatesOppositeDirections() {
        assertTrue(LiveDepartureSource.directionsCompatible("Utrecht, Science Park", "Science Park"))
        assertTrue(LiveDepartureSource.directionsCompatible("Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde"))
        assertTrue(LiveDepartureSource.directionsCompatible("Bilthoven, Station", "Bilthoven"))
        assertFalse(
            "Opposite directions of Bus 29 must never match",
            LiveDepartureSource.directionsCompatible("Utrecht, Science Park", "Utrecht, Bilthoven"),
        )
        assertFalse(
            "CS Centrumzijde vs CS Jaarbeurszijde must not cross-match",
            LiveDepartureSource.directionsCompatible("Utrecht, CS Centrumzijde", "Utrecht, CS Jaarbeurszijde"),
        )
    }

    @Test
    fun mergeOvApiMatchesThreeMinOffsetOverridesPropagatedZeroDelayAndRespectsDirection() = runBlocking {
        val now = LocalDateTime.of(2026, 12, 7, 17, 34)
        val stop = Station("stop-8", "Utrecht, Koningin Wilhelminalaan", "Wilhelminalaan", isBusStop = true, stopCode = "nl-OpenOV_50002410")
        val tpcCalls = mutableListOf<String>()
        val ovApi = object : OvApiService {
            override suspend fun getTpcDepartures(tpc: String): JsonObject {
                tpcCalls += tpc
                // Bus 29 towards Bilthoven has +2m05s GTFS-vs-KV78 offset (Target 17:38:05 vs MOTIS 17:36:00)
                // and live Expected 17:33:00 (-3 min vs MOTIS planned 17:36:00).
                // Opposite direction Bus 29 towards Papendorp is +5 min late (must NOT cross-match!).
                val json = """{
                    "50002410": {
                        "Passes": {
                            "opp": {
                                "TargetDepartureTime": "2026-12-07T17:36:00",
                                "ExpectedDepartureTime": "2026-12-07T17:41:00",
                                "LinePublicNumber": "29",
                                "DestinationName50": "Utrecht, Papendorp",
                                "TransportType": "BUS",
                                "DataOwnerCode": "UOV",
                                "TripStopStatus": "DRIVING"
                            },
                            "match": {
                                "TargetDepartureTime": "2026-12-07T17:38:05",
                                "ExpectedDepartureTime": "2026-12-07T17:33:00",
                                "LinePublicNumber": "29",
                                "DestinationName50": "Bilthoven",
                                "TransportType": "BUS",
                                "DataOwnerCode": "NL",
                                "TripStopStatus": "PASSED"
                            }
                        }
                    }
                }"""
                return JsonParser.parseString(json).asJsonObject
            }
            override suspend fun getStopAreaDepartures(sac: String) = JsonObject()
        }
        val transitous = object : StubTransitous() {
            override suspend fun stoptimes(stopId: String, time: String?, count: Int) = TransitousStoptimesResponse(
                stopTimes = listOf(
                    TransitousStopEventDto(
                        place = TransitousPlaceDto(
                            scheduledDeparture = "2026-12-07T16:36:00Z",
                            departure = "2026-12-07T16:36:00Z",
                        ),
                        mode = "BUS",
                        // Stale PROPAGATED realTime=true with 0 delay from MOTIS
                        realTime = true,
                        routeShortName = "29",
                        agencyName = "U-OV",
                        headsign = "Bilthoven, Station",
                        tripId = "20261207_17:36_nl-OpenOV_295481920",
                    ),
                ),
            )
        }
        val repo = LiveTransitRepository(
            nsApi = StubNsApi(),
            transitousApi = transitous,
            ovApi = ovApi,
            apiKeyProvider = { "" },
            nowDateTime = { now },
        )
        repo.registerDynamicStation(stop)

        val deps = repo.fetchDepartures(stop.id, now)
        assertEquals(listOf("50002410"), tpcCalls)
        assertEquals(1, deps.size)
        val bus29 = deps.single()
        assertEquals("Must match Bilthoven with +2m05s offset and compute -3 min vs MOTIS planned", -3, bus29.delayMin)
        assertTrue(bus29.isRealTime)
        assertTrue(bus29.departed)
        assertEquals("Must preserve MOTIS operator when OVapi DataOwnerCode is NL", Operator.UOV, bus29.operator)
    }

    @Test
    fun departuresThreadsExplicitTimeWindowUsesGtfsRtAndShortTtlOnRtFailure() = runBlocking {
        val currentNow = LocalDateTime.of(2026, 12, 7, 17, 34)
        var fakeClockMs = 500_000L
        val stoptimeCalls = mutableListOf<String?>()
        val stop = Station("stop-7", "Utrecht, Koningin Wilhelminalaan", "Wilhelminalaan", isBusStop = true, stopCode = "nl-OpenOV_3111012")
        val transitous = object : StubTransitous() {
            override suspend fun stoptimes(stopId: String, time: String?, count: Int): TransitousStoptimesResponse {
                stoptimeCalls += time
                return TransitousStoptimesResponse(
                    stopTimes = listOf(
                        TransitousStopEventDto(
                            place = TransitousPlaceDto(
                                scheduledDeparture = "2026-12-07T16:36:00Z",
                                departure = "2026-12-07T16:36:00Z",
                            ),
                            mode = "BUS",
                            realTime = false,
                            routeShortName = "29",
                            agencyName = "U-OV",
                            headsign = "Bilthoven",
                            tripId = "20261207_17:36_nl-OpenOV_29",
                        ),
                    ),
                )
            }
        }
        var failGtfsRt = true
        val gtfsRt = object : GtfsRtSource {
            override suspend fun enrichJourneys(journeys: List<Journey>, forceRefresh: Boolean) = journeys
            override suspend fun enrichDepartures(
                departures: List<Departure>,
                stopCode: String?,
                stopCodesByTripId: Map<String, String>,
                forceRefresh: Boolean,
            ): List<Departure> {
                if (failGtfsRt) throw IOException("gtfs-rt timeout")
                return departures.map { it.copy(delayMin = -3, isRealTime = true, departed = true) }
            }
            override fun requestSoftRefresh() = Unit
        }
        val repo = LiveTransitRepository(
            nsApi = StubNsApi(),
            transitousApi = transitous,
            gtfsRt = gtfsRt,
            apiKeyProvider = { "" },
            nowMs = { fakeClockMs },
            nowDateTime = { currentNow },
        )
        repo.registerDynamicStation(stop)

        // 1. Live board when GTFS-RT fails -> degraded 15 s TTL (refetches after 16 s instead of 45 s!)
        val first = repo.fetchDepartures(stop.id, currentNow)
        assertEquals(1, stoptimeCalls.size)
        assertNull("Live-now board should not pass explicit past/future time", stoptimeCalls.single())
        assertFalse(first.single().isRealTime)

        failGtfsRt = false
        fakeClockMs += 16_000L
        val second = repo.fetchDepartures(stop.id, currentNow)
        assertEquals("Degraded 15 s TTL must allow refetch after 16 s", 2, stoptimeCalls.size)
        assertEquals(-3, second.single().delayMin)
        assertTrue(second.single().isRealTime)

        // 2. Explicit past window (e.g. refreshedPerRide leg check at 17:31) threads ISO time and keeps early departed row
        val legCheck = repo.fetchDepartures(stop.id, LocalDateTime.of(2026, 12, 7, 17, 31))
        assertEquals(3, stoptimeCalls.size)
        assertTrue("Explicit window must pass ISO time query parameter", stoptimeCalls.last()!!.startsWith("2026-12-07T17:31"))
        assertEquals(-3, legCheck.single().delayMin)
        assertTrue(legCheck.single().departed)
    }

    @Test
    fun nearNowTransitousUsesExactMinute45sTtlMapsDirectWalkAndEnrichesGtfsRt() = runBlocking {
        val currentNow = LocalDateTime.of(2026, 12, 7, 17, 34)
        var fakeClockMs = 1_000_000L
        val askedTimes = mutableListOf<String?>()
        val askedPlaces = mutableListOf<Pair<String, String>>()
        val geocodeQueries = mutableListOf<String>()
        var returnDirectOnly = false

        val transitous = object : StubTransitous() {
            override suspend fun geocode(text: String, language: String, place: String?, placeBias: Double?): List<TransitousGeocodeMatchDto> {
                geocodeQueries += text
                return listOf(
                    TransitousGeocodeMatchDto(
                        type = "STOP",
                        id = "nl-OpenOV_metro_usp",
                        name = text,
                        lat = 52.085,
                        lon = 5.174,
                        modes = listOf("METRO"),
                        country = "NL",
                    ),
                )
            }

            override suspend fun plan(
                fromPlace: String, toPlace: String, time: String?, arriveBy: Boolean?,
                minTransferTime: Int?, additionalTransferTime: Int?, pedestrianProfile: String?,
                maxPreTransitTime: Int?, maxPostTransitTime: Int?, numItineraries: Int?,
                useRoutedTransfers: Boolean?, preTransitModes: String?, postTransitModes: String?,
                pedestrianSpeed: Double?, via: List<String>?,
            ): TransitousPlanResponse {
                askedTimes += time
                askedPlaces += fromPlace to toPlace
                return if (returnDirectOnly) {
                    TransitousPlanResponse(
                        itineraries = emptyList(),
                        direct = listOf(
                            TransitousItineraryDto(
                                legs = listOf(
                                    TransitousLegDto(
                                        mode = "WALK",
                                        from = TransitousPlaceDto(name = "START", lat = 52.08, lon = 5.11),
                                        to = TransitousPlaceDto(name = "END", lat = 52.081, lon = 5.112),
                                        startTime = "2026-12-07T16:34:00Z",
                                        endTime = "2026-12-07T16:40:00Z",
                                        distance = 420.0,
                                    ),
                                ),
                            ),
                        ),
                    )
                } else {
                    TransitousPlanResponse(
                        itineraries = listOf(
                            TransitousItineraryDto(
                                legs = listOf(
                                    TransitousLegDto(
                                        mode = "BUS",
                                        tripId = "20261207_17:36_nl-OpenOV_29",
                                        from = TransitousPlaceDto(name = "A", stopId = "nl-OpenOV_a", lat = 52.08, lon = 5.11),
                                        to = TransitousPlaceDto(name = "B", stopId = "nl-OpenOV_b", lat = 52.085, lon = 5.174),
                                        scheduledStartTime = "2026-12-07T16:36:00Z",
                                        startTime = "2026-12-07T16:36:00Z",
                                        scheduledEndTime = "2026-12-07T16:44:00Z",
                                        endTime = "2026-12-07T16:44:00Z",
                                        routeShortName = "29",
                                        agencyName = "U-OV",
                                        realTime = false,
                                    ),
                                ),
                            ),
                        ),
                    )
                }
            }
        }
        val gtfsRt = object : GtfsRtSource {
            var softRefreshes = 0
            override suspend fun enrichJourneys(journeys: List<Journey>, forceRefresh: Boolean) =
                journeys.map { j ->
                    j.copy(legs = j.legs.map { it.copy(departureDelayMin = -3, arrivalDelayMin = -3, isRealTime = true) })
                }
            override suspend fun enrichDepartures(
                departures: List<Departure>,
                stopCode: String?,
                stopCodesByTripId: Map<String, String>,
                forceRefresh: Boolean,
            ) = departures
            override fun requestSoftRefresh() { softRefreshes++ }
        }
        val repo = LiveTransitRepository(
            nsApi = StubNsApi(),
            transitousApi = transitous,
            gtfsRt = gtfsRt,
            apiKeyProvider = { "" },
            nowMs = { fakeClockMs },
            nowDateTime = { currentNow },
        )

        // Built-in bus stop "usp" has stopCode == null -> stopCodeFor resolves METRO/BUS stop code
        val nearNowTrips = repo.fetchJourneys("usp", "u_ssb", currentNow, TimeMode.DEPART)
        assertEquals(1, askedTimes.size)
        assertTrue("Near-now query must use exact 17:34 (not 3-min floored 17:33)", askedTimes.single()!!.startsWith("2026-12-07T17:34"))
        assertEquals("nl-OpenOV_metro_usp", askedPlaces.single().first)
        assertEquals(-3, nearNowTrips.single().firstTransitDepartureDelayMin)
        assertTrue(nearNowTrips.single().hasRealTime)

        // After 50 s (> 45 s near-now TTL) -> must refetch instead of waiting 175 s!
        fakeClockMs += 50_000L
        returnDirectOnly = true
        val directFallback = repo.fetchJourneys("usp", "u_ssb", currentNow, TimeMode.DEPART)
        assertEquals(2, askedTimes.size)
        assertEquals(TransitMode.WALK, directFallback.single().legs.single().mode)
    }

    @Test
    fun fetchJourneysForRefreshIncludesCancelledAndKeepsEarlyShiftedJourneys() = runBlocking {
        val currentNow = LocalDateTime.of(2026, 12, 7, 17, 34)
        val stopA = Station("bus_a", "Stop A", "A", isBusStop = true, location = GeoPoint(52.08, 5.11), stopCode = "nl-OpenOV_a")
        val stopB = Station("bus_b", "Stop B", "B", isBusStop = true, location = GeoPoint(52.09, 5.12), stopCode = "nl-OpenOV_b")
        val transitous = object : StubTransitous() {
            override suspend fun plan(
                fromPlace: String, toPlace: String, time: String?, arriveBy: Boolean?,
                minTransferTime: Int?, additionalTransferTime: Int?, pedestrianProfile: String?,
                maxPreTransitTime: Int?, maxPostTransitTime: Int?, numItineraries: Int?,
                useRoutedTransfers: Boolean?, preTransitModes: String?, postTransitModes: String?,
                pedestrianSpeed: Double?, via: List<String>?,
            ): TransitousPlanResponse {
                // 16 upcoming trips + 1 early-shifted Bus 29 (17:33 actual, planned 17:36) + 1 cancelled Bus 30
                val upcoming = (0 until 16).map { i ->
                    val dep = LocalDateTime.of(2026, 12, 7, 16, 35).plusMinutes(i.toLong())
                    TransitousItineraryDto(
                        legs = listOf(
                            TransitousLegDto(
                                mode = "BUS",
                                tripId = "up-$i",
                                from = TransitousPlaceDto(name = "Stop A", stopId = "nl-OpenOV_a"),
                                to = TransitousPlaceDto(name = "Stop B", stopId = "nl-OpenOV_b"),
                                scheduledStartTime = "${dep}:00Z",
                                startTime = "${dep}:00Z",
                                scheduledEndTime = "${dep.plusMinutes(10)}:00Z",
                                endTime = "${dep.plusMinutes(10)}:00Z",
                                routeShortName = "${100 + i}",
                                realTime = true,
                            ),
                        ),
                    )
                }
                val earlyBus29 = TransitousItineraryDto(
                    legs = listOf(
                        TransitousLegDto(
                            mode = "BUS",
                            tripId = "early-29",
                            from = TransitousPlaceDto(name = "Stop A", stopId = "nl-OpenOV_a"),
                            to = TransitousPlaceDto(name = "Stop B", stopId = "nl-OpenOV_b"),
                            scheduledStartTime = "2026-12-07T16:36:00Z",
                            startTime = "2026-12-07T16:33:00Z",
                            scheduledEndTime = "2026-12-07T16:44:00Z",
                            endTime = "2026-12-07T16:41:00Z",
                            routeShortName = "29",
                            realTime = true,
                        ),
                    ),
                )
                val cancelledBus30 = TransitousItineraryDto(
                    legs = listOf(
                        TransitousLegDto(
                            mode = "BUS",
                            tripId = "cancel-30",
                            from = TransitousPlaceDto(name = "Stop A", stopId = "nl-OpenOV_a"),
                            to = TransitousPlaceDto(name = "Stop B", stopId = "nl-OpenOV_b"),
                            scheduledStartTime = "2026-12-07T16:37:00Z",
                            startTime = "2026-12-07T16:37:00Z",
                            scheduledEndTime = "2026-12-07T16:45:00Z",
                            endTime = "2026-12-07T16:45:00Z",
                            routeShortName = "30",
                            cancelled = true,
                            realTime = true,
                        ),
                    ),
                )
                return TransitousPlanResponse(itineraries = upcoming + earlyBus29 + cancelledBus30)
            }
        }
        val repo = LiveTransitRepository(
            nsApi = StubNsApi(),
            transitousApi = transitous,
            apiKeyProvider = { "" },
            nowDateTime = { currentNow },
        )
        repo.registerDynamicStation(stopA)
        repo.registerDynamicStation(stopB)

        // Normal fetch keeps early Bus 29 even with 16 upcoming trips, and omits cancelled Bus 30.
        val normal = repo.fetchJourneys("bus_a", "bus_b", currentNow, TimeMode.DEPART)
        assertTrue("Early Bus 29 must not be truncated into otherSide", normal.any { it.legs.single().lineName == "Bus 29" })
        assertFalse(normal.any { it.legs.single().lineName == "Bus 30" })

        // Refresh fetch keeps BOTH early Bus 29 AND cancelled Bus 30 without truncating.
        val refreshed = repo.fetchJourneysForRefresh("bus_a", "bus_b", currentNow.minusMinutes(10), TimeMode.DEPART)
        assertTrue(refreshed.any { it.legs.single().lineName == "Bus 29" && it.effectiveDelayMin == -3 })
        assertTrue(refreshed.any { it.legs.single().lineName == "Bus 30" && it.isCancelled })
    }

    @Test
    fun forceRefreshRunsDisruptionsInParallelAndBlocksStaleWriteBackAndPartialFailurePoisoning(): Unit = runBlocking {
        val currentNow = LocalDateTime.of(2026, 12, 7, 17, 30)
        val slowDisruptionGate = CompletableDeferred<Unit>()
        val trip1Started = CompletableDeferred<Unit>()
        val trip1Release = CompletableDeferred<Unit>()
        val tripCalls = AtomicInteger(0)
        var expireTrainInfoCalls = 0
        var emptyNsAndFailMotis = false

        val ns = object : StubNsApi() {
            override suspend fun getDisruptions(isActive: Boolean): List<NsDisruptionDto> {
                slowDisruptionGate.await()
                return emptyList()
            }

            override suspend fun getTrips(
                fromCode: String?, toCode: String?, dateTime: String?, searchForArrival: Boolean?,
                addChangeTime: Int?, searchForAccessibleTrip: Boolean?,
            ): NsTripsResponse {
                if (emptyNsAndFailMotis) return NsTripsResponse(trips = emptyList())
                val callNum = tripCalls.incrementAndGet()
                if (callNum == 1) {
                    trip1Started.complete(Unit)
                    trip1Release.await()
                    return NsTripsResponse(
                        listOf(
                            NsTripDto(
                                uid = "stale-trip",
                                legs = listOf(
                                    NsLegDto(
                                        idx = "0",
                                        product = NsProductDto(number = "3500", categoryCode = "IC"),
                                        origin = NsLegStopDto(name = "Utrecht Centraal", stationCode = "UT", plannedDateTime = "2026-12-07T17:38:00+01:00"),
                                        destination = NsLegStopDto(name = "Eindhoven Centraal", stationCode = "EHV", plannedDateTime = "2026-12-07T18:26:00+01:00"),
                                    ),
                                ),
                            ),
                        ),
                    )
                }
                return NsTripsResponse(
                    listOf(
                        NsTripDto(
                            uid = "fresh-trip",
                            legs = listOf(
                                NsLegDto(
                                    idx = "0",
                                    product = NsProductDto(number = "3500", categoryCode = "IC"),
                                    origin = NsLegStopDto(name = "Utrecht Centraal", stationCode = "UT", plannedDateTime = "2026-12-07T17:38:00+01:00"),
                                    destination = NsLegStopDto(name = "Eindhoven Centraal", stationCode = "EHV", plannedDateTime = "2026-12-07T18:26:00+01:00"),
                                ),
                            ),
                        ),
                    ),
                )
            }
        }
        val failingTransitous = object : StubTransitous() {
            override suspend fun plan(
                fromPlace: String, toPlace: String, time: String?, arriveBy: Boolean?,
                minTransferTime: Int?, additionalTransferTime: Int?, pedestrianProfile: String?,
                maxPreTransitTime: Int?, maxPostTransitTime: Int?, numItineraries: Int?,
                useRoutedTransfers: Boolean?, preTransitModes: String?, postTransitModes: String?,
                pedestrianSpeed: Double?, via: List<String>?,
            ): TransitousPlanResponse = throw IOException("transitous down")
        }
        val repo = LiveTransitRepository(
            nsApi = ns,
            transitousApi = failingTransitous,
            apiKeyProvider = { "key" },
            nowDateTime = { currentNow },
            onExpireTrainInfo = { expireTrainInfoCalls++ },
        )

        withTimeout(3_000L) {
            // 1. Start pre-refresh request; expireJourneys() + forceRefresh() supersede it without blocking on disruptions.
            val staleJob = async(Dispatchers.Default) { repo.fetchJourneys("ut", "ehv", currentNow, TimeMode.DEPART) }
            trip1Started.await()
            repo.forceRefresh() // Must return immediately even while slowDisruptionGate is unresolved!
            assertEquals(1, expireTrainInfoCalls)
            val fresh = repo.fetchJourneys("ut", "ehv", currentNow, TimeMode.DEPART)
            assertEquals("fresh-trip", fresh.single().id)
            // Release stale pre-refresh request -> must NOT overwrite fresh-trip in cache!
            trip1Release.complete(Unit)
            staleJob.await()
            val cachedAfterStale = repo.fetchJourneys("ut", "ehv", currentNow, TimeMode.DEPART)
            assertEquals("fresh-trip", cachedAfterStale.single().id)

            // 2. Partial source failure (C1): NS returns empty + Transitous fails -> OFFLINE and preserves fresh-trip!
            repo.expireJourneys()
            emptyNsAndFailMotis = true
            val duringOutage = repo.fetchJourneys("ut", "ehv", currentNow, TimeMode.DEPART)
            assertEquals(DataSourceStatus.OFFLINE, repo.dataSourceForRoute("ut", "ehv"))
            assertEquals("Offline fallback must be preserved (never poisoned by emptyList)", "fresh-trip", duringOutage.single().id)
            slowDisruptionGate.complete(Unit)
            Unit
        }
    }

    @Test
    fun mergeSignatureDeduplicatesSameTrainAcrossIcAndSprAndSevereDisruptionQueriesTransitous() = runBlocking {
        val currentNow = LocalDateTime.of(2026, 12, 7, 17, 30)
        var transitousPlanCalls = 0
        val ns = object : StubNsApi() {
            override suspend fun getDisruptions(isActive: Boolean) = listOf(
                NsDisruptionDto(
                    id = "sev-1",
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

            override suspend fun getTrips(
                fromCode: String?, toCode: String?, dateTime: String?, searchForArrival: Boolean?,
                addChangeTime: Int?, searchForAccessibleTrip: Boolean?,
            ) = NsTripsResponse(
                listOf(
                    NsTripDto(
                        uid = "ns-ic-3500",
                        legs = listOf(
                            NsLegDto(
                                idx = "0",
                                product = NsProductDto(number = "3500", categoryCode = "IC"),
                                origin = NsLegStopDto(name = "Utrecht Centraal", stationCode = "UT", plannedDateTime = "2026-12-07T17:38:00+01:00"),
                                destination = NsLegStopDto(name = "Eindhoven Centraal", stationCode = "EHV", plannedDateTime = "2026-12-07T18:26:00+01:00"),
                            ),
                        ),
                    ),
                ),
            )
        }
        val transitous = object : StubTransitous() {
            override suspend fun plan(
                fromPlace: String, toPlace: String, time: String?, arriveBy: Boolean?,
                minTransferTime: Int?, additionalTransferTime: Int?, pedestrianProfile: String?,
                maxPreTransitTime: Int?, maxPostTransitTime: Int?, numItineraries: Int?,
                useRoutedTransfers: Boolean?, preTransitModes: String?, postTransitModes: String?,
                pedestrianSpeed: Double?, via: List<String>?,
            ): TransitousPlanResponse {
                transitousPlanCalls++
                return TransitousPlanResponse(
                    itineraries = listOf(
                        // Duplicate of NS IC 3500 classified by MOTIS as Sprinter (REGIONAL_RAIL without "Intercity" name)
                        TransitousItineraryDto(
                            legs = listOf(
                                TransitousLegDto(
                                    mode = "REGIONAL_RAIL",
                                    from = TransitousPlaceDto(name = "Utrecht Centraal", stopId = "ut"),
                                    to = TransitousPlaceDto(name = "Eindhoven Centraal", stopId = "ehv"),
                                    scheduledStartTime = "2026-12-07T16:38:00Z",
                                    startTime = "2026-12-07T16:38:00Z",
                                    scheduledEndTime = "2026-12-07T17:26:00Z",
                                    endTime = "2026-12-07T17:26:00Z",
                                    routeShortName = "Sprinter",
                                    tripShortName = "3500",
                                    agencyName = "NS",
                                ),
                            ),
                        ),
                        // Bus detour around the severe rail disruption
                        TransitousItineraryDto(
                            legs = listOf(
                                TransitousLegDto(
                                    mode = "BUS",
                                    from = TransitousPlaceDto(name = "Utrecht CS", stopId = "nl-b1"),
                                    to = TransitousPlaceDto(name = "Eindhoven CS", stopId = "nl-b2"),
                                    scheduledStartTime = "2026-12-07T16:40:00Z",
                                    startTime = "2026-12-07T16:40:00Z",
                                    scheduledEndTime = "2026-12-07T18:00:00Z",
                                    endTime = "2026-12-07T18:00:00Z",
                                    routeShortName = "401",
                                    agencyName = "U-OV",
                                ),
                            ),
                        ),
                    ),
                )
            }
        }
        val repo = LiveTransitRepository(
            nsApi = ns,
            transitousApi = transitous,
            apiKeyProvider = { "key" },
            nowDateTime = { currentNow },
        )
        repo.forceRefresh()
        withTimeout(2_000L) {
            while (repo.activeDisruptionDetails().isEmpty()) delay(5)
        }
        val trips = repo.fetchJourneys("ut", "ehv", currentNow, TimeMode.DEPART)
        assertEquals("Active severe NS disruption on route must trigger Transitous fallback", 1, transitousPlanCalls)
        assertEquals("NS IC 3500 and MOTIS SPR 3500 must deduplicate, leaving train + bus detour", 2, trips.size)
        assertEquals(1, trips.count { it.transitLegs.single().trainNumber == "3500" })
        assertEquals(1, trips.count { it.transitLegs.single().mode == TransitMode.BUS })
    }

    @Test
    fun cachingNsTrainInfoServiceExpireClearsDynamicEntriesAndKeepsTracks() = runBlocking {
        val vehicleCalls = AtomicInteger(0)
        val trackCalls = AtomicInteger(0)
        val delegate = object : NsTrainInfoService {
            override suspend fun getJourney(trainNumber: String) = NsJourneyResponse()
            override suspend fun getTrack(stationCodes: String): NsTrackResponse {
                trackCalls.incrementAndGet()
                return NsTrackResponse()
            }
            override suspend fun getComposition(trainNumber: String) = NsCompositionDto()
            override suspend fun getVehicles(): NsVehiclesResponse {
                vehicleCalls.incrementAndGet()
                return NsVehiclesResponse()
            }
            override suspend fun getOvFiets(stationCode: String) = NsOvFietsResponse()
            override suspend fun getStationPlaces(type: String, query: String) = NsPlacesResponse()
        }
        val service = CachingNsTrainInfoService(delegate, nowMs = { 10_000L })
        service.getVehicles()
        service.getTrack("UT,EHV")
        assertEquals(1, vehicleCalls.get())
        assertEquals(1, trackCalls.get())

        service.expire()
        service.getVehicles()
        service.getTrack("UT,EHV")
        assertEquals("Dynamic vehicles cache must be cleared on expire()", 2, vehicleCalls.get())
        assertEquals("Static track geometry must survive expire()", 1, trackCalls.get())
    }
}
