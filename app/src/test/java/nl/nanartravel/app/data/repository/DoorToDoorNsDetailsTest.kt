package nl.nanartravel.app.data.repository

import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.remote.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DoorToDoorNsDetailsTest {
    private class FakeNs(private val failTrips: Boolean = false) : NsApiService {
        val asked = mutableListOf<Pair<String?, String?>>()

        override suspend fun getStations() = NsStationsResponse(
            listOf(
                NsStationDto(code = "UT", land = "NL", namen = NsStationNamesDto(lang = "Utrecht Centraal")),
                NsStationDto(code = "EHV", land = "NL", namen = NsStationNamesDto(lang = "Eindhoven Centraal")),
            ),
        )

        override suspend fun getDepartures(stationCode: String, maxJourneys: Int) = NsDeparturesResponse()

        override suspend fun getArrivals(stationCode: String, maxJourneys: Int) = NsArrivalsResponse()

        override suspend fun getTrips(
            fromCode: String?,
            toCode: String?,
            dateTime: String?,
            searchForArrival: Boolean?,
            addChangeTime: Int?,
            searchForAccessibleTrip: Boolean?,
        ): NsTripsResponse {
            asked += fromCode to toCode
            if (failTrips) throw IOException("offline")
            return NsTripsResponse(
                listOf(
                    NsTripDto(
                        status = "NORMAL",
                        crowdForecast = "HIGH",
                        productFare = NsProductFareDto(priceInCents = 1910),
                        legs = listOf(
                            NsLegDto(
                                product = NsProductDto(number = "303941", categoryCode = "IC"),
                                origin = NsLegStopDto(name = "Utrecht Centraal", plannedDateTime = "2026-11-05T12:14:00+0100", plannedTrack = "18"),
                                destination = NsLegStopDto(name = "Eindhoven Centraal", plannedDateTime = "2026-11-05T13:03:00+0100", plannedTrack = "2"),
                            ),
                        ),
                    ),
                ),
            )
        }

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

        override suspend fun getDisruptions(isActive: Boolean) = emptyList<NsDisruptionDto>()

        override suspend fun getStationDisruptions(stationCode: String) = emptyList<NsDisruptionDto>()
    }

    private object OneTrainPlanner : TransitousApiService {
        override suspend fun geocode(text: String, language: String, place: String?, placeBias: Double?) =
            emptyList<TransitousGeocodeMatchDto>()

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
        ) = TransitousPlanResponse(
            itineraries = listOf(
                TransitousItineraryDto(
                    legs = listOf(
                        TransitousLegDto(
                            mode = "WALK",
                            from = TransitousPlaceDto(name = "START", lat = 52.08, lon = 5.14),
                            to = TransitousPlaceDto(name = "Utrecht Centraal", stopId = "nl-ut", lat = 52.089, lon = 5.11),
                            startTime = "2026-11-05T11:00:00Z",
                            endTime = "2026-11-05T11:10:00Z",
                        ),
                        TransitousLegDto(
                            mode = "REGIONAL_RAIL",
                            from = TransitousPlaceDto(name = "Utrecht Centraal", stopId = "nl-ut", lat = 52.089, lon = 5.11),
                            to = TransitousPlaceDto(name = "Eindhoven Centraal", stopId = "nl-ehv", lat = 51.443, lon = 5.48),
                            startTime = "2026-11-05T11:14:00Z",
                            endTime = "2026-11-05T12:03:00Z",
                            routeShortName = "Intercity",
                            agencyName = "NS",
                            tripShortName = "3941",
                        ),
                    ),
                ),
            ),
        )

        override suspend fun stoptimes(stopId: String, time: String?, count: Int) = TransitousStoptimesResponse()
        override suspend fun nearbyStoptimes(center: String, radius: Int, count: Int) = TransitousStoptimesResponse()
        override suspend fun trip(tripId: String) = TransitousItineraryDto()
    }

    private fun search(ns: FakeNs) = LiveTransitRepository(nsApi = ns, transitousApi = OneTrainPlanner, apiKeyProvider = { "key" }).run {
        registerDynamicStation(Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", location = GeoPoint(52.08, 5.14), isCurrentLocation = true))
        registerDynamicStation(Station("adres", "de Rondom 1", "de Rondom 1", location = GeoPoint(51.4465, 5.4902), isAddress = true))
        runBlocking {
            fetchJourneys(Station.CURRENT_LOCATION_ID, "adres", LocalDateTime.of(2026, 11, 5, 11, 55), TimeMode.DEPART)
        }.single()
    }

    @Test
    fun aGpsRouteGetsNsDetailsByAskingAboutItsStationsOnly() {
        val ns = FakeNs()
        val journey = search(ns)
        assertEquals(listOf("UT" to "EHV"), ns.asked)
        val train = journey.transitLegs.single()
        assertEquals(CrowdLevel.BUSY, train.crowd)
        assertEquals("18", train.departurePlatform)
        assertEquals(1910, journey.fareCents)
        assertFalse(journey.fareIsEstimate)
    }

    @Test
    fun withoutNsTheRouteStillComesFromTransitous() {
        val train = search(FakeNs(failTrips = true)).transitLegs.single()
        assertEquals("Intercity", train.lineName)
        assertNull(train.crowd)
    }

    /** Counts the searches that reach Transitous, and from where. */
    private class CountingPlanner : TransitousApiService by OneTrainPlanner {
        val origins = mutableListOf<String>()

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
            origins += fromPlace
            return OneTrainPlanner.plan(
                fromPlace, toPlace, time, arriveBy, minTransferTime, additionalTransferTime,
                pedestrianProfile, maxPreTransitTime, maxPostTransitTime, numItineraries,
                useRoutedTransfers, preTransitModes, postTransitModes, pedestrianSpeed, via,
            )
        }
    }

    @Test
    fun aMovedGpsPositionIsPlannedAgainAndGpsJitterIsNot() {
        val planner = CountingPlanner()
        val repo = LiveTransitRepository(nsApi = FakeNs(failTrips = true), transitousApi = planner, apiKeyProvider = { "key" })
        repo.registerDynamicStation(Station("adres", "de Rondom 1", "de Rondom 1", location = GeoPoint(51.4465, 5.4902), isAddress = true))
        val searchFrom = { lat: Double, lng: Double ->
            repo.registerDynamicStation(
                Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", location = GeoPoint(lat, lng), isCurrentLocation = true),
            )
            runBlocking {
                repo.fetchJourneys(Station.CURRENT_LOCATION_ID, "adres", LocalDateTime.of(2026, 11, 5, 11, 55), TimeMode.DEPART)
            }
        }

        searchFrom(52.0800, 5.1400)
        searchFrom(52.08004, 5.14004)
        assertEquals("a few metres of jitter is the same place", 1, planner.origins.size)

        searchFrom(52.0900, 5.1400)
        assertEquals("a kilometre further is a new search", 2, planner.origins.size)
        assertEquals("52.09,5.14", planner.origins.last())
    }
}
