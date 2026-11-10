package nl.nanartravel.app.alerts

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A walk east to a stop, then a bus further east: easy to place positions on. Shared with [MissedRidesTest]. */
internal object TripFixture {
    val t: LocalDateTime = LocalDateTime.of(2026, 11, 10, 8, 0)
    val home = Station("home", "Home", "Home", location = GeoPoint(52.0, 5.0), isAddress = true)
    val stop = Station("stop", "Stop", "Stop", location = GeoPoint(52.0, 5.01))
    val end = Station("end", "End", "End", location = GeoPoint(52.0, 5.09))

    fun leg(id: String, from: Station, to: Station, start: Long, end: Long, mode: TransitMode) = JourneyLeg(
        tripId = id, mode = mode, operator = null, lineName = id, direction = to.name, from = from, to = to,
        plannedDeparture = t.plusMinutes(start), plannedArrival = t.plusMinutes(end),
        accessRole = if (mode == TransitMode.WALK) AccessRole.FIRST_MILE else null,
        routeColor = if (mode == TransitMode.WALK) null else 0xFFE30613,
    )

    val journey = Journey(
        "j", home, end,
        listOf(leg("walk", home, stop, 0, 10, TransitMode.WALK), leg("12", stop, end, 12, 32, TransitMode.BUS)),
    )

    /** A point [fraction] of the way east from [a] to [b]. */
    fun between(a: Station, b: Station, fraction: Double) = GeoPoint(
        a.location!!.lat + (b.location!!.lat - a.location!!.lat) * fraction,
        a.location!!.lng + (b.location!!.lng - a.location!!.lng) * fraction,
    )
}

class TripTrackTest {
    private val f = TripFixture

    @Test
    fun theSegmentsFillTheLineInTheirOwnColours() {
        val track = TripTracks.of(f.journey, f.t, null)
        assertEquals(TripTracks.TOTAL, track.segments.sumOf { it.length })
        assertEquals(TripTracks.WALK_COLOR, track.segments[0].color)
        assertEquals(0xFFE30613, track.segments[1].color)
        assertEquals(listOf(track.segments[0].length), track.points.map { it.position })
    }

    @Test
    fun walkingShowsTheWalkerWhereThePhoneIs() {
        val track = TripTracks.of(f.journey, f.t.plusMinutes(1), f.between(f.home, f.stop, 0.5))
        assertEquals(TransitMode.WALK, track.mode)
        assertTrue(track.fromLocation)
        assertEquals(track.segments[0].length / 2.0, track.progress.toDouble(), 3.0)
        val left = track.metersLeft!!
        assertEquals(343.0, left.toDouble(), 15.0)
    }

    @Test
    fun onTheBusTheBusMovesAlongItsLine() {
        val track = TripTracks.of(f.journey, f.t.plusMinutes(20), f.between(f.stop, f.end, 0.75))
        assertEquals(TransitMode.BUS, track.mode)
        val start = track.segments[0].length
        assertEquals(start + track.segments[1].length * 0.75, track.progress.toDouble(), 3.0)
    }

    @Test
    fun withoutAPositionTheClockDecides() {
        val track = TripTracks.of(f.journey, f.t.plusMinutes(22), null)
        assertFalse(track.fromLocation)
        assertEquals(track.segments[0].length + track.segments[1].length / 2.0, track.progress.toDouble(), 3.0)
    }

    @Test
    fun aPositionFarFromTheLineFallsBackToTheClock() {
        val far = GeoPoint(52.2, 5.05)
        assertFalse(TripTracks.of(f.journey, f.t.plusMinutes(22), far).fromLocation)
    }

    @Test
    fun aShortWalkStillGetsAVisiblePiece() {
        val short = f.journey.copy(legs = listOf(f.leg("walk", f.home, f.stop, 0, 1, TransitMode.WALK), f.journey.legs[1]))
        assertTrue(TripTracks.of(short, f.t, null).segments[0].length >= 70)
    }
}
