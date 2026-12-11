package nl.nanartravel.app.data.remote

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitousMappersTest {

    private val transit = MockTransitRepository()
    private val ut = transit.station("ut")!!
    private val ehv = transit.station("ehv")!!

    private val trainLeg = TransitousLegDto(
        mode = "REGIONAL_RAIL",
        from = TransitousPlaceDto(name = "Utrecht Centraal", stopId = "de-1", lat = 52.089, lon = 5.110, track = "19"),
        to = TransitousPlaceDto(name = "Eindhoven Centraal", stopId = "de-2", lat = 51.443, lon = 5.480, track = "1"),
        startTime = "2026-11-05T06:09:00Z",
        endTime = "2026-11-05T06:58:00Z",
        headsign = "Maastricht",
        routeShortName = "Intercity",
        agencyName = "NS",
    )
    private val walkToEnd = TransitousLegDto(
        mode = "WALK",
        from = TransitousPlaceDto(name = "Eindhoven Centraal", stopId = "de-2", lat = 51.443, lon = 5.480),
        to = TransitousPlaceDto(name = "END", lat = 51.4432, lon = 5.4813),
        startTime = "2026-11-05T06:58:00Z",
        endTime = "2026-11-05T07:03:00Z",
        distance = 224.0,
    )

    private fun journeyTo(destination: Station) = TransitousMappers.mapItinerary(
        TransitousItineraryDto(legs = listOf(trainLeg, walkToEnd)),
        ut,
        destination,
    ) { null }!!

    @Test
    fun aRouteToAStationEndsAtTheStationWithoutAWalkInsideIt() {
        val journey = journeyTo(ehv)
        assertEquals(1, journey.legs.size)
        assertEquals("Intercity", journey.legs.single().lineName)
        assertEquals("Maastricht", journey.legs.single().direction)
        assertNull("Transitous has no crowd forecast", journey.legs.single().crowd)
        assertEquals(journey.legs.single().actualArrival, journey.arrival)
    }

    @Test
    fun aRouteToAnAddressKeepsTheWalk() {
        val address = Station("adres", "de Rondom 1", "de Rondom 1", location = GeoPoint(51.4465, 5.4902), isAddress = true)
        val journey = journeyTo(address)
        assertEquals(2, journey.legs.size)
        assertEquals(TransitMode.WALK, journey.legs.last().mode)
    }

    @Test
    fun onlyAStopIsAStop() {
        val stop = TransitousMappers.mapGeocodeMatch(
            TransitousGeocodeMatchDto(type = "STOP", id = "de-2", name = "Eindhoven Centraal", lat = 51.4, lon = 5.4, modes = listOf("REGIONAL_RAIL")),
        )!!
        val address = TransitousMappers.mapGeocodeMatch(
            TransitousGeocodeMatchDto(type = "ADDRESS", id = "", name = "de Rondom 1", lat = 51.4, lon = 5.4),
        )!!
        assertTrue(stop.isTransitStop)
        assertEquals("de-2", stop.stopCode)
        assertFalse(address.isTransitStop)
        assertNull(address.stopCode)
    }

    @Test
    fun aStopIsPlannedByItsIdAndAnAddressByItsPosition() {
        val stop = Station("de-2", "Eindhoven Centraal", "Eindhoven Centraal", location = GeoPoint(51.4, 5.4), stopCode = "de-2")
        val address = Station("adres", "de Rondom 1", "de Rondom 1", location = GeoPoint(51.4, 5.4), isAddress = true)
        assertEquals("de-2", TransitousMappers.formatPlaceParam(stop))
        assertEquals("51.4,5.4", TransitousMappers.formatPlaceParam(address))
    }

    private fun tramAt(stop: Station, cancelled: Boolean? = null, tripCancelled: Boolean? = null) =
        TransitousMappers.mapStoptime(
            TransitousStopEventDto(
                place = TransitousPlaceDto(scheduledDeparture = "2026-11-05T10:42:00Z", departure = "2026-11-05T10:42:00Z"),
                mode = "TRAM",
                routeShortName = "1",
                headsign = "Osdorp Dijkgraafplein",
                agencyName = "GVB",
                cancelled = cancelled,
                tripCancelled = tripCancelled,
            ),
            stop,
        )!!

    @Test
    fun aCancelledTripOrSkippedStopIsCancelledOnTheBoard() {
        val stop = Station("nl-1", "Rijksmuseum", "Rijksmuseum", isBusStop = true, stopCode = "nl-1")
        assertTrue("skipped stop", tramAt(stop, cancelled = true, tripCancelled = false).cancelled)
        assertTrue("whole trip", tramAt(stop, tripCancelled = true).cancelled)
        assertFalse(tramAt(stop, cancelled = false, tripCancelled = false).cancelled)
        assertFalse("not stated", tramAt(stop).cancelled)
    }

    @Test
    fun aTripCallingTwiceAtAStopGivesTwoRows() {
        val stop = Station("nl-1", "Tiel, Station", "Station", isBusStop = true, stopCode = "nl-1")
        fun call(time: String) = TransitousMappers.mapStoptime(
            TransitousStopEventDto(
                place = TransitousPlaceDto(scheduledDeparture = time, departure = time),
                mode = "BUS",
                routeShortName = "44",
                tripId = "same-trip",
            ),
            stop,
        )!!
        val first = call("2026-11-05T14:52:00Z")
        val second = call("2026-11-05T15:00:00Z")
        assertFalse(first.tripId == second.tripId)
    }

    @Test
    fun aRouteOverACancelledTripIsNotOffered() {
        val journey = TransitousMappers.mapItinerary(
            TransitousItineraryDto(legs = listOf(trainLeg.copy(cancelled = true), walkToEnd)),
            ut,
            ehv,
        ) { null }
        assertNull(journey)
    }

    @Test
    fun ovApiCancelStatusIsCancelledOnTheBoard() {
        val stop = Station("nl-1", "Rijksmuseum", "Rijksmuseum", isBusStop = true)
        fun pass(status: String) = """{"TargetDepartureTime":"2026-11-05T11:42:00","ExpectedDepartureTime":"2026-11-05T11:42:00",
            "LinePublicNumber":"1","DestinationName50":"Osdorp","TransportType":"TRAM","DataOwnerCode":"GVB","TripStopStatus":"$status"}"""
        val root = com.google.gson.JsonParser.parseString(
            """{"30001":{"Passes":{"a":${pass("CANCEL")},"b":${pass("PLANNED")}}}}""",
        ).asJsonObject
        val board = OvApiService.parseStopDepartures(root, stop)
        assertEquals(listOf(true, false), board.map { it.cancelled }.sortedDescending())
    }

    @Test
    fun routeColorIsParsedIntoOpaqueArgbOnLegsAndDepartures() {
        val stop = Station("nl-1", "Rijksmuseum", "Rijksmuseum", isBusStop = true, stopCode = "nl-1")
        val dep = TransitousMappers.mapStoptime(
            TransitousStopEventDto(
                place = TransitousPlaceDto(scheduledDeparture = "2026-11-05T10:42:00Z", departure = "2026-11-05T10:42:00Z"),
                mode = "TRAM",
                routeShortName = "2",
                routeColor = "#E30613",
            ),
            stop,
        )!!
        assertEquals(0xFFE30613L, dep.routeColor)

        val colouredLeg = trainLeg.copy(routeColor = "0066CC")
        val journey = TransitousMappers.mapItinerary(
            TransitousItineraryDto(legs = listOf(colouredLeg)),
            ut,
            ehv,
        ) { null }!!
        assertEquals(0xFF0066CCL, journey.legs.single().routeColor)
        assertEquals(0xFF0066CCL, journey.legs.single().brandColor)
        assertEquals(0xFFFFFFFFL, journey.legs.single().onBrandColor)
    }

    @Test
    fun distinctSameMinuteItinerariesGetUniqueStableIdsAndStopCancellationDropsTrip() {
        val altLeg = trainLeg.copy(
            routeShortName = "Sprinter",
            endTime = "2026-11-05T07:12:00Z",
        )
        val j1 = TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(trainLeg)), ut, ehv) { null }!!
        val j2 = TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(altLeg)), ut, ehv) { null }!!
        assertFalse("Distinct routes departing at the same minute must not share IDs", j1.id == j2.id)

        // Same route with live delay keeps the same ID because ID is based on planned times.
        val delayedLeg = trainLeg.copy(
            scheduledStartTime = "2026-11-05T06:09:00Z",
            startTime = "2026-11-05T06:15:00Z",
            scheduledEndTime = "2026-11-05T06:58:00Z",
            endTime = "2026-11-05T07:04:00Z",
        )
        val j1Delayed = TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(delayedLeg)), ut, ehv) { null }!!
        assertEquals(j1.id, j1Delayed.id)

        val stopCancelled = trainLeg.copy(from = trainLeg.from!!.copy(cancelled = true))
        assertNull(TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(stopCancelled)), ut, ehv) { null })
    }

    @Test
    fun ovApiParsesSideCodeAndHandlesJsonNullSafely() {
        val stop = Station("nl-1", "Rijksmuseum", "Rijksmuseum", isBusStop = true)
        val json = """{"30001":{"Passes":{"a":{"TargetDepartureTime":"2026-11-05T11:42:00",
            "ExpectedDepartureTime":null,"LinePublicNumber":"2","DestinationName50":"Centraal",
            "TransportType":"TRAM","DataOwnerCode":"GVB","SideCode":"B","TripStopStatus":"PLANNED"}}}}"""
        val board = OvApiService.parseStopDepartures(com.google.gson.JsonParser.parseString(json).asJsonObject, stop)
        assertEquals(1, board.size)
        assertEquals("B", board.single().platform)
        assertEquals("Tram 2", board.single().lineName)
    }

    @Test
    fun mapStoptimeAndMapLegPropagateRealTimeFlagAndRawTripId() {
        val stop = Station("stop-1", "Utrecht CS Jaarbeurszijde", "Jaarbeurszijde", isBusStop = true, stopCode = "nl-stop-1")
        val scheduledBus = TransitousMappers.mapStoptime(
            TransitousStopEventDto(
                place = TransitousPlaceDto(scheduledDeparture = "2026-11-05T10:42:00Z", departure = "2026-11-05T10:42:00Z"),
                mode = "BUS",
                realTime = false,
                routeShortName = "28",
                tripId = "trip-uov-28",
            ),
            stop,
        )!!
        assertFalse(scheduledBus.isRealTime)
        assertEquals("trip-uov-28", scheduledBus.rawTripId)

        val scheduledLeg = trainLeg.copy(mode = "BUS", realTime = false, routeShortName = "28")
        val journey = TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(scheduledLeg)), ut, ehv) { null }!!
        assertFalse(journey.legs.single().isRealTime)
    }

    @Test
    fun mapTripToDetailsSlicesUpcomingStopsForBusDeparture() {
        val stop = Station("stop-2", "Utrecht, Neude", "Neude", isBusStop = true, stopCode = "stop-neude")
        val dep = TransitousMappers.mapStoptime(
            TransitousStopEventDto(
                place = TransitousPlaceDto(
                    stopId = "stop-neude",
                    scheduledDeparture = "2026-11-05T10:10:00Z",
                    departure = "2026-11-05T10:10:00Z",
                ),
                mode = "BUS",
                realTime = true,
                routeShortName = "28",
                tripId = "trip-28",
            ),
            stop,
        )!!
        val itinerary = TransitousItineraryDto(
            legs = listOf(
                TransitousLegDto(
                    mode = "BUS",
                    tripId = "trip-28",
                    from = TransitousPlaceDto(name = "Utrecht Centraal", stopId = "stop-cs", scheduledDeparture = "2026-11-05T10:05:00Z"),
                    intermediateStops = listOf(
                        TransitousPlaceDto(name = "Utrecht, Neude", stopId = "stop-neude", scheduledDeparture = "2026-11-05T10:10:00Z"),
                        TransitousPlaceDto(name = "Stadsschouwburg", stopId = "stop-ssb", scheduledDeparture = "2026-11-05T10:14:00Z", departure = "2026-11-05T10:16:00Z"),
                    ),
                    to = TransitousPlaceDto(name = "De Uithof WKZ", stopId = "stop-wkz", scheduledArrival = "2026-11-05T10:25:00Z"),
                ),
            ),
        )
        val details = TransitousMappers.mapTripToDetails(itinerary, dep)!!
        assertEquals(listOf("Stadsschouwburg", "De Uithof WKZ"), details.stops.map { it.name })
        assertEquals(2, details.stops.first().delayMin)
    }

    @Test
    fun earlyNegativeDelaysArePreservedAcrossMotisNsAndOvApiMappers() {
        val stop = Station("stop-1", "Utrecht, Koningin Wilhelminalaan", "Koningin Wilhelminalaan", isBusStop = true, stopCode = "nl-OpenOV_3111012")
        val earlyStopEvent = TransitousMappers.mapStoptime(
            TransitousStopEventDto(
                place = TransitousPlaceDto(
                    scheduledDeparture = "2026-12-07T16:36:00Z",
                    departure = "2026-12-07T16:33:00Z",
                ),
                mode = "BUS",
                realTime = true,
                routeShortName = "29",
                agencyName = "U-OV",
                headsign = "Bilthoven",
            ),
            stop,
        )!!
        assertEquals(-3, earlyStopEvent.delayMin)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 33), earlyStopEvent.actualTime)

        val earlyBusLeg = TransitousLegDto(
            mode = "BUS",
            from = TransitousPlaceDto(name = "Utrecht, Koningin Wilhelminalaan", stopId = "nl-OpenOV_3111012", lat = 52.08, lon = 5.10),
            to = TransitousPlaceDto(name = "Utrecht, Ina Boudier-Bakkerlaan", stopId = "nl-OpenOV_3111099", lat = 52.085, lon = 5.13),
            scheduledStartTime = "2026-12-07T16:36:00Z",
            startTime = "2026-12-07T16:33:00Z",
            scheduledEndTime = "2026-12-07T16:44:00Z",
            endTime = "2026-12-07T16:41:00Z",
            realTime = true,
            routeShortName = "29",
            agencyName = "U-OV",
        )
        val journey = TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(earlyBusLeg)), stop, stop) { null }!!
        val leg = journey.legs.single()
        assertEquals(-3, leg.departureDelayMin)
        assertEquals(-3, leg.arrivalDelayMin)
        assertTrue("Bus stops resolved from MOTIS BUS legs must have isBusStop=true", leg.from.isBusStop)
        assertTrue(leg.to.isBusStop)

        val nsEarlyDep = NsApiMappers.mapDeparture(
            NsDepartureDto(
                direction = "Eindhoven",
                plannedDateTime = "2026-12-07T17:36:00+01:00",
                actualDateTime = "2026-12-07T17:35:00+01:00",
                product = NsProductDto(number = "3500", categoryCode = "IC"),
            ),
            ut,
        )!!
        assertEquals(-1, nsEarlyDep.delayMin)
        assertTrue(nsEarlyDep.isRealTime)

        val nsScheduledOnly = NsApiMappers.mapDeparture(
            NsDepartureDto(
                direction = "Eindhoven",
                plannedDateTime = "2026-12-07T17:36:00+01:00",
                actualDateTime = null,
                product = NsProductDto(number = "3500", categoryCode = "IC"),
            ),
            ut,
        )!!
        assertFalse(nsScheduledOnly.isRealTime)
    }

    @Test
    fun motisAdjacentWalkLegsAnchorPlannedTimesToTransitAndPreserveDuration() {
        val home = Station("home", "Van Vollenhovenlaan 655", "Van Vollenhovenlaan 655", location = GeoPoint(52.078, 5.101), isAddress = true)
        val dest = Station("dest", "Ina Boudier-Bakkerlaan 1", "IBB 1", location = GeoPoint(52.086, 5.132), isAddress = true)
        // Live MOTIS bakes Bus 29's -3 min shift into the adjacent WALK's scheduledStartTime/scheduledEndTime.
        val walkIn = TransitousLegDto(
            mode = "WALK",
            from = TransitousPlaceDto(name = "START", lat = 52.078, lon = 5.101),
            to = TransitousPlaceDto(name = "Utrecht, Koningin Wilhelminalaan", stopId = "nl-OpenOV_3111012", lat = 52.080, lon = 5.103),
            scheduledStartTime = "2026-12-07T16:32:00Z",
            startTime = "2026-12-07T16:32:00Z",
            scheduledEndTime = "2026-12-07T16:33:00Z",
            endTime = "2026-12-07T16:33:00Z",
            distance = 70.0,
        )
        val bus29 = TransitousLegDto(
            mode = "BUS",
            from = TransitousPlaceDto(name = "Utrecht, Koningin Wilhelminalaan", stopId = "nl-OpenOV_3111012", lat = 52.080, lon = 5.103),
            to = TransitousPlaceDto(name = "Utrecht, Ina Boudier-Bakkerlaan", stopId = "nl-OpenOV_3111099", lat = 52.085, lon = 5.130),
            scheduledStartTime = "2026-12-07T16:36:00Z",
            startTime = "2026-12-07T16:33:00Z",
            scheduledEndTime = "2026-12-07T16:44:00Z",
            endTime = "2026-12-07T16:41:00Z",
            realTime = true,
            routeShortName = "29",
            agencyName = "U-OV",
        )
        val walkOut = TransitousLegDto(
            mode = "WALK",
            from = TransitousPlaceDto(name = "Utrecht, Ina Boudier-Bakkerlaan", stopId = "nl-OpenOV_3111099", lat = 52.085, lon = 5.130),
            to = TransitousPlaceDto(name = "END", lat = 52.086, lon = 5.132),
            scheduledStartTime = "2026-12-07T16:41:00Z",
            startTime = "2026-12-07T16:41:00Z",
            scheduledEndTime = "2026-12-07T16:48:00Z",
            endTime = "2026-12-07T16:48:00Z",
            distance = 490.0,
        )
        val journey = TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(walkIn, bus29, walkOut)), home, dest) { null }!!
        assertEquals(3, journey.legs.size)
        val firstWalk = journey.legs[0]
        val lastWalk = journey.legs[2]
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 35), firstWalk.plannedDeparture)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 36), firstWalk.plannedArrival)
        assertEquals(-3, firstWalk.departureDelayMin)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 32), firstWalk.actualDeparture)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 35), journey.plannedDeparture)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 32), journey.departure)

        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 44), lastWalk.plannedDeparture)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 51), lastWalk.plannedArrival)
        assertEquals(-3, lastWalk.arrivalDelayMin)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 48), lastWalk.actualArrival)
    }

    @Test
    fun includeCancelledAndDirectWalkResponsesAndStableFallbackIdWork() {
        val cancelledJourney = TransitousMappers.mapItinerary(
            dto = TransitousItineraryDto(legs = listOf(trainLeg.copy(cancelled = true))),
            fallbackFrom = ut,
            fallbackTo = ehv,
            stationLookup = { null },
            includeCancelled = true,
        )
        assertNotNull(cancelledJourney)
        assertTrue(cancelledJourney!!.isCancelled)

        val directWalk = TransitousItineraryDto(
            legs = listOf(
                TransitousLegDto(
                    mode = "WALK",
                    from = TransitousPlaceDto(name = "START", lat = 52.08, lon = 5.11),
                    to = TransitousPlaceDto(name = "END", lat = 52.082, lon = 5.112),
                    startTime = "2026-12-07T16:30:00Z",
                    endTime = "2026-12-07T16:38:00Z",
                    distance = 560.0,
                ),
            ),
        )
        val mappedDirect = TransitousMappers.mapPlanResponse(
            TransitousPlanResponse(itineraries = emptyList(), direct = listOf(directWalk)),
            ut,
            ehv,
            { null },
        )
        assertEquals(1, mappedDirect.size)
        assertEquals(TransitMode.WALK, mappedDirect.single().legs.single().mode)

        val nsCancelled = NsApiMappers.mapTrip(
            dto = NsTripDto(
                status = "CANCELLED",
                legs = listOf(
                    NsLegDto(
                        idx = "0",
                        product = NsProductDto(number = "3500", categoryCode = "IC"),
                        origin = NsLegStopDto(name = "Utrecht Centraal", stationCode = "UT", plannedDateTime = "2026-12-07T17:30:00+01:00"),
                        destination = NsLegStopDto(name = "Eindhoven Centraal", stationCode = "EHV", plannedDateTime = "2026-12-07T18:15:00+01:00"),
                    ),
                ),
            ),
            fallbackFrom = ut,
            fallbackTo = ehv,
            stationLookup = { null },
            includeCancelled = true,
        )
        assertNotNull(nsCancelled)
        assertTrue(nsCancelled!!.isCancelled)

        // fallbackJourneyId must anchor on first transit leg plannedDeparture so walk duration changes do not alter ID.
        val addr = Station("home", "Home", "Home", isAddress = true)
        val shortWalk = TransitousLegDto(
            mode = "WALK",
            from = TransitousPlaceDto(name = "START", lat = 52.08, lon = 5.10),
            to = trainLeg.from,
            startTime = "2026-11-05T06:04:00Z",
            endTime = "2026-11-05T06:09:00Z",
        )
        val longerWalk = shortWalk.copy(startTime = "2026-11-05T06:01:00Z")
        val jShort = TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(shortWalk, trainLeg)), addr, ehv) { null }!!
        val jLong = TransitousMappers.mapItinerary(TransitousItineraryDto(legs = listOf(longerWalk, trainLeg)), addr, ehv) { null }!!
        assertEquals(jShort.id, jLong.id)
    }

    @Test
    fun ovApiUnwrapsTwoLevelStopAreaJsonMapsStatusesAndNegativeDelaysAndOperatorFallback() {
        val stop = Station("stop-1", "Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true)
        val twoLevelJson = """{
            "UTCS": {
                "50002410": {
                    "Passes": {
                        "p1": {
                            "TargetDepartureTime": "2026-12-07T17:36:00",
                            "ExpectedDepartureTime": "2026-12-07T17:33:00",
                            "LinePublicNumber": "29",
                            "DestinationName50": "Bilthoven",
                            "TransportType": "BUS",
                            "DataOwnerCode": "NL",
                            "OperatorCode": "UOV",
                            "SideCode": "C6",
                            "TripStopStatus": "PASSED"
                        },
                        "p2": {
                            "TargetDepartureTime": "2026-12-07T17:51:00",
                            "ExpectedDepartureTime": "2026-12-07T17:51:00",
                            "LinePublicNumber": "341",
                            "DestinationName50": "Science Park",
                            "TransportType": "BUS",
                            "DataOwnerCode": "UOV",
                            "SideCode": "C3",
                            "TripStopStatus": "PLANNED"
                        }
                    }
                }
            }
        }"""
        val deps = OvApiService.parseStopDepartures(com.google.gson.JsonParser.parseString(twoLevelJson).asJsonObject, stop)
        assertEquals(2, deps.size)
        val bus29 = deps.first { it.badgeLabel == "29" }
        assertEquals(-3, bus29.delayMin)
        assertTrue(bus29.isRealTime)
        assertTrue(bus29.departed)
        assertFalse(bus29.cancelled)
        assertEquals(Operator.UOV, bus29.operator)

        val bus341 = deps.first { it.badgeLabel == "341" }
        assertEquals(0, bus341.delayMin)
        assertFalse("PLANNED KV78 entry must have isRealTime=false", bus341.isRealTime)
        assertFalse(bus341.departed)
    }
}
