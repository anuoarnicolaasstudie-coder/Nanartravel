package nl.nanartravel.app.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.alerts.ActiveTripNavigation
import nl.nanartravel.app.alerts.PlatformAlert
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.withAccessLegs
import nl.nanartravel.app.ui.StartAtCurrentLocationEffect
import nl.nanartravel.app.ui.departures.DeparturesViewModel
import nl.nanartravel.app.ui.journey.JourneyDetailSheet
import nl.nanartravel.app.ui.design.LivingCanvas
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.design.rememberNanarPowerState
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.ui.kit.LiquidBanner
import nl.nanartravel.app.ui.kit.LiquidNavBar
import nl.nanartravel.app.ui.kit.LiquidSheetHost
import nl.nanartravel.app.ui.kit.LiquidSheetScene
import nl.nanartravel.app.ui.kit.LiquidSnackbar
import nl.nanartravel.app.ui.kit.LiquidSnackbarState
import nl.nanartravel.app.ui.kit.LiquidTab
import nl.nanartravel.app.ui.kit.LocalDockHeightSink
import nl.nanartravel.app.ui.kit.LocalLiquidSnackbar
import nl.nanartravel.app.ui.kit.liquidNavBarClearance
import nl.nanartravel.app.ui.kit.rememberLiquidSnackbarState
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.liquid.LiquidLight
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.LocalGlassIntensity
import nl.nanartravel.app.ui.liquid.LocalLiquidLight
import nl.nanartravel.app.ui.liquid.rememberLiquidState
import nl.nanartravel.app.ui.design.nanarScreenCanvas
import nl.nanartravel.app.ui.motion.LocalAmbientClock
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.rememberAmbientClock
import nl.nanartravel.app.ui.motion.rememberEnvelopeHaptics
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.planner.PlannerViewModel
import nl.nanartravel.app.ui.saved.SavedViewModel
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.ui.trips.ScheduledTripsViewModel
import nl.nanartravel.app.ui.updates.UpdateSummaryLogic
import nl.nanartravel.app.ui.updates.UpdateSummarySheet

private class AddButtonOriginRef {
    var rect: Rect? = null
}

@Composable
fun AppShell(
    container: AppContainer,
    appearanceMode: AppearanceMode,
    openTripId: Long? = null,
    onTripOpened: () -> Unit = {},
    openActiveTrip: Boolean = false,
    onActiveTripOpened: () -> Unit = {},
    openTab: AppTab? = null,
    onTabOpened: () -> Unit = {},
    openRouteId: Long? = null,
    onRouteOpened: () -> Unit = {},
    openPlan: Pair<Station, Station>? = null,
    onPlanOpened: () -> Unit = {},
    openBoardStation: Station? = null,
    onBoardStationOpened: () -> Unit = {},
) {
    val glassThemeStyle by container.settings.glassThemeStyle.collectAsStateWithLifecycle()
    val uiDesignStyle by container.settings.uiDesignStyle.collectAsStateWithLifecycle()
    NanarDesignTheme(
        appearanceMode = appearanceMode,
        glassThemeStyle = glassThemeStyle,
        designStyle = uiDesignStyle,
    ) {
        val lowPowerCommute by container.settings.lowPowerCommuteMode.collectAsStateWithLifecycle()
        val glassIntensityName by container.settings.glassIntensity.collectAsStateWithLifecycle()
        val glassIntensity = GlassIntensity.entries.firstOrNull { it.name == glassIntensityName }
            ?: GlassIntensity.BALANCED
        val powerState = rememberNanarPowerState(manualLowPower = lowPowerCommute)
        val ambientClock = rememberAmbientClock(lowPower = powerState.isLowPowerEffective)
        val liquidLight = remember { LiquidLight() }
        val dockHeightPx = remember { mutableIntStateOf(0) }
        val snackbarState = rememberLiquidSnackbarState()
        val envelopeHaptics = rememberEnvelopeHaptics()

        CompositionLocalProvider(
            LocalNanarPowerState provides powerState,
            LocalAmbientClock provides ambientClock,
            LocalLiquidLight provides liquidLight,
            LocalGlassIntensity provides glassIntensity,
            LocalDockHeightSink provides dockHeightPx,
            LocalLiquidSnackbar provides snackbarState,
            LocalEnvelopeHaptics provides envelopeHaptics,
        ) {
            AppShellContent(
                container = container,
                appearanceMode = appearanceMode,
                dockHeightPx = dockHeightPx,
                openTripId = openTripId,
                onTripOpened = onTripOpened,
                openActiveTrip = openActiveTrip,
                onActiveTripOpened = onActiveTripOpened,
                openTab = openTab,
                onTabOpened = onTabOpened,
                openRouteId = openRouteId,
                onRouteOpened = onRouteOpened,
                openPlan = openPlan,
                onPlanOpened = onPlanOpened,
                openBoardStation = openBoardStation,
                onBoardStationOpened = onBoardStationOpened,
            )
        }
    }
}

@Composable
private fun AppShellContent(
    container: AppContainer,
    appearanceMode: AppearanceMode,
    dockHeightPx: MutableIntState,
    openTripId: Long?,
    onTripOpened: () -> Unit,
    openActiveTrip: Boolean,
    onActiveTripOpened: () -> Unit,
    openTab: AppTab?,
    onTabOpened: () -> Unit,
    openRouteId: Long?,
    onRouteOpened: () -> Unit,
    openPlan: Pair<Station, Station>?,
    onPlanOpened: () -> Unit,
    openBoardStation: Station?,
    onBoardStationOpened: () -> Unit,
) {
    val plannerVm: PlannerViewModel = viewModel(
        factory = PlannerViewModel.Factory(
            transit = container.transit,
            savedRepo = container.savedRoutes,
            locationTracker = container.locationTracker,
            settings = container.settings,
            places = container.savedPlaces,
            routeHistory = container.routeHistory,
        ),
    )
    val departuresVm: DeparturesViewModel = viewModel(
        factory = DeparturesViewModel.Factory(
            transit = container.transit,
            settings = container.settings,
            locationTracker = container.locationTracker,
        ),
    )
    val savedVm: SavedViewModel = viewModel(
        factory = SavedViewModel.Factory(
            transit = container.transit,
            savedRepo = container.savedRoutes,
            routeHistory = container.routeHistory,
            places = container.savedPlaces,
        ),
    )
    val tripsVm: ScheduledTripsViewModel = viewModel(
        factory = ScheduledTripsViewModel.Factory(container.scheduledTrips, container.notifier) {
            stringsFor(container.settings.language.value)
        },
    )

    var currentTab by rememberSaveable { mutableStateOf(LiquidTab.PLANNER) }
    var showAddRouteSheet by rememberSaveable { mutableStateOf(false) }
    var showActiveTripSheet by rememberSaveable { mutableStateOf(false) }
    val addButtonOriginRef = remember { AddButtonOriginRef() }

    val scheduledTrips by tripsVm.trips.collectAsStateWithLifecycle()
    val activeTrip by container.activeTrip.active.collectAsStateWithLifecycle()
    val savedAlertCountFlow = remember(container.savedRoutes) {
        container.savedRoutes.routes.map { routes -> routes.count { it.platformAlerts } }.distinctUntilChanged()
    }
    val savedAlertCount by savedAlertCountFlow.collectAsStateWithLifecycle(initialValue = 0)
    val activeAlert by container.alertWatcher.activeAlert.collectAsStateWithLifecycle()

    val permissions = rememberShellPermissionActions(container, tripsVm)
    val tripControls = rememberJourneyTripControls(container, tripsVm, scheduledTrips, activeTrip, permissions)

    val hasDeepLink = ActiveTripNavigation.arrivedWithIntentTarget(
        openTripId = openTripId,
        openActiveTrip = openActiveTrip,
        openRouteId = openRouteId,
        hasOpenPlan = openPlan != null,
        isNonPlannerTab = (openTab != null && openTab != AppTab.PLANNER) || openBoardStation != null,
    )
    StartAtCurrentLocationEffect(
        container = container,
        plannerVm = plannerVm,
        arrivedWithDestination = hasDeepLink,
        departuresVm = departuresVm,
    )
    val initialLastSeenVersion = remember { container.settings.lastSeenUpdateVersionCode }
    var showUpdateSummary by rememberSaveable {
        mutableStateOf(UpdateSummaryLogic.shouldAutoShow(initialLastSeenVersion, BuildConfig.VERSION_CODE, hasDeepLink))
    }

    LaunchedEffect(openActiveTrip) {
        val resolution = ActiveTripNavigation.resolve(openActiveTrip, container.activeTrip.active.value)
        if (resolution.dismissPlannerSheet) plannerVm.dismissJourneyDetails()
        if (resolution.openSheet) showActiveTripSheet = true
        if (resolution.consumeRequest) onActiveTripOpened()
    }
    LaunchedEffect(activeTrip) {
        if (activeTrip == null) showActiveTripSheet = false
    }

    LaunchedEffect(openTab) {
        val tab = openTab ?: return@LaunchedEffect
        currentTab = tab.toLiquidTab()
        onTabOpened()
    }
    LaunchedEffect(openRouteId) {
        val id = openRouteId ?: return@LaunchedEffect
        container.savedRoutes.routes.first().firstOrNull { it.id == id }?.let { route ->
            plannerVm.selectSavedRoute(route)
            currentTab = LiquidTab.PLANNER
        }
        onRouteOpened()
    }
    LaunchedEffect(openPlan) {
        val (from, to) = openPlan ?: return@LaunchedEffect
        plannerVm.planRoute(from, to)
        currentTab = LiquidTab.PLANNER
        onPlanOpened()
    }
    LaunchedEffect(openBoardStation) {
        val station = openBoardStation ?: return@LaunchedEffect
        departuresVm.selectStation(station)
        currentTab = LiquidTab.DEPARTURES
        onBoardStationOpened()
    }
    LaunchedEffect(openTripId) {
        if (openTripId != null) currentTab = LiquidTab.SAVED
    }

    val requestedTrip = openTripId?.let { id -> scheduledTrips.firstOrNull { it.id == id } }
    val plannerLiquid = rememberLiquidState()
    val departuresLiquid = rememberLiquidState()
    val savedLiquid = rememberLiquidState()
    val settingsLiquid = rememberLiquidState()
    val tabLiquidStates = remember(plannerLiquid, departuresLiquid, savedLiquid, settingsLiquid) {
        mapOf(
            LiquidTab.PLANNER to plannerLiquid,
            LiquidTab.DEPARTURES to departuresLiquid,
            LiquidTab.SAVED to savedLiquid,
            LiquidTab.SETTINGS to settingsLiquid,
        )
    }
    val activeTabLiquid = tabLiquidStates[currentTab]
    val shellBack = rememberShellBack(currentTab) { currentTab = LiquidTab.PLANNER }
    val snackbarState = LocalLiquidSnackbar.current ?: rememberLiquidSnackbarState()
    val sheetHost = remember { LiquidSheetHost() }
    val onDismissAddRoute = remember { { showAddRouteSheet = false } }
    val onSelectTab = remember { { tab: LiquidTab -> currentTab = tab } }
    val onOpenAddRoute = remember(sheetHost) {
        {
            if (!sheetHost.reopenOrigin("saved_add_route")) {
                showAddRouteSheet = true
            }
        }
    }
    val onAddBounds = remember(addButtonOriginRef) { { rect: Rect -> addButtonOriginRef.rect = rect } }

    LiquidSheetScene(host = sheetHost, activeTabLiquid = activeTabLiquid) {
        Box(modifier = Modifier.fillMaxSize().nanarScreenCanvas()) {
                ShellTabHost(
                    currentTab = currentTab,
                    tabLiquidStates = tabLiquidStates,
                    shellBack = shellBack,
                    container = container,
                    appearanceMode = appearanceMode,
                    plannerVm = plannerVm,
                    departuresVm = departuresVm,
                    savedVm = savedVm,
                    tripsVm = tripsVm,
                    tripControls = tripControls,
                    permissions = permissions,
                    showAddRouteSheet = showAddRouteSheet,
                    onDismissAddRouteSheet = onDismissAddRoute,
                    addButtonOrigin = if (showAddRouteSheet) addButtonOriginRef.rect else null,
                    requestedTrip = requestedTrip,
                    onTripOpened = onTripOpened,
                    onSelectTab = onSelectTab,
                )

                BottomChromeLayer(
                    currentTab = currentTab,
                    tabLiquidStates = tabLiquidStates,
                    dockHeightPx = dockHeightPx,
                    activeAlert = activeAlert,
                    onDismissAlert = container.alertWatcher::dismiss,
                    snackbarState = snackbarState,
                    savedAlertCount = savedAlertCount,
                    onSelectTab = onSelectTab,
                    onAddRoute = onOpenAddRoute,
                    onAddBoundsChanged = onAddBounds,
                )

                ActiveTripNavigation.sheetJourney(showActiveTripSheet, activeTrip)?.let { runningJourney ->
                    JourneyDetailSheet(
                        journey = remember(runningJourney) { runningJourney.withAccessLegs() },
                        onDismiss = { showActiveTripSheet = false },
                        tripControls = tripControls,
                        onReplanFrom = { station ->
                            plannerVm.selectFromStation(station)
                            plannerVm.resetToNow(TimeMode.DEPART)
                            currentTab = LiquidTab.PLANNER
                            showActiveTripSheet = false
                        },
                        journeyOptions = plannerVm.uiState.value.options,
                        onReplanFromCurrentLocation = { destination ->
                            permissions.requestLocationThen {
                                plannerVm.replanFromCurrentLocation(destination) {
                                    permissions.notifyUnavailable(stringsFor(container.settings.language.value).locationUnavailable)
                                }
                                currentTab = LiquidTab.PLANNER
                                showActiveTripSheet = false
                            }
                        },
                    )
                }

                if (showUpdateSummary && !showActiveTripSheet) {
                    UpdateSummarySheet(
                        lastSeenVersionCode = initialLastSeenVersion,
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        onDismiss = {
                            container.settings.markUpdateVersionSeen(BuildConfig.VERSION_CODE)
                            showUpdateSummary = false
                        },
                    )
                }
        }
    }
}

@Composable
private fun BoxScope.BottomChromeLayer(
    currentTab: LiquidTab,
    tabLiquidStates: Map<LiquidTab, LiquidState>,
    dockHeightPx: MutableIntState,
    activeAlert: PlatformAlert?,
    onDismissAlert: () -> Unit,
    snackbarState: LiquidSnackbarState,
    savedAlertCount: Int,
    onSelectTab: (LiquidTab) -> Unit,
    onAddRoute: () -> Unit,
    onAddBoundsChanged: (Rect) -> Unit,
) {
    val activeTabLiquid = tabLiquidStates[currentTab]
    var previousTab by remember { mutableStateOf(currentTab) }
    var activeTargetTab by remember { mutableStateOf(currentTab) }
    val tabBlend = remember { Animatable(1f) }
    val reducedMotion = shouldSnapMotion()
    val designStyle = NanarDesign.designStyle
    LaunchedEffect(currentTab, reducedMotion) {
        if (currentTab != previousTab) {
            if (activeTargetTab != previousTab && tabBlend.value > 0.5f) {
                previousTab = activeTargetTab
            }
            tabBlend.snapTo(0f)
            activeTargetTab = currentTab
            tabBlend.animateTo(1f, NanarSprings.calm(designStyle, reducedMotion))
            previousTab = currentTab
        } else {
            activeTargetTab = currentTab
            tabBlend.snapTo(1f)
        }
    }
    val blendValue = if (activeTargetTab != currentTab) 0f else tabBlend.value
    val blendState = tabLiquidStates[previousTab]?.takeIf { previousTab != currentTab && blendValue < 0.999f }

    BottomOverlayHost(
        currentTab = currentTab,
        dockHeightPx = dockHeightPx,
        overlayVisible = activeAlert != null || snackbarState.current != null,
    ) {
        LiquidBanner(
            alert = activeAlert,
            onDismiss = onDismissAlert,
            liquidState = activeTabLiquid,
            blendState = blendState,
            blend = blendValue,
        )
        LiquidSnackbar(
            state = snackbarState,
            liquidState = activeTabLiquid,
            blendState = blendState,
            blend = blendValue,
        )
    }

    LiquidNavBar(
        currentTab = currentTab,
        savedAlertCount = savedAlertCount,
        onSelectTab = onSelectTab,
        liquidState = activeTabLiquid,
        showAddRoute = currentTab == LiquidTab.SAVED,
        onAddRoute = onAddRoute,
        onAddBoundsChanged = onAddBoundsChanged,
        blendState = blendState,
        blend = blendValue,
        modifier = Modifier.align(Alignment.BottomCenter),
    )
}

@Composable
private fun BoxScope.BottomOverlayHost(
    currentTab: LiquidTab,
    dockHeightPx: MutableIntState,
    overlayVisible: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val baseClearance = liquidNavBarClearance()
    val hasDock = currentTab == LiquidTab.PLANNER || currentTab == LiquidTab.DEPARTURES
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val dockLiftPx = remember { Animatable(0f) }
    val reducedMotion = shouldSnapMotion()
    val designStyle = NanarDesign.designStyle
    var trackDock by remember { mutableStateOf(overlayVisible) }
    LaunchedEffect(overlayVisible) {
        if (overlayVisible) {
            trackDock = true
        } else {
            kotlinx.coroutines.delay(450L)
            trackDock = false
        }
    }
    LaunchedEffect(trackDock, hasDock, gapPx, reducedMotion) {
        if (!trackDock) return@LaunchedEffect
        val initial = (if (hasDock) dockHeightPx.intValue + gapPx else 0).toFloat()
        dockLiftPx.snapTo(initial)
        snapshotFlow { if (hasDock) dockHeightPx.intValue + gapPx else 0 }
            .distinctUntilChanged()
            .collectLatest { target -> dockLiftPx.animateTo(target.toFloat(), NanarSprings.calm(designStyle, reducedMotion)) }
    }
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = baseClearance)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (placeable.height == 0) {
                    layout(placeable.width, 0) {}
                } else {
                    val lift = dockLiftPx.value.roundToInt().coerceAtLeast(0)
                    layout(placeable.width, placeable.height + lift) { placeable.placeRelative(0, 0) }
                }
            },
        content = content,
    )
}
