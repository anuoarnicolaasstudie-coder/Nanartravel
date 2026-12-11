package nl.nanartravel.app.ui.planner

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.RouteRecommendation
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.i18n.DutchStrings
import nl.nanartravel.app.ui.i18n.EnglishStrings
import nl.nanartravel.app.ui.i18n.liquid
import nl.nanartravel.app.ui.saved.SavedRouteWithPreview
import nl.nanartravel.app.ui.saved.savedRouteListIndex
import nl.nanartravel.app.ui.saved.savedRowOffsetInList
import nl.nanartravel.app.ui.saved.savedRowScrollOffsetPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun commuteStatusSurfacesEarlyCancelledMissedAndScheduledOnly() {
        val ut = Station("ut", "Utrecht Centraal", "Utrecht")
        val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
        val std = Station("std", "Sittard", "Sittard")
        val t = LocalDateTime.of(2026, 11, 14, 9, 0)
        val route = SavedRoute(1L, ut, ehv, pinned = true, platformAlerts = false)

        val earlyLeg = JourneyLeg("b1", TransitMode.BUS, Operator.UOV, "Bus 29", "Science Park", ut, ehv, t, t.plusMinutes(20), departureDelayMin = -3, arrivalDelayMin = -3)
        val earlyInfo = NextCommuteInfo(route, Journey("j-early", ut, ehv, listOf(earlyLeg)), t.minusMinutes(3), disruptionTitle = null)
        assertEquals(EnglishStrings.earlyOnRoute(-3), commuteStatusText(earlyInfo, EnglishStrings))
        assertTrue(earlyInfo.isDisrupted)
        assertTrue(earlyInfo.isSevere)

        val earlyPlatformLeg = earlyLeg.copy(departurePlatform = "B2", plannedDeparturePlatform = "B1")
        val earlyPlatformInfo = NextCommuteInfo(route, Journey("j-early-plat", ut, ehv, listOf(earlyPlatformLeg)), t.minusMinutes(3), disruptionTitle = null)
        assertEquals(EnglishStrings.earlyAndPlatformChange(-3), commuteStatusText(earlyPlatformInfo, EnglishStrings))

        val cancelledInfo = NextCommuteInfo(route, Journey("j-cancel", ut, ehv, listOf(earlyLeg.copy(departureDelayMin = 0, cancelled = true))), t, disruptionTitle = null)
        assertEquals(EnglishStrings.cancelledLabel, commuteStatusText(cancelledInfo, EnglishStrings))
        assertTrue(cancelledInfo.isSevere)

        val missedInfo = NextCommuteInfo(route, Journey("j-missed", ut, ehv, listOf(earlyLeg.copy(departureDelayMin = 0, connectionMissed = true))), t, disruptionTitle = null)
        assertEquals(EnglishStrings.missedConnection, commuteStatusText(missedInfo, EnglishStrings))
        assertTrue(missedInfo.isSevere)

        val scheduledLeg = earlyLeg.copy(departureDelayMin = 0, arrivalDelayMin = 0, isRealTime = false)
        val scheduledInfo = NextCommuteInfo(route, Journey("j-sched", ut, ehv, listOf(scheduledLeg)), t, disruptionTitle = null)
        assertEquals(EnglishStrings.liquid.scheduledOnlyLabel, commuteStatusText(scheduledInfo, EnglishStrings))

        val liveLeg = JourneyLeg("t2", TransitMode.INTERCITY, Operator.NS, "IC", "Sittard", ehv, std, t.plusMinutes(25), t.plusMinutes(60), isRealTime = true)
        val partialInfo = NextCommuteInfo(route, Journey("j-partial", ut, std, listOf(scheduledLeg, liveLeg)), t, disruptionTitle = null)
        assertEquals(EnglishStrings.liquid.partialRealTimeLabel, commuteStatusText(partialInfo, EnglishStrings))
    }

    @Test
    fun compactDurationFormatsMinutesAndHoursCleanly() {
        assertEquals("0 min", compactDuration(0L, DutchStrings.hourUnit))
        assertEquals("0 min", compactDuration(-5L, EnglishStrings.hourUnit))
        assertEquals("51 min", compactDuration(51L, DutchStrings.hourUnit))
        assertEquals("1u 04", compactDuration(64L, DutchStrings.hourUnit))
        assertEquals("1h 04", compactDuration(64L, EnglishStrings.hourUnit))
        assertEquals("2u 00", compactDuration(120L, DutchStrings.hourUnit))
    }

    @Test
    fun compactLineLabelStripsRedundantModePrefixesAndShortensDenseTrains() {
        val ut = Station("ut", "Utrecht Centraal", "Utrecht")
        val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
        val t = LocalDateTime.of(2026, 11, 14, 9, 0)
        fun leg(mode: TransitMode, line: String) =
            JourneyLeg("t", mode, Operator.NS, line, "Dir", ut, ehv, t, t.plusMinutes(20))

        assertEquals("341", compactLineLabel(leg(TransitMode.BUS, "Bus 341"), "Bus 341", dense = false))
        assertEquals("Bus", compactLineLabel(leg(TransitMode.BUS, "Bus"), "Bus", dense = true))
        assertEquals("21", compactLineLabel(leg(TransitMode.TRAM, "Tram 21"), "Tram 21", dense = false))
        assertEquals("52", compactLineLabel(leg(TransitMode.METRO, "Metro 52"), "Metro 52", dense = true))
        assertEquals("IC 3500", compactLineLabel(leg(TransitMode.INTERCITY, "IC 3500"), "IC 3500", dense = false))
        assertEquals("IC", compactLineLabel(leg(TransitMode.INTERCITY, "IC 3500"), "IC 3500", dense = true))
        assertEquals("SPR 6900", compactLineLabel(leg(TransitMode.SPRINTER, "SPR 6900"), "SPR 6900", dense = false))
        assertEquals("SPR", compactLineLabel(leg(TransitMode.SPRINTER, "SPR 6900"), "SPR 6900", dense = true))
        assertEquals("Intercity direct", compactLineLabel(leg(TransitMode.INTERCITY, "Intercity direct"), "Intercity direct", dense = true))
        assertEquals("Snelbus ipv trein", compactLineLabel(leg(TransitMode.BUS, "Snelbus ipv trein"), "Snelbus ipv trein", dense = true))
        assertEquals("IC", compactLineLabel(leg(TransitMode.INTERCITY, "  "), "  ", dense = false))
    }

    @Test
    fun plannerJourneyListIndexAccountsForAllOptionalHeaders() {
        val ut = Station("ut", "Utrecht Centraal", "Utrecht")
        val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
        val t = LocalDateTime.of(2026, 11, 14, 9, 0)
        val leg = JourneyLeg("t1", TransitMode.INTERCITY, Operator.NS, "IC", "Venlo", ut, ehv, t, t.plusMinutes(45))
        val j0 = Journey("j0", ut, ehv, listOf(leg))
        val j1 = Journey("j1", ut, ehv, listOf(leg))
        val route = SavedRoute(1L, ut, ehv, pinned = true, platformAlerts = false)

        val empty = PlannerUiState(fromStation = ut, toStation = ehv, journeys = emptyList())
        assertEquals(-1, plannerJourneyListIndex(empty, "j0"))

        // Base: viewing_area(0) + results_header(1) + load_earlier(2) -> j0 at 3, j1 at 4
        val base = PlannerUiState(fromStation = ut, toStation = ehv, journeys = listOf(j0, j1), dataSource = DataSourceStatus.LIVE_NS)
        assertEquals(3, plannerJourneyListIndex(base, "j0"))
        assertEquals(4, plannerJourneyListIndex(base, "j1"))
        assertEquals(-1, plannerJourneyListIndex(base, "missing"))

        // All optional headers: +saved_pills +recommendation +stale_notice -> +3 -> j0 at 6, j1 at 7
        val full = base.copy(
            savedRoutes = listOf(route),
            frequentRouteRecommendation = RouteRecommendation(ut, ehv, 4, "ut->ehv"),
            dataSource = DataSourceStatus.OFFLINE,
        )
        assertEquals(6, plannerJourneyListIndex(full, "j0"))
        assertEquals(7, plannerJourneyListIndex(full, "j1"))
    }

    @Test
    fun lazyItemUnobstructedRejectsClippedAndBehindDockItems() {
        assertTrue(isLazyItemUnobstructed(itemOffset = 0, itemSize = 240, viewportEndOffset = 2000, afterContentPadding = 500))
        assertTrue(isLazyItemUnobstructed(itemOffset = 1260, itemSize = 240, viewportEndOffset = 2000, afterContentPadding = 500))
        assertFalse(isLazyItemUnobstructed(itemOffset = -10, itemSize = 240, viewportEndOffset = 2000, afterContentPadding = 500))
        assertFalse(isLazyItemUnobstructed(itemOffset = 1270, itemSize = 240, viewportEndOffset = 2000, afterContentPadding = 500))
        assertFalse(isLazyItemUnobstructed(itemOffset = 0, itemSize = 0, viewportEndOffset = 2000, afterContentPadding = 500))
    }

    @Test
    fun savedRouteListIndexAccountsForTripsAndRecommendations() {
        val ut = Station("ut", "Utrecht Centraal", "Utrecht")
        val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
        val r1 = SavedRouteWithPreview(SavedRoute(10L, ut, ehv, pinned = true, platformAlerts = false), null, DataSourceStatus.LIVE_NS)
        val r2 = SavedRouteWithPreview(SavedRoute(20L, ehv, ut, pinned = false, platformAlerts = false), null, DataSourceStatus.LIVE_NS)

        // 0 trips -> empty_trips slot(1): viewing(0), trips_header(1), empty_trips(2), routes_header(3) -> r1=4, r2=5
        assertEquals(4, savedRouteListIndex(0, hasRecommendation = false, routes = listOf(r1, r2), routeId = 10L))
        assertEquals(5, savedRouteListIndex(0, hasRecommendation = false, routes = listOf(r1, r2), routeId = 20L))

        // 2 trips + recommendation: viewing(0), trips_header(1), trip0(2), trip1(3), rec(4), routes_header(5) -> r1=6
        assertEquals(6, savedRouteListIndex(2, hasRecommendation = true, routes = listOf(r1, r2), routeId = 10L))
        assertEquals(-1, savedRouteListIndex(2, hasRecommendation = true, routes = listOf(r1, r2), routeId = 99L))
    }

    @Test
    fun savedRowHelpersCenterDeepRowInsideTallCardViewport() {
        // Card starts at list offset -120, cardTopRoot=100, rowTopRoot=950 -> rowOffsetInList=730
        assertEquals(730, savedRowOffsetInList(cardListOffset = -120, cardTopRoot = 100f, rowTopRoot = 950f))
        // Tall card: row sits 1100px down inside card, rowHeight=120, clearBottom=1500 -> scrollOffset = 1100 - 690 = 410
        assertEquals(410, savedRowScrollOffsetPx(rowOffsetInCard = 1100, rowHeight = 120, viewportEndOffset = 1900, afterContentPadding = 400))
        // Top row inside card clamps scroll offset cleanly to 0
        assertEquals(0, savedRowScrollOffsetPx(rowOffsetInCard = 180, rowHeight = 120, viewportEndOffset = 1900, afterContentPadding = 400))
    }
}
