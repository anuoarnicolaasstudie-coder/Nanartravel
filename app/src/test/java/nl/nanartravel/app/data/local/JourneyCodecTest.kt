package nl.nanartravel.app.data.local

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.planning.withAccessLegs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JourneyCodecTest {

    private val transit = MockTransitRepository()
    private val planner = JourneyPlanner(transit)
    private val time = LocalDateTime.of(2026, 11, 4, 9, 0)

    @Test
    fun aJourneySurvivesTheRoundTripExactly() {
        val options = JourneyOptions(firstMile = AccessMode.OV_FIETS, lastMile = AccessMode.BIKE)
        val gps = Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", location = GeoPoint(52.08, 5.15), isCurrentLocation = true)
        val address = Station("adres", "de Rondom 1", "de Rondom 1", location = GeoPoint(51.45, 5.49), isAddress = true)
        // A bus and train transfer covers walking legs, bike legs, platforms and path positions in one go.
        val journey = transit.planJourneys("usp", "ehv", time, TimeMode.DEPART).first { it.transfers > 0 }
            .copy(from = gps, to = address)
            .withAccessLegs(options)
        assertEquals(journey, JourneyCodec.decode(JourneyCodec.encode(journey)))
    }

    @Test
    fun aMadeUpWalkInATripSavedBeforeIsRemovedWhenReadingIt() {
        val ride = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
        val train = ride.legs.single()
        val oldWalk = train.copy(
            tripId = "last-mile",
            mode = TransitMode.WALK,
            operator = null,
            from = train.to,
            to = train.to.copy(id = "anchor-last_mile-ehv", name = "Eindpunt", shortName = "Eindpunt", location = null),
            plannedDeparture = train.plannedArrival,
            plannedArrival = train.plannedArrival.plusMinutes(5),
            accessRole = AccessRole.LAST_MILE,
        )
        val decoded = JourneyCodec.decode(JourneyCodec.encode(ride.copy(legs = ride.legs + oldWalk)))!!
        assertEquals(1, decoded.legs.size)
        assertEquals(train.actualArrival, decoded.arrival)
    }

    @Test
    fun unreadableDataGivesNullInsteadOfACrash() {
        assertNull(JourneyCodec.decode("not json"))
        assertNull(JourneyCodec.decode("{}"))
        assertNull(JourneyCodec.decode("""{"id":"x","legs":[{"mode":"HOVERCRAFT"}]}"""))
    }

    @Test
    fun shareUrlAndArrivalMappingWorkCorrectly() {
        val ride = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }
            .copy(shareUrl = "https://www.ns.nl/rpx?ctx=ut-ehv")
        val decoded = JourneyCodec.decode(JourneyCodec.encode(ride))!!
        assertEquals("https://www.ns.nl/rpx?ctx=ut-ehv", decoded.shareUrl)
        val summary = nl.nanartravel.app.ui.journey.formatJourneySummary(decoded, nl.nanartravel.app.ui.i18n.DutchStrings)
        org.junit.Assert.assertTrue(summary.contains("https://www.ns.nl/rpx?ctx=ut-ehv"))
        val arr = nl.nanartravel.app.data.remote.NsApiMappers.mapArrival(
            nl.nanartravel.app.data.remote.NsArrivalDto(
                origin = "Amsterdam Centraal",
                name = "NS 3500",
                plannedDateTime = "2026-11-08T15:30:00+0100",
                actualDateTime = "2026-11-08T15:32:00+0100",
                plannedTrack = "5",
                trainCategory = "IC",
            ),
            transit.station("ut")!!,
        )!!
        assertEquals("Amsterdam Centraal", arr.destination)
        assertEquals(2, arr.delayMin)
    }

    @Test
    fun roundTripsConnectionMissedCancelledAndLiveTrainFare() {
        val base = planner.plan("ut", "ehv", time, TimeMode.DEPART).first()
        val modified = base.copy(
            legs = base.legs.mapIndexed { idx, leg ->
                if (idx == 0) leg.copy(connectionMissed = true, cancelled = true) else leg
            },
            liveTrainFareCents = 1850,
        )
        val decoded = JourneyCodec.decode(JourneyCodec.encode(modified))!!
        assertEquals(true, decoded.hasMissedConnection)
        assertEquals(true, decoded.isCancelled)
        assertEquals(1850, decoded.liveTrainFareCents)
    }
}
