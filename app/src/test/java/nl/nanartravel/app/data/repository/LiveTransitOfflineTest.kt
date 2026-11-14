package nl.nanartravel.app.data.repository

import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.NsArrivalsResponse
import nl.nanartravel.app.data.remote.NsDepartureDto
import nl.nanartravel.app.data.remote.NsDeparturesPayload
import nl.nanartravel.app.data.remote.NsDeparturesResponse
import nl.nanartravel.app.data.remote.NsDisruptionDto
import nl.nanartravel.app.data.remote.NsLegDto
import nl.nanartravel.app.data.remote.NsLegStopDto
import nl.nanartravel.app.data.remote.NsProductDto
import nl.nanartravel.app.data.remote.NsTripDto
import nl.nanartravel.app.data.remote.NsTripsResponse
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The promise that matters: a traveller sees live data, or is told there is none. Never sample data. */
class LiveTransitOfflineTest {

    private class SwitchableNsApi(var online: Boolean = true, var noJourneys: Boolean = false) : NsApiService {
        var tripCalls = 0

        override suspend fun getDepartures(stationCode: String, maxJourneys: Int): NsDeparturesResponse {
            if (!online) throw IOException("offline")
            return NsDeparturesResponse(
                NsDeparturesPayload(
                    listOf(
                        NsDepartureDto(
                            direction = "Live bestemming",
                            plannedDateTime = "2026-11-04T19:38:00+01:00",
                            product = NsProductDto(number = "3500", categoryCode = "IC"),
                        ),
                    ),
                ),
            )
        }

        override suspend fun getTrips(
            fromCode: String?,
            toCode: String?,
            dateTime: String?,
            searchForArrival: Boolean?,
            addChangeTime: Int?,
            searchForAccessibleTrip: Boolean?,
        ): NsTripsResponse {
            tripCalls++
            if (!online) throw IOException("offline")
            if (noJourneys) return NsTripsResponse(trips = emptyList())
            return NsTripsResponse(
                trips = listOf(
                    NsTripDto(
                        uid = "live-trip",
                        legs = listOf(
                            NsLegDto(
                                idx = "0",
                                direction = "Heerlen",
                                product = NsProductDto(number = "3500", categoryCode = "IC"),
                                origin = NsLegStopDto(name = "Utrecht Centraal", stationCode = "UT", plannedDateTime = "2026-11-04T19:38:00+01:00"),
                                destination = NsLegStopDto(name = "Eindhoven Centraal", stationCode = "EHV", plannedDateTime = "2026-11-04T20:26:00+01:00"),
                            ),
                        ),
                    ),
                ),
            )
        }

        override suspend fun getArrivals(stationCode: String, maxJourneys: Int): NsArrivalsResponse {
            if (!online) throw IOException("offline")
            return NsArrivalsResponse()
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
        ): NsTripsResponse = getTrips(fromCode, toCode, dateTime, searchForArrival, addChangeTime, searchForAccessibleTrip)

        override suspend fun getDisruptions(isActive: Boolean): List<NsDisruptionDto> = emptyList()

        override suspend fun getStationDisruptions(stationCode: String): List<NsDisruptionDto> = emptyList()

        override suspend fun getStations() = nl.nanartravel.app.data.remote.NsStationsResponse()
    }

    private val time = LocalDateTime.of(2026, 11, 4, 19, 30)
    private val api = SwitchableNsApi()
    private val repo = LiveTransitRepository(nsApi = api, apiKeyProvider = { "test-key" })

    /** Waits for the answer, as a background check does. A screen reads the same cache without waiting. */
    private fun search(at: LocalDateTime = time) = runBlocking { repo.fetchJourneys("ut", "ehv", at, TimeMode.DEPART) }

    @Test
    fun beforeTheFirstAnswerARouteIsLoading() {
        assertEquals(DataSourceStatus.LOADING, repo.dataSourceForRoute("ut", "ehv"))
        assertEquals(DataSourceStatus.LOADING, repo.dataSourceForStation("ut"))
    }

    @Test
    fun withoutAConnectionThereAreNoJourneysAtAllNotSampleOnes() {
        api.online = false
        assertTrue(search().isEmpty())
        assertTrue(runBlocking { repo.fetchDepartures("ut", time) }.isEmpty())
        assertEquals(DataSourceStatus.OFFLINE, repo.dataSourceForRoute("ut", "ehv"))
        assertEquals(DataSourceStatus.OFFLINE, repo.dataSourceForStation("ut"))
    }

    @Test
    fun aRouteWithNoJourneysIsAnAnswerNotAnOutage() {
        api.noJourneys = true
        assertTrue(search().isEmpty())
        assertEquals(DataSourceStatus.LIVE_NS, repo.dataSourceForRoute("ut", "ehv"))
    }

    @Test
    fun losingTheConnectionKeepsTheLastAnswerAndSaysSo() {
        assertEquals("live-trip", search().single().id)
        api.online = false
        assertEquals("live-trip", search(time.plusMinutes(2)).single().id)
        assertEquals(DataSourceStatus.OFFLINE, repo.dataSourceForRoute("ut", "ehv"))
    }

    @Test
    fun aMuchLaterSearchDoesNotGetAnOldAnswer() {
        search()
        api.online = false
        assertTrue(search(time.plusDays(1)).isEmpty())
    }

    @Test
    fun aLostConnectionIsNotRetriedEverySecond() {
        api.online = false
        repeat(5) { search() }
        assertEquals(1, api.tripCalls)
    }

    @Test
    fun tryingAgainWorksRightAwayAndTheAppIsLiveAgain() = runTest {
        api.online = false
        search()
        api.online = true
        repo.forceRefresh()
        assertEquals("live-trip", search().single().id)
        assertEquals(DataSourceStatus.LIVE_NS, repo.dataSourceForRoute("ut", "ehv"))
    }
}
