package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.design.rememberNanarPowerState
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

private fun previewSampleJourneys(base: LocalDateTime): List<Journey> {
    val home = Station("addr_home", "Venuslaan 12, Utrecht", "Venuslaan", isAddress = true)
    val stop = Station("stop_uov", "Utrecht, Sterrenwijk", "Sterrenwijk", isBusStop = true)
    val ut = Station("ut", "Utrecht Centraal", "Utrecht CS")
    val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven CS")
    val fontys = Station("addr_fontys", "Fontys Eindhoven", "Fontys", isAddress = true)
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
    val jNormal = Journey(id = "j1", from = ut, to = ehv, legs = listOf(icLeg), fareCents = 1790, fareIsEstimate = false)
    val jDelayed = Journey(
        id = "j2",
        from = ut,
        to = ehv,
        legs = listOf(
            icLeg.copy(
                tripId = "ic3502",
                lineName = "IC 3502",
                plannedDeparture = base.plusMinutes(22),
                plannedArrival = base.plusMinutes(73),
                departureDelayMin = 4,
                arrivalDelayMin = 4,
                departurePlatform = "15",
                plannedDeparturePlatform = "15",
                crowd = CrowdLevel.QUIET,
            ),
        ),
        fareCents = 1790,
        fareIsEstimate = false,
    )
    val jMulti = Journey(
        id = "j3",
        from = home,
        to = fontys,
        legs = listOf(
            JourneyLeg("w1", TransitMode.WALK, null, "Lopen", "", home, stop, base.plusMinutes(10), base.plusMinutes(14), accessRole = AccessRole.FIRST_MILE),
            JourneyLeg("b1", TransitMode.BUS, Operator.UOV, "Bus 341", "Utrecht CS", stop, ut, base.plusMinutes(15), base.plusMinutes(27), departurePlatform = "A"),
            JourneyLeg("w2", TransitMode.WALK, null, "Lopen", "", ut, ut, base.plusMinutes(27), base.plusMinutes(30)),
            icLeg.copy(tripId = "ic3504", lineName = "IC 3504", plannedDeparture = base.plusMinutes(37), plannedArrival = base.plusMinutes(88), departureDelayMin = 2, departurePlatform = "15", plannedDeparturePlatform = "15", crowd = CrowdLevel.BUSY),
            JourneyLeg("w3", TransitMode.WALK, null, "Lopen", "", ehv, fontys, base.plusMinutes(90), base.plusMinutes(95), accessRole = AccessRole.LAST_MILE),
        ),
        fareCents = 2140,
        fareIsEstimate = true,
    )
    val jCancelled = Journey(
        id = "j4",
        from = ut,
        to = ehv,
        legs = listOf(
            icLeg.copy(
                tripId = "ic3506",
                lineName = "SPR 6900",
                mode = TransitMode.SPRINTER,
                plannedDeparture = base.plusMinutes(40),
                plannedArrival = base.plusMinutes(104),
                departurePlatform = "14",
                plannedDeparturePlatform = "14",
                cancelled = true,
                crowd = null,
            ),
        ),
        fareCents = 1790,
        fareIsEstimate = false,
        disruptions = listOf(
            Disruption("d1", DisruptionType.DISRUPTION, "Utrecht - 's-Hertogenbosch", "Utrecht - Den Bosch", "Seinstoring", null, null),
        ),
    )
    val jWalkOnly = Journey(
        id = "j5",
        from = home,
        to = stop,
        legs = listOf(
            JourneyLeg("w_only", TransitMode.WALK, null, "Lopen", "", home, stop, base.plusMinutes(5), base.plusMinutes(18), distanceMeters = 950),
        ),
        fareCents = null,
        fareIsEstimate = false,
    )
    return listOf(jNormal, jDelayed, jMulti, jCancelled, jWalkOnly)
}

private fun previewPlannerState(): PlannerUiState {
    val ut = Station("ut", "Utrecht Centraal", "Utrecht CS")
    val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven CS")
    val ams = Station("asd", "Amsterdam Centraal", "Amsterdam CS")
    val base = LocalDateTime.of(2026, 11, 14, 9, 15)
    val journeys = previewSampleJourneys(base)
    val route = SavedRoute(id = 1L, from = ut, to = ehv, pinned = true, platformAlerts = true)
    val route2 = SavedRoute(id = 2L, from = ut, to = ams, pinned = false, platformAlerts = false)
    return PlannerUiState(
        stations = listOf(ut, ehv, ams),
        fromStation = ut,
        toStation = ehv,
        queryDateTime = base,
        today = base.toLocalDate(),
        journeys = journeys,
        savedRoutes = listOf(route, route2),
        isCurrentRouteSaved = true,
        nextCommute = NextCommuteInfo(route = route, journey = journeys.first(), departure = base.plusMinutes(7), disruptionTitle = null),
        dataSource = DataSourceStatus.LIVE_NS,
    )
}

@Composable
private fun PlannerPreviewFrame(appearanceMode: AppearanceMode) {
    CompositionLocalProvider(LocalAppStrings provides DutchStrings) {
        NanarDesignTheme(appearanceMode = appearanceMode) {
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
                        PlannerScreen(
                            state = remember { previewPlannerState() },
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

@Preview(name = "Planner — Porcelain Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PlannerScreenLightPreview() {
    PlannerPreviewFrame(AppearanceMode.LIGHT)
}

@Preview(name = "Planner — Obsidian Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PlannerScreenDarkPreview() {
    PlannerPreviewFrame(AppearanceMode.DARK_AMOLED)
}

@Composable
private fun CompactCardsShowcaseFrame(appearanceMode: AppearanceMode) {
    CompositionLocalProvider(LocalAppStrings provides DutchStrings) {
        NanarDesignTheme(appearanceMode = appearanceMode) {
            val powerState = rememberNanarPowerState(manualLowPower = false)
            CompositionLocalProvider(LocalNanarPowerState provides powerState) {
                val base = remember { LocalDateTime.of(2026, 11, 14, 9, 15) }
                val journeys = remember { previewSampleJourneys(base) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NanarDesign.colors.canvas)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    journeys.forEach { journey ->
                        JourneyOptionCard(journey = journey, onClick = {})
                    }
                }
            }
        }
    }
}

@Preview(name = "Compact Plan Cards — Porcelain Light", showBackground = true, widthDp = 412, heightDp = 640)
@Composable
fun PlannerCompactCardsLightPreview() {
    CompactCardsShowcaseFrame(AppearanceMode.LIGHT)
}

@Preview(name = "Compact Plan Cards — Obsidian Dark", showBackground = true, widthDp = 412, heightDp = 640)
@Composable
fun PlannerCompactCardsDarkPreview() {
    CompactCardsShowcaseFrame(AppearanceMode.DARK_AMOLED)
}

@Preview(name = "Compact Plan Cards — Narrow 340dp Dark", showBackground = true, widthDp = 340, heightDp = 640)
@Composable
fun PlannerCompactCardsNarrowPreview() {
    CompactCardsShowcaseFrame(AppearanceMode.DARK_AMOLED)
}
