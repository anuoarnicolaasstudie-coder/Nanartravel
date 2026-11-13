package nl.nanartravel.app.ui.planner2

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.i18n.DutchStrings
import nl.nanartravel.app.ui.i18n.EnglishStrings
import nl.nanartravel.app.ui.planner.NextCommuteInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerHelpersTest {
    @Test
    fun rollingSegmentsSplitsDigitsIndividually() {
        assertEquals(listOf("Over ", "1", "2", ":", "0", "4"), rollingSegments("Over 12:04"))
        assertEquals(listOf("Nu"), rollingSegments("Nu"))
    }

    @Test
    fun heroCountdownSwitchesToSecondsBelowOneMinute() {
        assertEquals("00:42", heroCountdown(42L, EnglishStrings))
        assertTrue(heroCountdown(180L, DutchStrings).contains("3"))
    }

    @Test
    fun commuteStatusPrioritizesOfflineThenDelayThenDisruption() {
        val ut = Station("ut", "Utrecht Centraal", "Utrecht")
        val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
        val t = LocalDateTime.of(2026, 11, 14, 9, 0)
        val leg = JourneyLeg("t1", TransitMode.INTERCITY, Operator.NS, "IC", "Venlo", ut, ehv, t, t.plusMinutes(45), departureDelayMin = 5)
        val journey = Journey("j1", ut, ehv, listOf(leg))
        val route = SavedRoute(1L, ut, ehv, pinned = true, platformAlerts = false)

        val offline = NextCommuteInfo(route, journey, t, disruptionTitle = "Storing", isOffline = true)
        assertEquals(EnglishStrings.offlineStatus, commuteStatusText(offline, EnglishStrings))

        val delayed = NextCommuteInfo(route, journey, t, disruptionTitle = null, isOffline = false)
        assertEquals(EnglishStrings.delayOnRoute(5), commuteStatusText(delayed, EnglishStrings))
    }
}
