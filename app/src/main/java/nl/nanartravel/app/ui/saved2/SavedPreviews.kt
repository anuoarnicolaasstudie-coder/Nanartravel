package nl.nanartravel.app.ui.saved2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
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
import nl.nanartravel.app.ui.saved.SavedRouteWithPreview
import nl.nanartravel.app.ui.saved.SavedUiState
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
    return SavedUiState(
        items = listOf(SavedRouteWithPreview(r1, j1), SavedRouteWithPreview(r2, j2)),
        stations = repo.stations,
        pinnedCount = 2,
        alertsEnabledCount = 1,
        isLoaded = true,
    ) to JourneyTripControls(trips = trips)
}

@Composable
private fun Saved2PreviewContent(themeMode: ThemeMode) {
    val (state, tripControls) = sampleSavedState()
    val tabLiquid = rememberLiquidState()
    NanarDesignTheme(themeMode = themeMode) {
        LiquidSheetScene(activeTabLiquid = tabLiquid) {
            CompositionLocalProvider(LocalTabLiquid provides tabLiquid) {
                Box(Modifier.fillMaxSize()) {
                    LivingCanvas(Modifier.fillMaxSize()) {}
                    SavedScreen2(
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

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Saved2 Light")
@Composable
private fun SavedScreen2LightPreview() = Saved2PreviewContent(ThemeMode.LIGHT)

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Saved2 Dark")
@Composable
private fun SavedScreen2DarkPreview() = Saved2PreviewContent(ThemeMode.DARK)
