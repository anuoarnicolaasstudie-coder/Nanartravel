package nl.nanartravel.app.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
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
import org.junit.Assert.assertNull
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

    @Test
    fun routeStopMarkersExtractsOriginTransfersAndDestinationWithoutDuplicates() {
        val a = GeoPoint(52.0800, 5.1000)
        val b = GeoPoint(52.0900, 5.1200)
        val c = GeoPoint(52.1000, 5.1500)
        val seg1 = RouteSegment(0, RouteSegmentStyle.BUS, listOf(a, b), 8, midpointOf(listOf(a, b)))
        val seg2 = RouteSegment(1, RouteSegmentStyle.RAIL, listOf(b, c), 22, midpointOf(listOf(b, c)))
        val markers = routeStopMarkers(listOf(seg1, seg2))
        assertEquals(
            listOf(RouteStopKind.ORIGIN, RouteStopKind.TRANSFER, RouteStopKind.DESTINATION),
            markers.map { it.kind },
        )
        assertEquals(a, markers[0].position)
        assertEquals(b, markers[1].position)
        assertEquals(c, markers[2].position)

        // Coincident transfer node within 5 m of an earlier transfer is deduplicated.
        val almostB = GeoPoint(b.lat + 0.00001, b.lng)
        val tinyBridge = RouteSegment(1, RouteSegmentStyle.WALK, listOf(b, almostB), 1, b)
        val seg3 = RouteSegment(2, RouteSegmentStyle.RAIL, listOf(almostB, c), 22, midpointOf(listOf(almostB, c)))
        val deduped = routeStopMarkers(listOf(seg1, tinyBridge, seg3))
        assertEquals(1, deduped.count { it.kind == RouteStopKind.TRANSFER })
        assertTrue(routeStopMarkers(emptyList()).isEmpty())
    }

    @Test
    fun overviewTargetPointsFramesFocusedLegOrFallbackPointOrWholeRoute() {
        val p0 = GeoPoint(52.08, 5.10)
        val p1 = GeoPoint(52.09, 5.12)
        val p2 = GeoPoint(52.10, 5.15)
        val seg0 = RouteSegment(0, RouteSegmentStyle.BUS, listOf(p0, p1), 6, p0)
        val seg1 = RouteSegment(2, RouteSegmentStyle.RAIL, listOf(p1, p2), 18, p2)
        val segments = listOf(seg0, seg1)

        assertEquals(listOf(p0, p1, p1, p2), overviewTargetPoints(segments, null, null))
        assertEquals(listOf(p1, p2), overviewTargetPoints(segments, 2, null))
        val transferPoint = GeoPoint(52.091, 5.121)
        assertEquals(listOf(transferPoint), overviewTargetPoints(segments, 1, transferPoint))
    }

    @Test
    fun geoBoundsAndLerpInterpolateSmoothlyAndClampFraction() {
        assertNull(geoBoundsOf(emptyList()))
        val from = GeoBounds(51.0, 52.0, 4.0, 5.0)
        val to = GeoBounds(52.0, 53.0, 5.0, 6.0)
        assertEquals(from, lerpGeoBounds(from, to, -0.5f))
        assertEquals(to, lerpGeoBounds(from, to, 1.5f))
        val half = lerpGeoBounds(from, to, 0.5f)
        assertEquals(51.5, half.minLat, 1e-6)
        assertEquals(52.5, half.maxLat, 1e-6)
        assertEquals(4.5, half.minLng, 1e-6)
        assertEquals(5.5, half.maxLng, 1e-6)
    }

    @Test
    fun clampSchematicTransformBoundsScaleAndPanWithinViewport() {
        val viewport = Size(1000f, 1600f)
        // Scale 1f always locks pan to zero.
        assertEquals(
            SchematicTransform(1f, Offset.Zero),
            clampSchematicTransform(1f, Offset(250f, -300f), viewport),
        )
        // Invalid or out-of-range scales clamp cleanly to [1f, 6f].
        assertEquals(SCHEMATIC_MIN_SCALE, clampSchematicTransform(Float.NaN, Offset(10f, 10f), viewport).scale, 1e-4f)
        assertEquals(SCHEMATIC_MAX_SCALE, clampSchematicTransform(20f, Offset.Zero, viewport).scale, 1e-4f)

        // At scale 3f, pan is clamped symmetrically within +/- viewport * (scale - 1) * 0.55f.
        val clamped = clampSchematicTransform(3f, Offset(9999f, -9999f), viewport)
        assertEquals(3f, clamped.scale, 1e-4f)
        assertEquals(1000f * 2f * 0.55f, clamped.offset.x, 1e-3f)
        assertEquals(-1600f * 2f * 0.55f, clamped.offset.y, 1e-3f)
    }

    @Test
    fun applySchematicGestureAnchorsZoomAroundFocalCentroid() {
        val viewport = Size(1000f, 1000f)
        val pivot = Offset(500f, 500f)
        val centroid = Offset(650f, 400f)
        val zoomed = applySchematicGesture(
            current = SchematicTransform(1f, Offset.Zero),
            centroid = centroid,
            pan = Offset.Zero,
            zoomChange = 2f,
            pivot = pivot,
            viewportSize = viewport,
        )
        assertEquals(2f, zoomed.scale, 1e-4f)
        // The base point at centroid should stay pinned at centroid after focal zoom.
        val after = transformSchematicPoint(centroid, pivot, zoomed)
        assertEquals(centroid.x, after.x, 1e-3f)
        assertEquals(centroid.y, after.y, 1e-3f)

        // Non-finite zoom change safely preserves current scale.
        val safe = applySchematicGesture(zoomed, pivot, Offset(20f, -15f), Float.NaN, pivot, viewport)
        assertEquals(2f, safe.scale, 1e-4f)
        assertEquals(zoomed.offset.x + 20f, safe.offset.x, 1e-3f)
        assertEquals(zoomed.offset.y - 15f, safe.offset.y, 1e-3f)
    }

    @Test
    fun toggleSchematicDoubleTapZoomsInAroundTapAndResetsWhenZoomed() {
        val viewport = Size(1000f, 1200f)
        val pivot = Offset(500f, 600f)
        val tap = Offset(600f, 500f)
        val zoomed = toggleSchematicDoubleTap(SchematicTransform(), tap, pivot, viewport)
        assertEquals(SCHEMATIC_DOUBLE_TAP_SCALE, zoomed.scale, 1e-4f)
        val pinned = transformSchematicPoint(tap, pivot, zoomed)
        assertEquals(tap.x, pinned.x, 1e-3f)
        assertEquals(tap.y, pinned.y, 1e-3f)

        val reset = toggleSchematicDoubleTap(zoomed, tap, pivot, viewport)
        assertEquals(SchematicTransform(1f, Offset.Zero), reset)
    }

    @Test
    fun fitToRectRespectsSafeInsetPadding() {
        val p1 = GeoPoint(52.10, 5.10)
        val p2 = GeoPoint(52.00, 5.20)
        val safeRect = Rect(left = 40f, top = 120f, right = 960f, bottom = 1400f)
        val project = fitToRect(geoBoundsOf(listOf(p1, p2)), safeRect, margin = 48f)
        val a = project(p1)
        val b = project(p2)
        assertTrue(a.x in safeRect.left..safeRect.right && b.x in safeRect.left..safeRect.right)
        assertTrue(a.y in safeRect.top..safeRect.bottom && b.y in safeRect.top..safeRect.bottom)
        assertTrue(a.x < b.x && a.y < b.y)
    }
}
