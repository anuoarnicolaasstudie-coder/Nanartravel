package nl.nanartravel.app.data.remote

import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.i18n.DutchStrings
import nl.nanartravel.app.ui.i18n.EnglishStrings
import nl.nanartravel.app.ui.i18n.serviceMessage
import org.junit.Assert.assertEquals
import org.junit.Test

/** Route names and categories as Transitous and NS returned them at Dutch stations. */
class TrainTypeMappingTest {

    private val utrecht = MockTransitRepository().station("ut")!!

    private fun transitous(mode: String, route: String?) = TransitousMappers.mapMode(mode, route)

    @Test
    fun regionalRailIsSplitByItsRouteName() {
        listOf("Intercity", "Intercity IC23", "Sneltrein RE1", "Sneltrein RE18", "RE19").forEach {
            assertEquals(it, TransitMode.INTERCITY, transitous("REGIONAL_RAIL", it))
        }
        listOf("Sprinter", "Sprinter RS23", "Stoptrein", "Stoptrein RS12", "RB51").forEach {
            assertEquals(it, TransitMode.SPRINTER, transitous("REGIONAL_RAIL", it))
        }
    }

    @Test
    fun aWordThatOnlyContainsTheLettersDoesNotCount() {
        assertEquals(TransitMode.SPRINTER, transitous("REGIONAL_RAIL", "Metropolitan Line"))
        assertEquals(TransitMode.SPRINTER, transitous("REGIONAL_RAIL", "Regionet"))
    }

    @Test
    fun otherModesKeepTheirMeaning() {
        assertEquals(TransitMode.INTERCITY, transitous("HIGHSPEED_RAIL", "ICE 123"))
        assertEquals(TransitMode.BUS, transitous("COACH", "FlixBus N1386"))
        assertEquals(TransitMode.TRAM, transitous("TRAM", "20"))
        assertEquals(TransitMode.METRO, transitous("SUBWAY", "51"))
    }

    private fun departure(category: String, type: String = "TRAIN", operator: String = "NS") = NsApiMappers.mapDeparture(
        NsDepartureDto(
            plannedDateTime = "2026-11-05T09:00:00+01:00",
            product = NsProductDto(number = "925009", categoryCode = category, type = type, operatorName = operator),
        ),
        utrecht,
    )!!

    @Test
    fun nsBoardsSortTrainsTheSameWay() {
        listOf("IC", "ICD", "ICE", "ECD", "S").forEach { assertEquals(it, TransitMode.INTERCITY, departure(it).mode) }
        listOf("SPR", "ST").forEach { assertEquals(it, TransitMode.SPRINTER, departure(it).mode) }
    }

    @Test
    fun aReplacementBusIsABusEvenWhenNsCallsItATrain() {
        val bus = departure("BST")
        assertEquals(TransitMode.BUS, bus.mode)
        assertEquals("", bus.badgeLabel)
        assertEquals("Bus", bus.lineName)
        assertEquals(TransitMode.BUS, departure("BSN").mode)
    }

    @Test
    fun theBadgeShowsTheRealCategory() {
        assertEquals("ICE", departure("ICE", operator = "NS Int").badgeLabel)
        assertEquals("ST", departure("ST", operator = "Arriva").badgeLabel)
    }

    @Test
    fun bothWaysOfWritingNsAreNs() {
        assertEquals(Operator.NS, NsApiMappers.mapOperator("Nederlandse Spoorwegen", null))
        assertEquals(Operator.NS, NsApiMappers.mapOperator("NS International", null))
    }

    @Test
    fun theMessagesNsLeavesInDutchAreTranslated() {
        assertEquals("Shorter train, extra busy", EnglishStrings.serviceMessage("Kortere trein, extra druk"))
        assertEquals("Shorter train, extra busy", EnglishStrings.serviceMessage("Kortere trein, extra druk en meer"))
        assertEquals("Departs from the UK Terminal", EnglishStrings.serviceMessage("Vertrek van UK Terminal"))
    }

    @Test
    fun otherMessagesAreShownAsTheyAre() {
        assertEquals("Rear trainset till Alkmaar", EnglishStrings.serviceMessage("Rear trainset till Alkmaar"))
        assertEquals("Een onbekende melding", EnglishStrings.serviceMessage("Een onbekende melding"))
        assertEquals("Kortere trein, extra druk", DutchStrings.serviceMessage("Kortere trein, extra druk"))
    }
}
