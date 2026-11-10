package nl.nanartravel.app.data.remote

import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteShapesTest {
    private fun stop(code: String, name: String) = NsJourneyStopDto(id = "${code}_0", stop = NsJourneyStopInfo(name))

    private val run = listOf(
        stop("ASD", "Amsterdam Centraal"),
        stop("UT", "Utrecht Centraal"),
        stop("UTVR", "Utrecht Vaartsche Rijn"),
        stop("HT", "'s-Hertogenbosch"),
        stop("EHV", "Eindhoven Centraal"),
    )

    @Test
    fun decodesGooglesOwnExampleAndTransitousPrecision() {
        val google = RouteShapes.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@", precision = 5)
        assertEquals(listOf(GeoPoint(38.5, -120.2), GeoPoint(40.7, -120.95), GeoPoint(43.252, -126.453)), google)

        // The same text read with seven decimals is a hundred times smaller: the precision has to be honoured.
        assertEquals(0.385, RouteShapes.decodePolyline("_p~iF~ps|U", precision = 7).single().lat, 1e-9)
        assertTrue(RouteShapes.decodePolyline("not a polyline \u0001", precision = 7).isEmpty())
    }

    @Test
    fun namesEveryStationOnTheWayAlsoTheOnesTheTrainPasses() {
        val utrecht = Station("ut", "Utrecht Centraal", "Utrecht CS")
        val eindhoven = Station("nl-123", "Eindhoven Centraal", "Eindhoven CS", nsCode = "EHV")
        assertEquals(listOf("UT", "UTVR", "HT", "EHV"), RouteShapes.stationCodesBetween(run, utrecht, eindhoven))
    }

    @Test
    fun aTrainThatDoesNotRunThatWayHasNoTrack() {
        val utrecht = Station("ut", "Utrecht Centraal", "Utrecht CS")
        val amsterdam = Station("asd", "Amsterdam Centraal", "Amsterdam CS")
        assertNull("the other direction", RouteShapes.stationCodesBetween(run, utrecht, amsterdam))
        assertNull(RouteShapes.stationCodesBetween(run, utrecht, Station("zl", "Zwolle", "Zwolle")))
    }

    @Test
    fun geoJsonCoordinatesAreLongitudeFirst() {
        val track = NsTrackResponse(listOf(NsTrackFeatureDto(NsTrackGeometryDto(listOf(listOf(5.1106, 52.089))))))
        assertEquals(listOf(GeoPoint(lat = 52.089, lng = 5.1106)), RouteShapes.pointsOf(track))
    }
}
