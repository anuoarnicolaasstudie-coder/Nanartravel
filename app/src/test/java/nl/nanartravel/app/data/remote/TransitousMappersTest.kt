package nl.nanartravel.app.data.remote

import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
