package nl.nanartravel.app.data.repository

import kotlinx.coroutines.test.runTest
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.remote.TransitousAreaDto
import nl.nanartravel.app.data.remote.TransitousGeocodeMatchDto
import nl.nanartravel.app.data.remote.TransitousItineraryDto
import nl.nanartravel.app.data.remote.TransitousPlanResponse
import nl.nanartravel.app.data.remote.TransitousStoptimesResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationSearchTest {

    private class FakeGeocoder(private val results: List<TransitousGeocodeMatchDto>) : TransitousApiService {
        var askedPlace: String? = null

        override suspend fun geocode(text: String, language: String, place: String?, placeBias: Double?): List<TransitousGeocodeMatchDto> {
            askedPlace = place
            return results
        }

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

    private fun address(name: String, town: String, lat: Double = 52.0) = TransitousGeocodeMatchDto(
        type = "ADDRESS",
        id = "",
        name = name,
        lat = lat,
        lon = 5.0,
        country = "NL",
        areas = listOf(
            TransitousAreaDto("Nederland", 2),
            TransitousAreaDto("Utrecht", 4),
            TransitousAreaDto(town, 8),
        ),
    )

    private fun stop(name: String, id: String, country: String? = "NL") = TransitousGeocodeMatchDto(
        type = "STOP",
        id = id,
        name = name,
        lat = 52.0,
        lon = 5.0,
        modes = listOf("BUS"),
        country = country,
    )

    private fun repoWith(vararg results: TransitousGeocodeMatchDto): Pair<LiveTransitRepository, FakeGeocoder> {
        val api = FakeGeocoder(results.toList())
        return LiveTransitRepository(transitousApi = api, apiKeyProvider = { "" }) to api
    }

    @Test
    fun placesAbroadAreLeftOut() = runTest {
        val abroad = stop("Rotonde", "fr-1", country = "FR")
        val (repo, _) = repoWith(abroad, stop("Bant, Rotonde", "nl-1"))
        assertEquals(listOf("Bant, Rotonde"), repo.searchStations("Rotonde").map { it.name })
    }

    @Test
    fun aResultWithoutACountryIsJudgedByItsPosition() = runTest {
        val brazil = TransitousGeocodeMatchDto(type = "PLACE", id = "br", name = "Vila de Rondom", lat = -10.9, lon = -61.9)
        val utrecht = TransitousGeocodeMatchDto(type = "PLACE", id = "ut-p", name = "De Rondom", lat = 52.1, lon = 5.1)
        val (repo, _) = repoWith(brazil, utrecht)
        assertEquals(listOf("De Rondom"), repo.searchStations("Rondom").map { it.shortName })
    }

    @Test
    fun theSameStreetInTwoTownsStaysTwoPlaces() = runTest {
        val (repo, _) = repoWith(address("Hoofdstraat 1", "Driebergen"), address("Hoofdstraat 1", "Hoogeveen", lat = 52.7))
        val results = repo.searchStations("Hoofdstraat 1")
        assertEquals(listOf("Hoofdstraat 1, Driebergen", "Hoofdstraat 1, Hoogeveen"), results.map { it.name })
        assertEquals(52.7, repo.station(results[1].id)!!.location!!.lat, 1e-6)
    }

    @Test
    fun aTownIsNotAddedTwice() = runTest {
        val (repo, _) = repoWith(address("Dordrecht", "Dordrecht"))
        assertEquals("Dordrecht", repo.searchStations("Dordrecht").single().name)
    }

    @Test
    fun stopsComeBeforeAddressesAndABuiltInStationIsNotListedTwice() = runTest {
        val (repo, _) = repoWith(address("Eindhovenweg", "Waalre"), stop("Eindhoven Centraal", "de-2"))
        val results = repo.searchStations("Eindhoven Centraal")
        assertEquals("ehv", results.first().id)
        assertEquals(1, results.count { it.name == "Eindhoven Centraal" })
        assertTrue(results.last().isAddress)
    }

    @Test
    fun aStationIsNotHiddenByACityOfTheSameName() = runTest {
        val city = address("Dordrecht", "Dordrecht").copy(type = "PLACE", id = "relation/1")
        val (repo, _) = repoWith(city, stop("Dordrecht", "nl-ddr"), stop("Dordrecht Zuid", "nl-ddzd"))
        val results = repo.searchStations("Dordrecht")
        assertEquals(listOf("nl-ddr", "nl-ddzd"), results.map { it.id })
        assertTrue(results.first().isTransitStop)
    }

    @Test
    fun aSearchLooksNearTheTravellerOnceTheirPositionIsKnown() = runTest {
        val (repo, api) = repoWith()
        repo.searchStations("Rotonde")
        assertEquals("52.2,5.3", api.askedPlace)

        repo.registerDynamicStation(
            Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", location = GeoPoint(51.44, 5.48), isCurrentLocation = true),
        )
        repo.searchStations("Rotonde")
        assertEquals("51.44,5.48", api.askedPlace)
    }

    @Test
    fun searchResultsCanBeFoundButDoNotPileUpInTheLists() = runTest {
        val (repo, _) = repoWith(stop("Bant, Rotonde", "nl-1"), address("Hoofdstraat 1", "Driebergen"))
        repo.searchStations("Rotonde")
        assertNotNull(repo.station("nl-1"))
        assertFalse(repo.boardStations.any { it.id == "nl-1" })
        assertFalse(repo.stations.any { it.id == "nl-1" })

        repo.registerDynamicStation(repo.station("nl-1")!!)
        assertTrue(repo.boardStations.any { it.id == "nl-1" })
    }

    @Test
    fun aChosenAddressIsNotOfferedAsADepartureBoard() = runTest {
        val (repo, _) = repoWith(address("Hoofdstraat 1", "Driebergen"))
        val found = repo.searchStations("Hoofdstraat 1").single()
        repo.registerDynamicStation(found)
        assertFalse(repo.boardStations.any { it.id == found.id })
    }
}
