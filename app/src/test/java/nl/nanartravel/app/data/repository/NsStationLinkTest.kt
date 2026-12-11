package nl.nanartravel.app.data.repository

import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.test.runTest
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.remote.NsApiMappers
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.NsArrivalsResponse
import nl.nanartravel.app.data.remote.NsDepartureDto
import nl.nanartravel.app.data.remote.NsDeparturesPayload
import nl.nanartravel.app.data.remote.NsDeparturesResponse
import nl.nanartravel.app.data.remote.NsDisruptionDto
import nl.nanartravel.app.data.remote.NsProductDto
import nl.nanartravel.app.data.remote.NsStationDto
import nl.nanartravel.app.data.remote.NsStationIndex
import nl.nanartravel.app.data.remote.NsStationNamesDto
import nl.nanartravel.app.data.remote.NsStationsResponse
import nl.nanartravel.app.data.remote.NsTripsResponse
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousGeocodeMatchDto
import nl.nanartravel.app.data.remote.TransitousItineraryDto
import nl.nanartravel.app.data.remote.TransitousPlanResponse
import nl.nanartravel.app.data.remote.TransitousStoptimesResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NsStationLinkTest {

    private val dordrecht = NsStationDto(
        code = "DDR",
        land = "NL",
        lat = 51.8072,
        lng = 4.6683,
        namen = NsStationNamesDto(kort = "Dordrecht", middel = "Dordrecht", lang = "Dordrecht"),
    )
    private val alphen = NsStationDto(
        code = "APN",
        land = "NL",
        lat = 52.1244,
        lng = 4.6578,
        namen = NsStationNamesDto(kort = "Alphen", middel = "Alphen a/d Rijn", lang = "Alphen aan den Rijn"),
    )
    private val aachen = NsStationDto(code = "AC", land = "D", lat = 50.77, lng = 6.09, namen = NsStationNamesDto(lang = "Aachen Hbf"))
    private val index = NsStationIndex(listOf(dordrecht, alphen, aachen))

    private fun train(name: String, location: GeoPoint? = null) = Station("de-1", name, name, location = location, stopCode = "de-1")

    @Test
    fun aStationIsLinkedByItsName() {
        assertEquals("DDR", index.codeFor(train("Dordrecht")))
        assertEquals("APN", index.codeFor(train("Alphen a/d Rijn")))
        assertEquals("APN", index.codeFor(train("Station Alphen aan den Rijn")))
    }

    @Test
    fun anUnknownNameIsLinkedByPositionOnlyWhenRightNextToIt() {
        assertEquals("DDR", index.codeFor(train("Dordrecht NS", GeoPoint(51.8075, 4.6685))))
        assertNull(index.codeFor(train("Dordrecht Zuid", GeoPoint(51.79, 4.67))))
        assertNull(index.codeFor(train("Nergens")))
    }

    @Test
    fun onlyTrainStationsInTheNetherlandsAreLinked() {
        assertNull(index.codeFor(train("Aachen Hbf")))
        assertNull(index.codeFor(train("Dordrecht").copy(isBusStop = true)))
        assertNull(index.codeFor(train("Dordrecht").copy(isAddress = true)))
    }

    private open class FakeNs(private val failStations: Boolean = false) : NsApiService {
        val boards = mutableListOf<String>()

        override suspend fun getStations(): NsStationsResponse {
            if (failStations) throw IOException("offline")
            return NsStationsResponse(
                listOf(NsStationDto(code = "DDR", land = "NL", namen = NsStationNamesDto(lang = "Dordrecht"))),
            )
        }

        override suspend fun getDepartures(stationCode: String, maxJourneys: Int): NsDeparturesResponse {
            boards += stationCode
            return NsDeparturesResponse(
                NsDeparturesPayload(
                    listOf(
                        NsDepartureDto(
                            direction = "Roosendaal",
                            plannedDateTime = "2026-11-05T09:00:00+01:00",
                            product = NsProductDto(number = "2200", categoryCode = "IC"),
                        ),
                    ),
                ),
            )
        }

        override suspend fun getArrivals(stationCode: String, maxJourneys: Int) = NsArrivalsResponse()

        open override suspend fun getTrips(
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

        override suspend fun getDisruptions(isActive: Boolean) = emptyList<NsDisruptionDto>()

        override suspend fun getStationDisruptions(stationCode: String) = emptyList<NsDisruptionDto>()
    }

    private class OneStopGeocoder : TransitousApiService {
        override suspend fun geocode(text: String, language: String, place: String?, placeBias: Double?) = listOf(
            TransitousGeocodeMatchDto(
                type = "STOP",
                id = "de-ddr",
                name = "Dordrecht",
                lat = 51.8,
                lon = 4.67,
                modes = listOf("REGIONAL_RAIL"),
                country = "NL",
            ),
        )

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
        ) = TransitousPlanResponse()

        override suspend fun stoptimes(stopId: String, time: String?, count: Int) = TransitousStoptimesResponse()
        override suspend fun nearbyStoptimes(center: String, radius: Int, count: Int) = TransitousStoptimesResponse()
        override suspend fun trip(tripId: String) = TransitousItineraryDto()
    }

    private val time = LocalDateTime.of(2026, 11, 5, 8, 50)

    @Test
    fun aSearchedStationGetsItsBoardFromNs() = runTest {
        val ns = FakeNs()
        val repo = LiveTransitRepository(nsApi = ns, transitousApi = OneStopGeocoder(), apiKeyProvider = { "key" })
        val found = repo.searchStations("Dordrecht").single { it.name == "Dordrecht" }
        assertEquals("DDR", found.nsCode)

        repo.fetchDepartures(found.id, time)
        assertEquals(listOf("DDR"), ns.boards)
        assertEquals(DataSourceStatus.LIVE_NS, repo.dataSourceForStation(found.id))
    }

    @Test
    fun withoutTheNsListASearchedStationStillWorks() = runTest {
        val repo = LiveTransitRepository(nsApi = FakeNs(failStations = true), transitousApi = OneStopGeocoder(), apiKeyProvider = { "key" })
        val found = repo.searchStations("Dordrecht").single { it.name == "Dordrecht" }
        assertNull(found.nsCode)
        assertEquals("de-ddr", found.stopCode)
    }

    @Test
    fun aRouteFromAGpsPositionWithoutTrainsNeverAsksNs() {
        var asked = false
        val ns = object : FakeNs() {
            override suspend fun getTrips(
                fromCode: String?,
                toCode: String?,
                dateTime: String?,
                searchForArrival: Boolean?,
                addChangeTime: Int?,
                searchForAccessibleTrip: Boolean?,
            ): NsTripsResponse {
                asked = true
                return NsTripsResponse()
            }
        }
        val repo = LiveTransitRepository(nsApi = ns, transitousApi = OneStopGeocoder(), apiKeyProvider = { "key" })
        repo.registerDynamicStation(
            Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", location = GeoPoint(52.08, 5.14), isCurrentLocation = true),
        )
        runBlocking { repo.fetchJourneys(Station.CURRENT_LOCATION_ID, "ehv", time, TimeMode.DEPART) }
        assertTrue(!asked)
    }

    @Test
    fun onlyARealForecastBecomesACrowdLevel() {
        assertEquals(CrowdLevel.QUIET, NsApiMappers.mapCrowd("LOW"))
        assertEquals(CrowdLevel.MEDIUM, NsApiMappers.mapCrowd("MEDIUM"))
        assertEquals(CrowdLevel.BUSY, NsApiMappers.mapCrowd("HIGH"))
        assertNull(NsApiMappers.mapCrowd(null))
        assertNull(NsApiMappers.mapCrowd("UNKNOWN"))
        assertEquals(Operator.NS, NsApiMappers.mapOperator("NS", null))
    }
}
