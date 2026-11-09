package nl.nanartravel.app.data.repository

import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.TimeMode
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
import nl.nanartravel.app.data.remote.NsTripDto
import nl.nanartravel.app.data.remote.NsTripsResponse
import nl.nanartravel.app.data.remote.NsApiService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTransitRepositoryTest {

    private val sampleTime = LocalDateTime.of(2026, 11, 4, 19, 30)

    @Test
    fun mapsLiveTripsAndFlagsTrackChangeAndCrowdForecast() {
        val fakeApi = object : NsApiService {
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

            override suspend fun getStations() = nl.nanartravel.app.data.remote.NsStationsResponse()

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
        // Loads the disruptions first: otherwise they arrive in the background, at any moment.
        runBlocking { repo.forceRefresh() }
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
            override suspend fun getTrips(
                fromCode: String?,
                toCode: String?,
                dateTime: String?,
                searchForArrival: Boolean?,
                addChangeTime: Int?,
                searchForAccessibleTrip: Boolean?,
            ) = throw IOException("offline")
            override suspend fun getDisruptions(isActive: Boolean) = throw IOException("offline")
            override suspend fun getStations() = throw IOException("offline")
        }

        val repo = LiveTransitRepository(nsApi = failingApi, apiKeyProvider = { "test-key" })
        assertTrue(runBlocking { repo.fetchJourneys("ut", "ehv", sampleTime, TimeMode.DEPART) }.isEmpty())
        assertEquals(DataSourceStatus.OFFLINE, repo.dataSourceForRoute("ut", "ehv"))

        assertTrue(runBlocking { repo.fetchJourneys("ut", "usp", sampleTime, TimeMode.DEPART) }.isEmpty())
        assertEquals(DataSourceStatus.OFFLINE, repo.dataSourceForRoute("ut", "usp"))
    }
}
