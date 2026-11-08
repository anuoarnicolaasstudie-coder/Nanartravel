package nl.nanartravel.app.data.model

import java.time.LocalDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisruptionTest {

    /** As NS sent it: the line runs Utrecht to Leiden, but only Bodegraven to Alphen is affected. */
    private val works = Disruption(
        id = "works",
        type = DisruptionType.MAINTENANCE,
        title = "Utrecht - Leiden",
        cause = "engineering works",
        impactedSection = "Utrecht - Leiden",
        expectedDuration = null,
        sections = listOf(
            AffectedSection(
                stops = listOf(
                    SectionStop("UT", "Utrecht Centraal"),
                    SectionStop("WD", "Woerden"),
                    SectionStop("BDG", "Bodegraven"),
                    SectionStop("APN", "Alphen a/d Rijn"),
                    SectionStop("LEDN", "Leiden Centraal"),
                ),
                stretchStart = 2,
                stretchEnd = 3,
            ),
        ),
    )

    private fun station(name: String, id: String = name.lowercase(), isBusStop: Boolean = false) =
        Station(id, name, name, isBusStop = isBusStop)

    private fun journey(
        from: Station,
        to: Station,
        stops: List<String> = emptyList(),
        mode: TransitMode = TransitMode.INTERCITY,
        operator: Operator = Operator.NS,
    ): Journey {
        val start = LocalDateTime.of(2026, 11, 5, 9, 0)
        val leg = JourneyLeg(
            tripId = "ride",
            mode = mode,
            operator = operator,
            lineName = "Intercity",
            direction = to.name,
            from = from,
            to = to,
            plannedDeparture = start,
            plannedArrival = start.plusMinutes(30),
            intermediateStops = stops,
        )
        return Journey("id", from, to, listOf(leg))
    }

    private val utrecht = station("Utrecht Centraal", "ut")

    @Test
    fun aTrainThatOnlyStartsOnTheSameLineIsNotAffected() {
        assertFalse(works.affectsJourney(journey(utrecht, station("Eindhoven Centraal", "ehv"), listOf("'s-Hertogenbosch"))))
    }

    @Test
    fun aTrainOverTheAffectedStretchIsAffected() {
        assertTrue(works.affectsJourney(journey(utrecht, station("Leiden Centraal"), listOf("Woerden", "Alphen a/d Rijn"))))
    }

    @Test
    fun aTrainThatSkipsTheStationsOfTheStretchIsStillAffected() {
        assertTrue(works.affectsJourney(journey(utrecht, station("Leiden Centraal"))))
    }

    @Test
    fun aTrainThatStopsBeforeTheStretchIsNotAffected() {
        assertFalse(works.affectsJourney(journey(utrecht, station("Woerden"))))
        assertFalse(works.affectsJourney(journey(station("Alphen aan den Rijn"), station("Leiden Centraal"))))
    }

    @Test
    fun aRegularBusOrTramIsNotAffected() {
        val from = station("Bodegraven, OV halte Stationsplein", isBusStop = true)
        val to = station("Alphen a/d Rijn, Centrumzijde,OV-busstation", isBusStop = true)
        assertFalse(works.affectsJourney(journey(from, to, mode = TransitMode.TRAM, operator = Operator.UOV)))
        assertFalse(works.affectsJourney(journey(from, to, mode = TransitMode.BUS, operator = Operator.ARRIVA)))
    }

    @Test
    fun theBusNsRunsInsteadOfTheTrainIsAffected() {
        // The stop names as the NS API returned them for Utrecht to Alphen during these works.
        val from = station("Bodegraven, OV halte Stationsplein", isBusStop = true)
        val to = station("Alphen a/d Rijn, Centrumzijde,OV-busstation(uitstap)Prins Bernardln", isBusStop = true)
        assertTrue(works.affectsJourney(journey(from, to, mode = TransitMode.BUS)))
    }

    @Test
    fun anNsBusAwayFromTheStretchIsNotAffected() {
        val from = station("Utrecht, Jaarbeursplein", isBusStop = true)
        val to = station("Woerden, Station", isBusStop = true)
        assertFalse(works.affectsJourney(journey(from, to, mode = TransitMode.BUS)))
    }

    @Test
    fun aDepartureBoardOnlyWarnsOnTheStretchItself() {
        assertFalse(works.affectsStation(utrecht))
        assertTrue(works.affectsStation(station("Bodegraven", "bdg")))
        assertFalse(works.affectsStation(station("Bodegraven", isBusStop = true)))
    }

    @Test
    fun aClosedStationAffectsTrainsThatGoThrough() {
        val closed = works.copy(sections = listOf(works.sections.single().copy(stretchStart = 1, stretchEnd = 1)))
        assertTrue(closed.affectsJourney(journey(utrecht, station("Leiden Centraal"))))
        assertTrue(closed.affectsJourney(journey(utrecht, station("Woerden"))))
        assertFalse(closed.affectsJourney(journey(station("Bodegraven"), station("Leiden Centraal"))))
    }

    @Test
    fun anAnnouncementMatchesWholeStationNamesInItsTitle() {
        val notice = works.copy(title = "Engineering work at Rotterdam Centraal on Saturday", sections = emptyList())
        assertTrue(notice.affectsJourney(journey(station("Rotterdam Centraal"), utrecht)))
        assertFalse(notice.affectsJourney(journey(utrecht, station("Rotterdam Alexander"))))
        val best = notice.copy(title = "Best wishes from NS")
        assertTrue(best.affectsJourney(journey(station("Best"), utrecht)))
        assertFalse(best.copy(title = "Bestuur").affectsJourney(journey(station("Best"), utrecht)))
    }
}
