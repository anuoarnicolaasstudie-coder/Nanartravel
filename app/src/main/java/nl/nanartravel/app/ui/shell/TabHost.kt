package nl.nanartravel.app.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.departures.DeparturesScreen
import nl.nanartravel.app.ui.departures.DeparturesViewModel
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidTab
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.oneUiTabFadeThrough
import nl.nanartravel.app.ui.planner.PlannerScreen
import nl.nanartravel.app.ui.planner.PlannerViewModel
import nl.nanartravel.app.ui.saved.SavedScreen
import nl.nanartravel.app.ui.saved.SavedViewModel
import nl.nanartravel.app.ui.settings.SettingsScreen
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.ui.trips.ScheduledTripsViewModel

internal fun AppTab.toLiquidTab(): LiquidTab = LiquidTab.entries[ordinal]
internal fun LiquidTab.toAppTab(): AppTab = AppTab.entries[ordinal]

@Composable
internal fun ShellTabHost(
    currentTab: LiquidTab,
    tabLiquidStates: Map<LiquidTab, LiquidState>,
    shellBack: ShellBackState,
    container: AppContainer,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    plannerVm: PlannerViewModel,
    departuresVm: DeparturesViewModel,
    savedVm: SavedViewModel,
    tripsVm: ScheduledTripsViewModel,
    tripControls: JourneyTripControls,
    permissions: ShellPermissionActions,
    showAddRouteSheet: Boolean,
    onDismissAddRouteSheet: () -> Unit,
    addButtonOrigin: Rect? = null,
    requestedTrip: ScheduledTrip?,
    onTripOpened: () -> Unit,
    onSelectTab: (LiquidTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabStates = rememberSaveableStateHolder()
    Box(modifier = modifier.fillMaxSize()) {
        if (shellBack.active && currentTab != LiquidTab.PLANNER) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = shellBack.progress
                        val s = 0.92f + 0.08f * p
                        scaleX = s
                        scaleY = s
                        alpha = 0.35f + 0.65f * p
                    },
            ) {
                tabStates.SaveableStateProvider("peek_planner") {
                    PlannerTabSlot(plannerVm, themeMode, onCycleTheme, tripControls, permissions)
                }
            }
        }
        AnimatedContent(
            targetState = currentTab,
            transitionSpec = { oneUiTabFadeThrough() },
            label = "activeTab",
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (shellBack.active) {
                        translationX = size.width * shellBack.progress
                        alpha = 1f - 0.12f * shellBack.progress
                    }
                },
        ) { tab ->
            val tabLiquid = tabLiquidStates[tab]
            CompositionLocalProvider(LocalTabLiquid provides tabLiquid) {
                tabStates.SaveableStateProvider(tab) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (tab) {
                            LiquidTab.PLANNER ->
                                PlannerTabSlot(plannerVm, themeMode, onCycleTheme, tripControls, permissions)
                            LiquidTab.DEPARTURES ->
                                DeparturesTabSlot(departuresVm, container, themeMode, onCycleTheme, tripControls, permissions)
                            LiquidTab.SAVED -> SavedTabSlot(
                                savedVm, plannerVm, tripsVm, themeMode, onCycleTheme, showAddRouteSheet,
                                onDismissAddRouteSheet, addButtonOrigin, requestedTrip, onTripOpened, tripControls,
                                permissions, onOpenPlanner = { onSelectTab(LiquidTab.PLANNER) },
                            )
                            LiquidTab.SETTINGS ->
                                SettingsTabSlot(container, plannerVm, themeMode, onCycleTheme, permissions)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlannerTabSlot(
    plannerVm: PlannerViewModel,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    tripControls: JourneyTripControls,
    permissions: ShellPermissionActions,
) {
    val s = currentStrings
    val plannerState by plannerVm.uiState.collectAsStateWithLifecycle()
    PlannerScreen(
        state = plannerState,
        themeMode = themeMode,
        onCycleTheme = onCycleTheme,
        onSwapStations = plannerVm::swapStations,
        onSelectFrom = plannerVm::selectFromStation,
        onSelectTo = plannerVm::selectToStation,
        onSelectSavedRoute = plannerVm::selectSavedRoute,
        onSetQueryMoment = plannerVm::setQueryMoment,
        onStepTimeMinutes = plannerVm::stepTimeMinutes,
        onResetTimeNow = plannerVm::resetToNow,
        onApplyOptions = plannerVm::setOptions,
        onLoadEarlier = plannerVm::loadEarlier,
        onLoadLater = plannerVm::loadLater,
        onToggleSaveCurrentRoute = plannerVm::toggleSaveCurrentRoute,
        onSelectJourney = plannerVm::openJourneyDetails,
        onDismissJourney = plannerVm::dismissJourneyDetails,
        tripControls = tripControls,
        onRefresh = plannerVm::refresh,
        onUseCurrentLocation = { asOrigin ->
            plannerVm.useCurrentLocation(asOrigin) { permissions.notifyUnavailable(s.locationUnavailable) }
        },
        onSearchStations = plannerVm::searchStations,
        onSetPlace = plannerVm::setPlace,
        onAddExtraPlace = plannerVm::addExtraPlace,
    )
}

@Composable
private fun DeparturesTabSlot(
    departuresVm: DeparturesViewModel,
    container: AppContainer,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    tripControls: JourneyTripControls,
    permissions: ShellPermissionActions,
) {
    val s = currentStrings
    val departuresState by departuresVm.uiState.collectAsStateWithLifecycle()
    DeparturesScreen(
        state = departuresState,
        themeMode = themeMode,
        onCycleTheme = onCycleTheme,
        onSelectStation = departuresVm::selectStation,
        onSelectModeFilter = departuresVm::setModeFilter,
        onSelectBoardMode = departuresVm::setBoardMode,
        onRefresh = departuresVm::refresh,
        onSearchStations = departuresVm::searchStations,
        loadTrainDetails = { departure ->
            val number = departure.trainNumber
            if (number == null) {
                null
            } else {
                withContext(Dispatchers.IO) {
                    TrainDetails.of(
                        runCatching { container.trainInfo.getJourney(number) }.getOrNull(),
                        runCatching { container.trainInfo.getComposition(number) }.getOrNull(),
                        departure.station.name,
                    )
                }
            }
        },
        onNearMe = {
            departuresVm.showNearMe(s.currentLocation) { permissions.notifyUnavailable(s.locationUnavailable) }
        },
        loadStationFacilities = tripControls.loadStationFacilities,
    )
}

@Composable
private fun SavedTabSlot(
    savedVm: SavedViewModel,
    plannerVm: PlannerViewModel,
    tripsVm: ScheduledTripsViewModel,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    showAddSheet: Boolean,
    onDismissAddSheet: () -> Unit,
    addButtonOrigin: Rect?,
    requestedTrip: ScheduledTrip?,
    onTripOpened: () -> Unit,
    tripControls: JourneyTripControls,
    permissions: ShellPermissionActions,
    onOpenPlanner: () -> Unit,
) {
    val savedState by savedVm.uiState.collectAsStateWithLifecycle()
    SavedScreen(
        state = savedState,
        themeMode = themeMode,
        onCycleTheme = onCycleTheme,
        showAddSheet = showAddSheet,
        onDismissAddSheet = onDismissAddSheet,
        onTogglePinned = savedVm::togglePinned,
        onTogglePlatformAlerts = { route, enabled ->
            if (enabled) permissions.requestNotificationPermissionIfNeeded()
            savedVm.setPlatformAlerts(route, enabled)
        },
        onDeleteRoute = savedVm::deleteRoute,
        onSwapRoute = savedVm::swapRoute,
        onAddRoute = { from, to, pinned, alerts ->
            if (alerts) permissions.requestNotificationPermissionIfNeeded()
            savedVm.addRoute(from, to, pinned, alerts)
        },
        onOpenInPlanner = { route ->
            plannerVm.selectSavedRoute(route)
            onOpenPlanner()
        },
        tripControls = tripControls,
        onDeleteTrip = tripsVm::delete,
        requestedTrip = requestedTrip,
        onRequestedTripShown = onTripOpened,
        onRefresh = savedVm::refresh,
        onSearchStations = savedVm::searchStations,
        addButtonOrigin = addButtonOrigin,
    )
}

@Composable
private fun SettingsTabSlot(
    container: AppContainer,
    plannerVm: PlannerViewModel,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    permissions: ShellPermissionActions,
) {
    val s = currentStrings
    val plannerState by plannerVm.uiState.collectAsStateWithLifecycle()
    val language by container.settings.language.collectAsStateWithLifecycle()
    val glassThemeStyle by container.settings.glassThemeStyle.collectAsStateWithLifecycle()
    val platformAlerts by container.settings.platformChangeAlertsEnabled.collectAsStateWithLifecycle()
    val departureReminders by container.settings.departureRemindersEnabled.collectAsStateWithLifecycle()
    val disruptionWarnings by container.settings.disruptionWarningsEnabled.collectAsStateWithLifecycle()
    val walkingSpeed by container.settings.defaultWalkingSpeed.collectAsStateWithLifecycle()
    val lowPowerCommute by container.settings.lowPowerCommuteMode.collectAsStateWithLifecycle()
    val glassIntensityName by container.settings.glassIntensity.collectAsStateWithLifecycle()
    val glassIntensity = GlassIntensity.entries.firstOrNull { it.name == glassIntensityName } ?: GlassIntensity.BALANCED
    val startAtLocation by container.settings.startAtCurrentLocation.collectAsStateWithLifecycle()
    val homePlace by container.savedPlaces.home.collectAsStateWithLifecycle()
    val workPlace by container.savedPlaces.work.collectAsStateWithLifecycle()
    val extraPlaces by container.savedPlaces.extraPlaces.collectAsStateWithLifecycle()

    SettingsScreen(
        language = language,
        onSelectLanguage = container.settings::setLanguage,
        themeMode = themeMode,
        onSelectTheme = container.settings::setThemeMode,
        onCycleTheme = onCycleTheme,
        glassThemeStyle = glassThemeStyle,
        onSelectGlassThemeStyle = container.settings::setGlassThemeStyleAsync,
        platformAlertsEnabled = platformAlerts,
        onSetPlatformAlerts = container.settings::setPlatformChangeAlertsEnabled,
        departureRemindersEnabled = departureReminders,
        onSetDepartureReminders = container.settings::setDepartureRemindersEnabled,
        disruptionWarningsEnabled = disruptionWarnings,
        onSetDisruptionWarnings = container.settings::setDisruptionWarningsEnabled,
        defaultWalkingSpeed = walkingSpeed,
        onSetWalkingSpeed = container.settings::setDefaultWalkingSpeed,
        homePlace = homePlace,
        workPlace = workPlace,
        extraPlaces = extraPlaces,
        onClearHome = { container.savedPlaces.setHome(null) },
        onClearWork = { container.savedPlaces.setWork(null) },
        onAddExtraPlace = plannerVm::addExtraPlace,
        onUpdateExtraPlace = plannerVm::updateExtraPlace,
        onRemoveExtraPlace = plannerVm::removeExtraPlace,
        stations = plannerState.stations,
        searchResults = plannerState.stationSearchResults,
        isSearchingStations = plannerState.isSearchingStations,
        onSearchStations = plannerVm::searchStations,
        currentLocationStation = plannerState.currentLocationStation,
        onSetPlace = plannerVm::setPlace,
        onUseCurrentLocationForPlace = { slot ->
            plannerVm.useCurrentLocationForPlace(slot) { permissions.notifyUnavailable(s.locationUnavailable) }
        },
        onUseCurrentLocationForExtraPlace = { editIndex ->
            plannerVm.useCurrentLocationForExtraPlace(editIndex) { permissions.notifyUnavailable(s.locationUnavailable) }
        },
        lowPowerCommuteMode = lowPowerCommute,
        onSetLowPowerCommuteMode = container.settings::setLowPowerCommuteMode,
        glassIntensity = glassIntensity,
        onSetGlassIntensity = { container.settings.setGlassIntensity(it.name) },
        startAtCurrentLocation = startAtLocation,
        onSetStartAtCurrentLocation = container.settings::setStartAtCurrentLocation,
    )
}
