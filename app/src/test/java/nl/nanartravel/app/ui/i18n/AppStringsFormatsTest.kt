package nl.nanartravel.app.ui.i18n

import java.time.LocalDate
import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Test

class AppStringsFormatsTest {

    private val today = LocalDate.of(2026, 11, 5)

    @Test
    fun durationsUseTheHourUnitOfTheLanguage() {
        assertEquals("1 h 4 min", EnglishStrings.duration(64))
        assertEquals("1 u 4 min", DutchStrings.duration(64))
        assertEquals("48 min", EnglishStrings.duration(48))
        assertEquals("1 h 05 min", EnglishStrings.countdown(3900))
        assertEquals("12:04", EnglishStrings.countdown(724))
    }

    @Test
    fun platformsAndStopsAreNamedInTheLanguage() {
        assertEquals("Platform 19", EnglishStrings.platformLabel(TransitMode.INTERCITY, "19"))
        assertEquals("Spoor 19", DutchStrings.platformLabel(TransitMode.SPRINTER, "19"))
        assertEquals("Stop H1", EnglishStrings.platformLabel(TransitMode.TRAM, "H1"))
        assertEquals("Halte C12", DutchStrings.platformLabel(TransitMode.BUS, "C12"))
    }

    @Test
    fun datesAndPricesFollowTheLanguage() {
        assertEquals("Today", EnglishStrings.relativeDate(today, today))
        assertEquals("Tomorrow", EnglishStrings.relativeDate(today.plusDays(1), today))
        assertEquals("Vandaag", DutchStrings.relativeDate(today, today))
        assertEquals("Sat 7 Nov", EnglishStrings.relativeDate(today.plusDays(2), today))
        assertEquals("€12.40", EnglishStrings.euro(1240))
        assertEquals("€ 12,40", DutchStrings.euro(1240))
    }

    @Test
    fun legTitlesWriteTheServiceOut() {
        val journey = MockTransitRepository()
            .planJourneys("ut", "ehv", LocalDateTime.of(2026, 11, 4, 9, 0), TimeMode.DEPART)
            .first { it.transfers == 0 }
        assertEquals("NS Intercity 3500", EnglishStrings.legTitle(journey.transitLegs.single()))
    }

    @Test
    fun replacementBusesAreNamedInTheLanguage() {
        val journey = MockTransitRepository()
            .planJourneys("ut", "ehv", LocalDateTime.of(2026, 11, 4, 9, 0), TimeMode.DEPART)
            .first { it.transfers == 0 }
        val bus = journey.transitLegs.single().copy(mode = TransitMode.BUS, lineName = "Snelbus ipv trein")
        assertEquals("Express bus replacing train", EnglishStrings.lineName(bus))
        assertEquals("NS Express bus replacing train", EnglishStrings.legTitle(bus))
        assertEquals("Snelbus ipv trein", DutchStrings.lineName(bus))
    }

    @Test
    fun aWalkHasNoLineNameOfItsOwnInEnglish() {
        val journey = MockTransitRepository()
            .planJourneys("usp", "ehv", LocalDateTime.of(2026, 11, 4, 9, 0), TimeMode.DEPART)
            .first { it.transfers > 0 }
        val walk = journey.legs.first { !it.isTransit }
        assertEquals("Walk", EnglishStrings.legName(walk))
        assertEquals("Lopen", DutchStrings.legName(walk))
    }
}
