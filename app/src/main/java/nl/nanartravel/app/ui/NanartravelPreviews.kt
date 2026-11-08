package nl.nanartravel.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.components.AppTab
import nl.nanartravel.app.ui.components.FloatingBarEdgeFade
import nl.nanartravel.app.ui.components.OneUiFloatingBar
import nl.nanartravel.app.ui.components.backdropSource
import nl.nanartravel.app.ui.components.rememberBackdropState
import nl.nanartravel.app.ui.departures.DeparturesScreen
import nl.nanartravel.app.ui.departures.DeparturesUiState
import nl.nanartravel.app.ui.planner.NextCommuteInfo
import nl.nanartravel.app.ui.planner.PlannerScreen
import nl.nanartravel.app.ui.planner.PlannerUiState
import nl.nanartravel.app.ui.saved.SavedRouteWithPreview
import nl.nanartravel.app.ui.saved.SavedScreen
import nl.nanartravel.app.ui.saved.SavedUiState
import nl.nanartravel.app.ui.theme.NanartravelTheme

private val previewRepo = MockTransitRepository()
private val previewTime = LocalDateTime.of(2026, 11, 4, 8, 25)

@Composable
private fun samplePlannerState(): PlannerUiState {
    val ut = previewRepo.station("ut")!!
    val ehv = previewRepo.station("ehv")!!
    val std = previewRepo.station("std")!!
    val journeys = JourneyPlanner(previewRepo).plan("ut", "ehv", previewTime, TimeMode.DEPART)
    val saved = listOf(
        SavedRoute(1L, ut, ehv, pinned = true, platformAlerts = true),
        SavedRoute(2L, ehv, std, pinned = true, platformAlerts = false),
    )
    return PlannerUiState(
        stations = previewRepo.stations,
        fromStation = ut,
        toStation = ehv,
        queryDateTime = previewTime,
        journeys = journeys,
        savedRoutes = saved,
        isCurrentRouteSaved = true,
        nextCommute = NextCommuteInfo(
            route = saved.first(),
            journey = journeys.first(),
            disruptionTitle = null,
        ),
    )
}

/** A screen with the floating bar on top, as in the app. Previews show the no-blur fallback tint. */
@Composable
private fun PreviewShell(
    themeMode: ThemeMode,
    tab: AppTab,
    screen: @Composable () -> Unit,
) {
    NanartravelTheme(themeMode = themeMode) {
        val backdrop = rememberBackdropState()
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().backdropSource(backdrop)) { screen() }
            FloatingBarEdgeFade(backdrop, Modifier.align(Alignment.BottomCenter))
            OneUiFloatingBar(
                currentTab = tab,
                savedAlertCount = 1,
                onSelectTab = {},
                backdrop = backdrop,
                showAddRoute = tab == AppTab.SAVED,
                onAddRoute = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun PlannerPreviewContent(themeMode: ThemeMode) {
    PreviewShell(themeMode, AppTab.PLANNER) {
        PlannerScreen(
            state = samplePlannerState(),
            themeMode = themeMode,
            onCycleTheme = {},
            onSwapStations = {},
            onSelectFrom = {},
            onSelectTo = {},
            onSelectSavedRoute = {},
            onSetQueryMoment = { _, _ -> },
            onStepTimeMinutes = {},
            onResetTimeNow = {},
            onApplyOptions = {},
            onLoadEarlier = {},
            onLoadLater = {},
            onToggleSaveCurrentRoute = {},
            onSelectJourney = {},
            onDismissJourney = {},
        )
    }
}

@Preview(name = "1. Reisplanner - AMOLED Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PreviewPlannerDark() {
    PlannerPreviewContent(ThemeMode.DARK)
}

@Preview(name = "1b. Reisplanner - One UI Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PreviewPlannerLight() {
    PlannerPreviewContent(ThemeMode.LIGHT)
}

@Preview(name = "1c. Reisplanner - Smal scherm", showBackground = true, widthDp = 340, heightDp = 720)
@Composable
fun PreviewPlannerNarrow() {
    PlannerPreviewContent(ThemeMode.DARK)
}

@Composable
private fun DeparturesPreviewContent(themeMode: ThemeMode) {
    val ut = previewRepo.station("ut")!!
    val deps = previewRepo.departures("ut", previewTime, limit = 10)
    PreviewShell(themeMode, AppTab.DEPARTURES) {
        DeparturesScreen(
            state = DeparturesUiState(
                boardStations = previewRepo.boardStations,
                selectedStation = ut,
                liveClockText = "08:25",
                departures = deps,
                availableModes = deps.map { it.mode }.toSet(),
                platformChangeCount = deps.count { it.platformChanged },
                delayedCount = deps.count { it.delayMin > 0 },
            ),
            themeMode = themeMode,
            onCycleTheme = {},
            onSelectStation = {},
            onSelectModeFilter = {},
        )
    }
}

@Preview(name = "2. Vertrektijden - AMOLED Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PreviewDeparturesDark() {
    DeparturesPreviewContent(ThemeMode.DARK)
}

@Preview(name = "2b. Vertrektijden - One UI Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PreviewDeparturesLight() {
    DeparturesPreviewContent(ThemeMode.LIGHT)
}

@Composable
private fun SavedPreviewContent(themeMode: ThemeMode) {
    val ut = previewRepo.station("ut")!!
    val ehv = previewRepo.station("ehv")!!
    val std = previewRepo.station("std")!!
    val r1 = SavedRoute(1L, ut, ehv, pinned = true, platformAlerts = true)
    val r2 = SavedRoute(2L, ehv, std, pinned = true, platformAlerts = false)
    PreviewShell(themeMode, AppTab.SAVED) {
        SavedScreen(
            state = SavedUiState(
                items = listOf(
                    SavedRouteWithPreview(r1, previewRepo.nextJourney("ut", "ehv", previewTime)),
                    SavedRouteWithPreview(r2, previewRepo.nextJourney("ehv", "std", previewTime)),
                ),
                stations = previewRepo.stations,
                pinnedCount = 2,
                alertsEnabledCount = 1,
                isLoaded = true,
            ),
            themeMode = themeMode,
            onCycleTheme = {},
            showAddSheet = false,
            onDismissAddSheet = {},
            onTogglePinned = {},
            onTogglePlatformAlerts = { _, _ -> },
            onDeleteRoute = {},
            onAddRoute = { _, _, _, _ -> },
            onOpenInPlanner = {},
            onSimulateAlert = {},
        )
    }
}

@Preview(name = "3. Opgeslagen - AMOLED Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PreviewSavedDark() {
    SavedPreviewContent(ThemeMode.DARK)
}

@Preview(name = "3b. Opgeslagen - One UI Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PreviewSavedLight() {
    SavedPreviewContent(ThemeMode.LIGHT)
}
