package nl.nanartravel.app.ui.saved

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDateTime
import java.time.ZoneId
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.repository.RouteHistoryEntry
import nl.nanartravel.app.data.repository.RouteHistoryRepository
import nl.nanartravel.app.data.repository.RouteHistoryRetention
import nl.nanartravel.app.data.repository.RouteRecommendation
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.LivingCanvas
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.kit.LiquidNavBar
import nl.nanartravel.app.ui.kit.LiquidSheetScene
import nl.nanartravel.app.ui.kit.LiquidTab
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.liquid.rememberLiquidState
import nl.nanartravel.app.ui.trips.JourneyTripControls

private fun sampleSavedState(): Pair<SavedUiState, JourneyTripControls> {
    val repo = MockTransitRepository()
    val time = LocalDateTime.of(2026, 11, 4, 8, 25)
    val ut = repo.station("ut")!!
    val ehv = repo.station("ehv")!!
    val std = repo.station("std")!!
    val r1 = SavedRoute(1L, ut, ehv, pinned = true, platformAlerts = true)
    val r2 = SavedRoute(2L, ehv, std, pinned = true, platformAlerts = false)
    val j1 = repo.nextJourney("ut", "ehv", time)
    val j2 = repo.nextJourney("ehv", "std", time)
    val trips = j1?.let { listOf(ScheduledTrip(id = 10L, journey = it, reminderMinutes = 15, transferAlerts = true)) }.orEmpty()
    val nowMs = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val histKey = RouteHistoryRepository.routeKey(ut, std)
    val histEntries = listOf(
        RouteHistoryEntry(histKey, ut, std, count = 4, firstUsedEpochMs = nowMs - 3 * RouteHistoryRepository.DAY_MS, lastUsedEpochMs = nowMs),
        RouteHistoryEntry(RouteHistoryRepository.routeKey(ut, ehv), ut, ehv, count = 2, firstUsedEpochMs = nowMs - RouteHistoryRepository.DAY_MS, lastUsedEpochMs = nowMs - 3_600_000L),
    )
    return SavedUiState(
        items = listOf(SavedRouteWithPreview(r1, j1), SavedRouteWithPreview(r2, j2)),
        stations = repo.stations,
        pinnedCount = 2,
        alertsEnabledCount = 1,
        isLoaded = true,
        historyEntries = histEntries,
        historyRetention = RouteHistoryRetention.ONE_MONTH,
        frequentRouteRecommendation = RouteRecommendation(ut, std, count = 4, key = histKey),
        savedRouteKeys = setOf(RouteHistoryRepository.routeKey(ut, ehv), RouteHistoryRepository.routeKey(ehv, std)),
    ) to JourneyTripControls(trips = trips)
}

@Composable
private fun SavedPreviewContent(themeMode: ThemeMode) {
    val (state, tripControls) = sampleSavedState()
    val tabLiquid = rememberLiquidState()
    NanarDesignTheme(themeMode = themeMode) {
        LiquidSheetScene(activeTabLiquid = tabLiquid) {
            CompositionLocalProvider(LocalTabLiquid provides tabLiquid) {
                Box(Modifier.fillMaxSize()) {
                    LivingCanvas(Modifier.fillMaxSize()) {}
                    SavedScreen(
                        state = state,
                        themeMode = themeMode,
                        onCycleTheme = {},
                        showAddSheet = false,
                        onDismissAddSheet = {},
                        onTogglePinned = {},
                        onTogglePlatformAlerts = { _, _ -> },
                        onDeleteRoute = {},
                        onAddRoute = { _, _, _, _ -> },
                        onOpenInPlanner = {},
                        tripControls = tripControls,
                    )
                    LiquidNavBar(
                        currentTab = LiquidTab.SAVED,
                        savedAlertCount = state.alertsEnabledCount,
                        onSelectTab = {},
                        liquidState = tabLiquid,
                        showAddRoute = true,
                        onAddRoute = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Saved Light")
@Composable
private fun SavedScreenLightPreview() = SavedPreviewContent(ThemeMode.LIGHT)

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Saved Dark")
@Composable
private fun SavedScreenDarkPreview() = SavedPreviewContent(ThemeMode.DARK)
