package nl.nanartravel.app.ui.planner2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.components.LocalNanarPowerState
import nl.nanartravel.app.ui.components.rememberNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.i18n.DutchStrings
import nl.nanartravel.app.ui.i18n.LocalAppStrings
import nl.nanartravel.app.ui.kit.LiquidNavBar
import nl.nanartravel.app.ui.kit.LiquidSheetScene
import nl.nanartravel.app.ui.kit.LiquidTab
import nl.nanartravel.app.ui.kit.LocalLiquidSnackbar
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.kit.rememberLiquidSnackbarState
import nl.nanartravel.app.ui.liquid.LiquidLight
import nl.nanartravel.app.ui.liquid.LocalLiquidLight
import nl.nanartravel.app.ui.liquid.rememberLiquidState
import nl.nanartravel.app.ui.motion.LocalAmbientClock
import nl.nanartravel.app.ui.motion.rememberAmbientClock
import nl.nanartravel.app.ui.planner.NextCommuteInfo
import nl.nanartravel.app.ui.planner.PlannerUiState

private fun previewPlannerState(): PlannerUiState {
    val ut = Station("ut", "Utrecht Centraal", "Utrecht CS")
    val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven CS")
    val ams = Station("asd", "Amsterdam Centraal", "Amsterdam CS")
    val base = LocalDateTime.of(2026, 11, 14, 9, 15)
    val icLeg = JourneyLeg(
        tripId = "ic3500",
        mode = TransitMode.INTERCITY,
        operator = Operator.NS,
        lineName = "IC 3500",
        direction = "Venlo",
        from = ut,
        to = ehv,
        plannedDeparture = base.plusMinutes(7),
        plannedArrival = base.plusMinutes(58),
        departurePlatform = "18",
        plannedDeparturePlatform = "15",
        arrivalPlatform = "4",
        plannedArrivalPlatform = "4",
        crowd = CrowdLevel.MEDIUM,
    )
    val j1 = Journey(id = "j1", from = ut, to = ehv, legs = listOf(icLeg), fareCents = 1790, fareIsEstimate = false)
    val j2 = Journey(
        id = "j2",
        from = ut,
        to = ehv,
        legs = listOf(icLeg.copy(tripId = "ic3502", plannedDeparture = base.plusMinutes(22), plannedArrival = base.plusMinutes(73), departureDelayMin = 3, crowd = CrowdLevel.QUIET)),
        fareCents = 1790,
        fareIsEstimate = false,
    )
    val route = SavedRoute(id = 1L, from = ut, to = ehv, pinned = true, platformAlerts = true)
    val route2 = SavedRoute(id = 2L, from = ut, to = ams, pinned = false, platformAlerts = false)
    return PlannerUiState(
        stations = listOf(ut, ehv, ams),
        fromStation = ut,
        toStation = ehv,
        queryDateTime = base,
        today = base.toLocalDate(),
        journeys = listOf(j1, j2),
        savedRoutes = listOf(route, route2),
        isCurrentRouteSaved = true,
        nextCommute = NextCommuteInfo(route = route, journey = j1, departure = base.plusMinutes(7), disruptionTitle = null),
        dataSource = DataSourceStatus.LIVE_NS,
    )
}

@Composable
private fun PlannerPreviewFrame(themeMode: ThemeMode) {
    CompositionLocalProvider(LocalAppStrings provides DutchStrings) {
        NanarDesignTheme(themeMode = themeMode) {
            val powerState = rememberNanarPowerState(manualLowPower = false)
            val ambientClock = rememberAmbientClock(lowPower = powerState.isLowPowerEffective)
            val liquidLight = remember { LiquidLight() }
            val snackbar = rememberLiquidSnackbarState()
            val tabLiquid = rememberLiquidState()
            CompositionLocalProvider(
                LocalNanarPowerState provides powerState,
                LocalAmbientClock provides ambientClock,
                LocalLiquidLight provides liquidLight,
                LocalLiquidSnackbar provides snackbar,
                LocalTabLiquid provides tabLiquid,
            ) {
                LiquidSheetScene(activeTabLiquid = tabLiquid) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PlannerScreen2(
                            state = remember { previewPlannerState() },
                            themeMode = themeMode,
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
                            tabLiquid = tabLiquid,
                        )
                        LiquidNavBar(
                            currentTab = LiquidTab.PLANNER,
                            savedAlertCount = 1,
                            onSelectTab = {},
                            liquidState = tabLiquid,
                            showAddRoute = false,
                            onAddRoute = {},
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Planner2 — Porcelain Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PlannerScreen2LightPreview() {
    PlannerPreviewFrame(ThemeMode.LIGHT)
}

@Preview(name = "Planner2 — Obsidian Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PlannerScreen2DarkPreview() {
    PlannerPreviewFrame(ThemeMode.DARK)
}
