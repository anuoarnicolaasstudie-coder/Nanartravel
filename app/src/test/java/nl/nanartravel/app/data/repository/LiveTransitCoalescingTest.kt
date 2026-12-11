package nl.nanartravel.app.data.repository

import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.remote.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTransitCoalescingTest {

    private val time = LocalDateTime.of(2026, 11, 10, 9, 0)

    private open class BaseNsApi : NsApiService {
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

    private fun nsTrip(uid: String, depIso: String, arrIso: String, changePossible: Boolean = true) = NsTripDto(
        uid = uid,
        status = "NORMAL",
        legs = listOf(
            NsLegDto(
                idx = "0",
                direction = "Eindhoven",
                changePossible = changePossible,
                product = NsProductDto(number = uid.filter(Char::isDigit).ifEmpty { "3500" }, categoryCode = "IC"),
                origin = NsLegStopDto(name = "Utrecht Centraal", stationCode = "UT", plannedDateTime = depIso),
                destination = NsLegStopDto(name = "Eindhoven Centraal", stationCode = "EHV", plannedDateTime = arrIso),
            ),
        ),
    )

    @Test
    fun concurrentFetchJourneysCoalesceIntoSingleNetworkRequest() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val calls = AtomicInteger(0)
        val ns = object : BaseNsApi() {
            override suspend fun getTrips(
                fromCode: String?, toCode: String?, dateTime: String?, searchForArrival: Boolean?,
                addChangeTime: Int?, searchForAccessibleTrip: Boolean?,
            ): NsTripsResponse {
                calls.incrementAndGet()
                started.complete(Unit)
                gate.await()
                return NsTripsResponse(listOf(nsTrip("ic-1", "2026-11-10T09:05:00+01:00", "2026-11-10T09:55:00+01:00")))
            }
        }
        val repo = LiveTransitRepository(nsApi = ns, apiKeyProvider = { "key" })
        withTimeout(5_000L) {
            val d1 = async(Dispatchers.Default) { repo.fetchJourneys("ut", "ehv", time, TimeMode.DEPART) }
            started.await()
            val d2 = async(Dispatchers.Default) { repo.fetchJourneys("ut", "ehv", time, TimeMode.DEPART) }
            val d3 = async(Dispatchers.Default) { repo.fetchJourneys("ut", "ehv", time, TimeMode.DEPART) }
            kotlinx.coroutines.delay(25)
            gate.complete(Unit)
            val results = awaitAll(d1, d2, d3)
            assertEquals("Three concurrent callers must share one HTTP request", 1, calls.get())
            assertTrue(results.all { it.size == 1 && it.single().id == "ic-1" })
        }
    }

    @Test
    fun viableTripsAreNotTruncatedByEarlierBrokenConnectionsInMerge() = runBlocking {
        // 16 early broken (missed connection) trips followed by 2 viable trips must never drop the viable ones.
        val broken = (0 until 16).map { i ->
            val dep = LocalDateTime.of(2026, 11, 10, 9, 1).plusMinutes(i.toLong())
            nsTrip("broken-$i", "${dep}:00+01:00", "${dep.plusMinutes(40)}:00+01:00", changePossible = false)
        }
        val viable = listOf(
            nsTrip("ok-1", "2026-11-10T09:30:00+01:00", "2026-11-10T10:15:00+01:00", changePossible = true),
            nsTrip("ok-2", "2026-11-10T09:45:00+01:00", "2026-11-10T10:30:00+01:00", changePossible = true),
        )
        val ns = object : BaseNsApi() {
            override suspend fun getTrips(
                fromCode: String?, toCode: String?, dateTime: String?, searchForArrival: Boolean?,
                addChangeTime: Int?, searchForAccessibleTrip: Boolean?,
            ) = NsTripsResponse(broken + viable)
        }
        val repo = LiveTransitRepository(nsApi = ns, apiKeyProvider = { "key" })
        val result = repo.fetchJourneys("ut", "ehv", time, TimeMode.DEPART)
        assertTrue("Viable trip ok-1 must survive truncation", result.any { it.id == "ok-1" })
        assertTrue("Viable trip ok-2 must survive truncation", result.any { it.id == "ok-2" })
    }

    @Test
    fun arriveModeMergeKeepsTripsArrivingClosestToDeadline() = runBlocking {
        // 18 trips arriving every 5 minutes from 08:00 to 09:25; asking to ARRIVE by 09:00 must keep 08:55 and 09:00.
        val trips = (0 until 18).map { i ->
            val arr = LocalDateTime.of(2026, 11, 10, 8, 0).plusMinutes(i * 5L)
            val dep = arr.minusMinutes(45)
            nsTrip("t-$i", "${dep}:00+01:00", "${arr}:00+01:00")
        }
        val ns = object : BaseNsApi() {
            override suspend fun getTrips(
                fromCode: String?, toCode: String?, dateTime: String?, searchForArrival: Boolean?,
                addChangeTime: Int?, searchForAccessibleTrip: Boolean?,
            ) = NsTripsResponse(trips)
        }
        val repo = LiveTransitRepository(nsApi = ns, apiKeyProvider = { "key" })
        val result = repo.fetchJourneys("ut", "ehv", LocalDateTime.of(2026, 11, 10, 9, 0), TimeMode.ARRIVE)
        assertTrue("Must retain the 09:00 arrival trip", result.any { it.id == "t-12" })
        assertTrue("Must retain the 08:55 arrival trip", result.any { it.id == "t-11" })
    }

    @Test
    fun nearbyDeparturesCacheSeparatesMovedGpsCells() = runBlocking {
        val centers = mutableListOf<String>()
        val transitous = object : TransitousApiService {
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
            override suspend fun nearbyStoptimes(center: String, radius: Int, count: Int): TransitousStoptimesResponse {
                centers += center
                return TransitousStoptimesResponse(
                    stopTimes = listOf(
                        TransitousStopEventDto(
                            place = TransitousPlaceDto(name = "Stop@$center", scheduledDeparture = "2026-11-10T08:05:00Z", departure = "2026-11-10T08:05:00Z"),
                            mode = "BUS",
                            routeShortName = "28",
                            headsign = "Centraal",
                            tripId = "trip-$center",
                        ),
                    ),
                )
            }
            override suspend fun trip(tripId: String) = TransitousItineraryDto()
        }
        val repo = LiveTransitRepository(nsApi = BaseNsApi(), transitousApi = transitous, apiKeyProvider = { "" })
        val gps1 = Station(Station.CURRENT_LOCATION_ID, "Near me", "Near me", location = GeoPoint(52.080, 5.110), isCurrentLocation = true)
        repo.registerDynamicStation(gps1)
        val deps1 = repo.fetchDepartures(Station.CURRENT_LOCATION_ID, time)
        val deps1Cached = repo.fetchDepartures(Station.CURRENT_LOCATION_ID, time)
        assertEquals(1, centers.size)
        assertEquals(deps1.single().tripId, deps1Cached.single().tripId)

        val gps2 = gps1.copy(location = GeoPoint(52.095, 5.125))
        repo.registerDynamicStation(gps2)
        val deps2 = repo.fetchDepartures(Station.CURRENT_LOCATION_ID, time)
        assertEquals("Moving > 1 km must fetch a fresh nearby board", 2, centers.size)
        assertTrue(deps2.single().tripId.contains("52.095"))
    }

    @Test
    fun cachingNsTrainInfoServiceCoalescesAndRespectsTtlAndBoundsSize() = runBlocking {
        var now = 1_000L
        val vehicleCalls = AtomicInteger(0)
        val compCalls = AtomicInteger(0)
        val trackCalls = AtomicInteger(0)
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val stub = object : NsTrainInfoService {
            override suspend fun getJourney(trainNumber: String) = NsJourneyResponse()
            override suspend fun getTrack(stationCodes: String): NsTrackResponse {
                trackCalls.incrementAndGet()
                return NsTrackResponse()
            }
            override suspend fun getComposition(trainNumber: String): NsCompositionDto {
                compCalls.incrementAndGet()
                return NsCompositionDto(lengteInMeters = 160)
            }
            override suspend fun getVehicles(): NsVehiclesResponse {
                if (vehicleCalls.incrementAndGet() == 1) {
                    started.complete(Unit)
                    gate.await()
                }
                return NsVehiclesResponse()
            }
            override suspend fun getOvFiets(stationCode: String) = NsOvFietsResponse()
            override suspend fun getStationPlaces(type: String, query: String) = NsPlacesResponse()
        }
        val cached = CachingNsTrainInfoService(stub, nowMs = { now })
        withTimeout(5_000L) {
            val v1 = async(Dispatchers.Default) { cached.getVehicles() }
            started.await()
            val v2 = async(Dispatchers.Default) { cached.getVehicles() }
            kotlinx.coroutines.delay(25)
            gate.complete(Unit)
            awaitAll(v1, v2)
            assertEquals("Concurrent getVehicles must coalesce", 1, vehicleCalls.get())

            cached.getVehicles()
            assertEquals("Fresh cache hit avoids refetch", 1, vehicleCalls.get())
            now += 15_000L
            cached.getVehicles()
            assertEquals("Expired TTL refetches", 2, vehicleCalls.get())

            cached.getComposition("3525")
            cached.getComposition("3525")
            assertEquals("Composition is cached across calls", 1, compCalls.get())

            // Exceed 128 permanent track entries: oldest entry ("UT,0") must be evicted so cache stays bounded.
            for (i in 0 until 135) {
                now += 10L
                cached.getTrack("UT,$i")
            }
            assertEquals(135, trackCalls.get())
            cached.getTrack("UT,0")
            assertEquals("Oldest track entry should have been evicted once cap was reached", 136, trackCalls.get())
        }
    }
}
