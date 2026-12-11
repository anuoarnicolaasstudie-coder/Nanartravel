package nl.nanartravel.app.data.model

import nl.nanartravel.app.data.remote.NsCompositionDto
import nl.nanartravel.app.data.remote.NsJourneyEventDto
import nl.nanartravel.app.data.remote.NsJourneyPayload
import nl.nanartravel.app.data.remote.NsJourneyResponse
import nl.nanartravel.app.data.remote.NsJourneyStopDto
import nl.nanartravel.app.data.remote.NsJourneyStopInfo
import nl.nanartravel.app.data.remote.NsSeatsDto
import nl.nanartravel.app.data.remote.NsTrainPartDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainDetailsTest {
    private fun stop(name: String, status: String, time: String, actual: String = time, cancelled: Boolean = false) =
        NsJourneyStopDto(
            stop = NsJourneyStopInfo(name),
            status = status,
            arrivals = listOf(
                NsJourneyEventDto(
                    plannedTime = "2026-11-08T$time:00+0100",
                    actualTime = "2026-11-08T$actual:00+0100",
                    plannedTrack = "2",
                    cancelled = cancelled,
                ),
            ),
        )

    private val journey = NsJourneyResponse(
        NsJourneyPayload(
            listOf(
                stop("Amsterdam Centraal", "ORIGIN", "15:00"),
                stop("Utrecht Centraal", "STOP", "15:30"),
                stop("Culemborg", "PASSING", "15:42"),
                stop("'s-Hertogenbosch", "STOP", "15:58", actual = "16:01"),
                stop("Boxtel", "STOP", "16:08", cancelled = true),
                stop("Eindhoven Centraal", "DESTINATION", "16:20"),
            ),
        ),
    )

    @Test
    fun onlyTheStopsAfterTheBoardWhereTheTrainStops() {
        val details = TrainDetails.of(journey, null, "Utrecht Centraal")
        assertEquals(listOf("'s-Hertogenbosch", "Boxtel", "Eindhoven Centraal"), details.stops.map { it.name })
        assertEquals(3, details.stops.first().delayMin)
        assertTrue(details.stops[1].cancelled)
    }

    @Test
    fun earlyIntermediateStopsPreserveNegativeDelay() {
        val earlyJourney = NsJourneyResponse(
            NsJourneyPayload(
                listOf(
                    stop("Utrecht Centraal", "STOP", "15:30"),
                    stop("'s-Hertogenbosch", "STOP", "15:58", actual = "15:55"),
                ),
            ),
        )
        val details = TrainDetails.of(earlyJourney, null, "Utrecht Centraal")
        assertEquals(-3, details.stops.single().delayMin)
    }

    @Test
    fun theMakeUpComesFromAllParts() {
        val composition = NsCompositionDto(
            materieeldelen = listOf(
                NsTrainPartDto(type = "VIRM", faciliteiten = listOf("WIFI", "TOILET"), zitplaatsen = NsSeatsDto(fietsplekken = 6)),
                NsTrainPartDto(type = "VIRM", faciliteiten = listOf("WIFI", "STILTE"), zitplaatsen = NsSeatsDto(fietsplekken = 4)),
            ),
            ingekort = true,
            lengteInMeters = 216,
        )
        val details = TrainDetails.ofComposition(composition)
        assertEquals(2, details.carriages)
        assertEquals(216, details.lengthMeters)
        assertEquals(setOf("WIFI", "TOILET", "STILTE"), details.facilities)
        assertEquals(10, details.bikeSpots)
        assertTrue(details.shortened)
        assertEquals(listOf("VIRM", "VIRM"), details.units.map { it.type })
    }

    @Test
    fun stationFacilitiesSumsOvFietsBikesAndExtractsPlaceNames() {
        val ovFiets = nl.nanartravel.app.data.remote.NsOvFietsResponse(
            payload = listOf(
                nl.nanartravel.app.data.remote.NsOvFietsLocationDto(
                    stationCode = "UT",
                    locations = listOf(
                        nl.nanartravel.app.data.remote.NsOvFietsPointDto(
                            name = "Utrecht Jaarbeursplein",
                            extra = nl.nanartravel.app.data.remote.NsOvFietsExtraDto(rentalBikes = "42"),
                        ),
                        nl.nanartravel.app.data.remote.NsOvFietsPointDto(
                            name = "Utrecht Smakkelaarsveld",
                            extra = nl.nanartravel.app.data.remote.NsOvFietsExtraDto(rentalBikes = "18"),
                        ),
                    ),
                ),
            ),
        )
        val places = nl.nanartravel.app.data.remote.NsPlacesResponse(
            payload = listOf(
                nl.nanartravel.app.data.remote.NsPlaceGroupDto(
                    name = "Station",
                    locations = listOf(
                        nl.nanartravel.app.data.remote.NsPlaceLocationDto(name = "OV-service & Tickets"),
                        nl.nanartravel.app.data.remote.NsPlaceLocationDto(name = "Bagagekluizen"),
                    ),
                ),
            ),
        )
        val fac = StationFacilities.of(ovFiets, places)
        assertEquals(60, fac.ovFietsBikes)
        assertEquals(listOf("OV-service & Tickets", "Bagagekluizen"), fac.facilityNames)
    }
}
