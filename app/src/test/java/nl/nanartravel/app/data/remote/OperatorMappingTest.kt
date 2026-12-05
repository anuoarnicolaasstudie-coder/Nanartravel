package nl.nanartravel.app.data.remote

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.i18n.EnglishStrings
import nl.nanartravel.app.ui.i18n.legTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OperatorMappingTest {

    private val transit = MockTransitRepository()

    private fun map(name: String?) = NsApiMappers.mapOperator(name, name)

    @Test
    fun operatorsWithBrandingAreRecognised() {
        assertEquals(Operator.NS, map("NS"))
        assertEquals(Operator.UOV, map("U-OV"))
        assertEquals(Operator.UOV, map("Qbuzz U-OV"))
        assertEquals(Operator.UOV, map("U-bus"))
        assertEquals(Operator.QBUZZ, map("Qbuzz"))
        assertEquals(Operator.GVB, map("GVB"))
        assertEquals(Operator.HTM, map("HTM"))
        assertEquals(Operator.HTM, map("HTMBuzz"))
        assertEquals(Operator.ARRIVA, map("RRReis Arriva"))
        assertEquals(Operator.CONNEXXION, map("Transdev"))
    }

    @Test
    fun anUnknownOperatorIsNotPassedOffAsNs() {
        assertEquals(Operator.OTHER, map("RRReis"))
        assertEquals(Operator.OTHER, map("Blauwnet Keolis"))
        assertEquals(Operator.OTHER, map("FlixBus-eu"))
        assertEquals(Operator.OTHER, map(null))
    }

    @Test
    fun shortCodesOnlyMatchWholeWords() {
        assertEquals(Operator.OTHER, map("Bretagne Express"))
    }

    private fun legFor(agency: String?, route: String = "10"): JourneyLeg {
        val time = "2026-11-05T09:00:00Z"
        return TransitousMappers.mapItinerary(
            TransitousItineraryDto(
                legs = listOf(
                    TransitousLegDto(
                        mode = "BUS",
                        from = TransitousPlaceDto(name = "A", lat = 52.0, lon = 5.0),
                        to = TransitousPlaceDto(name = "B", lat = 52.1, lon = 5.1),
                        startTime = time,
                        endTime = "2026-11-05T09:10:00Z",
                        routeShortName = route,
                        agencyName = agency,
                    ),
                ),
            ),
            transit.station("ut")!!,
            transit.station("ehv")!!,
        ) { null }!!.legs.single()
    }

    @Test
    fun aRideOfAnUnknownOperatorShowsItsOwnName() {
        val leg = legFor("FlixBus-eu")
        assertEquals(Operator.OTHER, leg.operator)
        assertEquals("FlixBus Bus 10", EnglishStrings.legTitle(leg))
    }

    @Test
    fun aRideWithoutAnOperatorNameShowsJustTheLine() {
        assertEquals("Bus 10", EnglishStrings.legTitle(legFor(null)))
    }

    @Test
    fun aLineThatAlreadySaysBusDoesNotSayItTwice() {
        assertEquals("Snelbus ipv trein", legFor("NS", "Snelbus ipv trein").lineName)
        assertEquals("FlixBus N1386", legFor("FlixBus-eu", "FlixBus N1386").lineName)
    }

    @Test
    fun aBrandedOperatorKeepsItsBrandName() {
        val leg = legFor("U-OV")
        assertNull(leg.operatorName)
        assertEquals("U-OV Bus 10", EnglishStrings.legTitle(leg))
    }

    @Test
    fun theNsApiMeansNsWhenItLeavesTheOperatorOut() {
        val station = transit.station("ut")!!
        val time = "2026-11-05T09:00:00+01:00"
        val own = NsApiMappers.mapDeparture(NsDepartureDto(plannedDateTime = time, product = NsProductDto(categoryCode = "IC")), station)!!
        val arriva = NsApiMappers.mapDeparture(
            NsDepartureDto(plannedDateTime = time, product = NsProductDto(categoryCode = "ST", operatorName = "Arriva")),
            station,
        )!!
        assertEquals(Operator.NS, own.operator)
        assertEquals(Operator.ARRIVA, arriva.operator)
        assertEquals(TransitMode.SPRINTER, arriva.mode)
        assertEquals(LocalDateTime.of(2026, 11, 5, 9, 0), own.plannedTime)
    }
}
