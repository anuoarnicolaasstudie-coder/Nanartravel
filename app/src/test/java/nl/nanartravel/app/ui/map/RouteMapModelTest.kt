package nl.nanartravel.app.ui.map

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.planning.withAccessLegs
import nl.nanartravel.app.ui.planner.rollingSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMapModelTest {

    private val transit = MockTransitRepository()
    private val planner = JourneyPlanner(transit)
    private val time = LocalDateTime.of(2026, 11, 4, 9, 0)

    @Test
    fun everyLegBecomesAStyledSegmentExceptATransferInsideOneStation() {
        val journey = planner.plan("usp", "ehv", time, TimeMode.DEPART).first { it.transfers == 1 }
        val styles = routeSegments(journey).map { it.style }
        assertEquals(
            listOf(RouteSegmentStyle.BUS, RouteSegmentStyle.RAIL),
            styles,
        )
    }

    @Test
    fun cyclingLegsAreBikeSegments() {
        val options = JourneyOptions(firstMile = AccessMode.BIKE, lastMile = AccessMode.BIKE)
        val gps = Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", location = GeoPoint(52.08, 5.15), isCurrentLocation = true)
        val address = Station("adres", "de Rondom 1", "de Rondom 1", location = GeoPoint(51.45, 5.49), isAddress = true)
        val raw = transit.planJourneys("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        val segments = routeSegments(raw.copy(from = gps, to = address).withAccessLegs(options))
        assertEquals(RouteSegmentStyle.BIKE, segments.first().style)
        assertEquals(RouteSegmentStyle.BIKE, segments.last().style)
    }

    @Test
    fun aTrainFollowsItsStopsAndItsBubbleSitsAlongTheWay() {
        val journey = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        val rail = routeSegments(journey).single { it.style == RouteSegmentStyle.RAIL }
        assertEquals(transit.station("ut")!!.location, rail.points.first())
        assertEquals(transit.station("ehv")!!.location, rail.points.last())
        assertTrue(transit.station("ht")!!.location in rail.points)
        assertTrue(rail.midpoint.lat < rail.points.first().lat && rail.midpoint.lat > rail.points.last().lat)
    }

    @Test
    fun midpointOfAStraightLineIsItsCentre() {
        val middle = midpointOf(listOf(GeoPoint(52.0, 5.0), GeoPoint(52.2, 5.0)))
        assertEquals(52.1, middle.lat, 1e-6)
        assertEquals(5.0, middle.lng, 1e-6)
    }

    @Test
    fun navigationLinksHaveTheExactFormGoogleMapsExpects() {
        val stop = GeoPoint(52.0894, 5.1101)
        assertEquals("google.navigation:q=52.0894,5.1101&mode=w", googleNavigationUri(stop, TransitMode.WALK))
        assertEquals("google.navigation:q=52.0894,5.1101&mode=b", googleNavigationUri(stop, TransitMode.BIKE))
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=52.0894,5.1101&travelmode=walking",
            googleMapsWebUrl(stop, TransitMode.WALK),
        )
    }

    @Test
    fun rollingTextMovesDigitsOnTheirOwn() {
        assertEquals(listOf("Over ", "1", "2", ":", "0", "4"), rollingSegments("Over 12:04"))
        assertEquals(listOf("Direct"), rollingSegments("Direct"))
        assertEquals(emptyList<String>(), rollingSegments(""))
    }

    @Test
    fun liveDotPrefersLiveVehiclePositionAndOtherwiseInterpolatesActiveLeg() {
        val journey = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        val leg = journey.legs.single()
        val halfway = leg.actualDeparture.plusMinutes(leg.durationMin / 2)
        val p = legProgressAt(leg, halfway)!!
        assertTrue(p in 0.4f..0.6f)
        val interpolated = livePositionsOf(journey, halfway)
        assertEquals(1, interpolated.size)
        val withTrainNum = journey.copy(legs = listOf(leg.copy(trainNumber = "3500")))
        val gpsPos = GeoPoint(51.80, 5.25)
        assertEquals(listOf(gpsPos), livePositionsOf(withTrainNum, halfway, mapOf("3500" to gpsPos)))
    }

    @Test
    fun trimPointsSlicesPolylineProportionallyByDistance() {
        val pts = listOf(GeoPoint(52.0, 5.0), GeoPoint(52.1, 5.0), GeoPoint(52.2, 5.0))
        val half = trimPoints(pts, 0.5f)
        assertEquals(52.0, half.first().lat, 1e-6)
        assertEquals(52.1, half.last().lat, 1e-3)
        assertEquals(pts, trimPoints(pts, 1f))
    }

    @Test
    fun computeCompassBearingNormalizesToZeroThroughThreeSixty() {
        val origin = GeoPoint(52.0907, 5.1101)
        val north = GeoPoint(52.1907, 5.1101)
        val east = GeoPoint(52.0907, 5.3101)
        val south = GeoPoint(51.9907, 5.1101)
        val west = GeoPoint(52.0907, 4.9101)
        assertEquals(0f, computeCompassBearing(origin, north), 1f)
        assertEquals(90f, computeCompassBearing(origin, east), 2f)
        assertEquals(180f, computeCompassBearing(origin, south), 1f)
        assertEquals(270f, computeCompassBearing(origin, west), 2f)
    }

    @Test
    fun liveVehiclesComputeTrackHeadingWhenApiBearingIsAbsent() {
        val journey = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        val leg = journey.legs.single().copy(trainNumber = "3500")
        val halfway = leg.actualDeparture.plusMinutes(leg.durationMin / 2)
        val j = journey.copy(legs = listOf(leg))
        val autoHeading = liveVehiclesOf(j, halfway).single()
        assertTrue(autoHeading.bearing in 140f..220f)
        val explicit = liveVehiclesOf(j, halfway, mapOf("3500" to GeoPoint(51.80, 5.25)), mapOf("3500" to 135f)).single()
        assertEquals(135f, explicit.bearing, 0.01f)
    }

    @Test
    fun transitMapUtilsDecodesEncodedPolylinesAndComputesBearings() {
        val pts = TransitMapUtils.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, pts.size)
        assertEquals(38.5, pts.first().latitude, 1e-4)
        assertEquals(-120.2, pts.first().longitude, 1e-4)
        val bearing = TransitMapUtils.calculateBearing(pts[0], pts[1])
        assertTrue(bearing in 0f..360f)
    }

    @Test
    fun aVehicleIsOnlyShownWhereItReallyIsAndTheFeedIsOnlyAskedAroundTheJourney() {
        val journey = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        val leg = journey.legs.single().copy(trainNumber = "3500")
        val tracked = journey.copy(legs = listOf(leg))
        val before = leg.actualDeparture.minusHours(2)
        val halfway = leg.actualDeparture.plusMinutes(leg.durationMin / 2)

        // Long before it leaves there is nothing to show, and no reason to ask where the train is.
        assertTrue(liveVehiclesOf(tracked, before, emptyMap<String, VehicleFix>()).isEmpty())
        assertTrue(!tracksLiveTrains(tracked, before))
        assertTrue(tracksLiveTrains(tracked, leg.actualDeparture.minusMinutes(10)))
        assertTrue(tracksLiveTrains(tracked, halfway))
        assertTrue(!tracksLiveTrains(tracked, leg.actualArrival.plusMinutes(1)))
        // A ride the feed cannot know is never asked about.
        assertTrue(!tracksLiveTrains(journey.copy(legs = listOf(leg.copy(trainNumber = null))), halfway))

        val fix = VehicleFix(GeoPoint(51.80, 5.25), heading = 135f)
        val shown = liveVehiclesOf(tracked, halfway, mapOf("3500" to fix)).single()
        assertEquals(fix.position, shown.position)
        assertEquals(135f, shown.bearing, 0.01f)
    }

    @Test
    fun overviewCameraForFitsRouteAndHandlesSinglePoint() {
        val ut = GeoPoint(52.0894, 5.1101)
        val ehv = GeoPoint(51.4433, 5.4797)
        val fitted = overviewCameraFor(listOf(ut, ehv), widthPx = 1080, heightPx = 1600, paddingPx = 140, density = 3f)
        assertTrue(fitted.center.lat in 51.45..52.08)
        assertTrue(fitted.center.lng in 5.12..5.47)
        assertTrue(fitted.zoom in 8f..11f)

        val single = overviewCameraFor(listOf(ut), widthPx = 1080, heightPx = 1600, paddingPx = 140, density = 3f)
        assertEquals(ut.lat, single.center.lat, 1e-4)
        assertEquals(ut.lng, single.center.lng, 1e-4)
        assertTrue(single.zoom.isFinite() && single.zoom in 15f..17f)
    }

    @Test
    fun liveVehiclesPopulateLegIndexMatchingJourneyLegs() {
        val journey = planner.plan("usp", "ehv", time, TimeMode.DEPART).first { it.transfers == 1 }
        val railIdx = journey.legs.indexOfFirst { it.mode == TransitMode.INTERCITY || it.mode == TransitMode.SPRINTER }
        val railLeg = journey.legs[railIdx]
        val midway = railLeg.actualDeparture.plusMinutes(railLeg.durationMin / 2)
        val markers = liveVehiclesOf(journey, midway)
        assertEquals(listOf(railIdx), markers.map { it.legIndex })
    }

    @Test
    fun liveVehiclesPopulateModeOperatorAndBrandColor() {
        val journey = planner.plan("usp", "ehv", time, TimeMode.DEPART).first { it.transfers == 1 }
        val busLeg = journey.legs.first { it.mode == TransitMode.BUS }
        val busMid = busLeg.actualDeparture.plusMinutes(busLeg.durationMin / 2)
        val busMarker = liveVehiclesOf(journey, busMid).single()
        assertEquals(TransitMode.BUS, busMarker.mode)
        assertEquals(Operator.UOV, busMarker.operator)
        assertEquals(busLeg.brandColor, busMarker.brandColor)

        val railLeg = journey.legs.first { it.mode == TransitMode.INTERCITY }
            .copy(trainNumber = "3500", operatorName = "NS", trainType = "ICNG")
        val railJourney = journey.copy(legs = listOf(railLeg))
        val railMid = railLeg.actualDeparture.plusMinutes(railLeg.durationMin / 2)
        val railMarker = liveVehiclesOf(railJourney, railMid, mapOf("3500" to VehicleFix(GeoPoint(51.8, 5.25), 140f))).single()
        assertEquals(TransitMode.INTERCITY, railMarker.mode)
        assertEquals(Operator.NS, railMarker.operator)
        assertEquals(Operator.NS.brandColor, railMarker.brandColor)
        assertEquals("NS", railMarker.operatorName)
        assertEquals("ICNG", railMarker.trainType)
    }

    @Test
    fun fitToAreaClampsLargeMarginAndNeverInvertsOnTinyOrEmptyViewports() {
        val northWest = GeoPoint(52.10, 5.10)
        val southEast = GeoPoint(52.00, 5.20)
        val tiny = androidx.compose.ui.geometry.Size(44f, 44f)
        val project = fitToArea(listOf(northWest, southEast), tiny, margin = 132f)
        val nw = project(northWest)
        val se = project(southEast)
        assertTrue("NW x (${nw.x}) must be left of SE x (${se.x})", nw.x < se.x)
        assertTrue("NW y (${nw.y}) must be above SE y (${se.y})", nw.y < se.y)
        assertTrue("projected points stay inside bounds", nw.x in 0f..44f && se.x in 0f..44f && nw.y in 0f..44f && se.y in 0f..44f)

        val emptyProject = fitToArea(emptyList(), tiny, margin = 16f)
        val mid = emptyProject(northWest)
        assertEquals(22f, mid.x, 0.001f)
        assertEquals(22f, mid.y, 0.001f)
    }
}
