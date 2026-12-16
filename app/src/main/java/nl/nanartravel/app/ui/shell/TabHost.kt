package nl.nanartravel.app.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.repository.RouteHistoryRetention
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.departures.DepartureDetailsLoader
import nl.nanartravel.app.ui.departures.DeparturesScreen
import nl.nanartravel.app.ui.departures.DeparturesViewModel
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidTab
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.oneUiTabFadeThrough
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.planner.PlannerScreen
import nl.nanartravel.app.ui.planner.PlannerViewModel
import nl.nanartravel.app.ui.saved.SavedScreen
import nl.nanartravel.app.ui.saved.SavedViewModel
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.settings.SettingsScreen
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
    appearanceMode: AppearanceMode,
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
                    PlannerTabSlot(plannerVm, tripControls, permissions)
                }
            }
        }
        val reducedMotion = shouldSnapMotion()
        val designStyle = NanarDesign.designStyle
        val onOpenPlanner = remember(onSelectTab) { { onSelectTab(LiquidTab.PLANNER) } }
        AnimatedContent(
            targetState = currentTab,
            transitionSpec = { oneUiTabFadeThrough(reducedMotion, designStyle) },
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
                                PlannerTabSlot(plannerVm, tripControls, permissions)
                            LiquidTab.DEPARTURES ->
                                DeparturesTabSlot(departuresVm, container, tripControls, permissions)
                            LiquidTab.SAVED -> SavedTabSlot(
                                savedVm, plannerVm, tripsVm, container, showAddRouteSheet,
                                onDismissAddRouteSheet, addButtonOrigin, requestedTrip, onTripOpened, tripControls,
                                permissions, onOpenPlanner = onOpenPlanner,
                            )
                            LiquidTab.SETTINGS ->
                                SettingsTabSlot(container, plannerVm, appearanceMode, permissions)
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
    tripControls: JourneyTripControls,
    permissions: ShellPermissionActions,
) {
    val s = currentStrings
    val plannerState by plannerVm.uiState.collectAsStateWithLifecycle()
    val onUseCurrentLocation = remember(plannerVm, permissions, s.locationUnavailable) {
        { asOrigin: Boolean ->
            plannerVm.useCurrentLocation(asOrigin) { permissions.notifyUnavailable(s.locationUnavailable) }
        }
    }
    val onReplanFromCurrentLocation = remember(plannerVm, permissions, s.locationUnavailable) {
        { destination: Station ->
            plannerVm.replanFromCurrentLocation(destination) { permissions.notifyUnavailable(s.locationUnavailable) }
        }
    }
    PlannerScreen(
        state = plannerState,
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
        onUseCurrentLocation = onUseCurrentLocation,
        onReplanFromCurrentLocation = onReplanFromCurrentLocation,
        onSearchStations = plannerVm::searchStations,
        onSetPlace = plannerVm::setPlace,
        onAddExtraPlace = plannerVm::addExtraPlace,
        onAcceptRouteRecommendation = plannerVm::acceptFrequentRouteRecommendation,
        onDismissRouteRecommendation = plannerVm::dismissFrequentRouteRecommendation,
        onClearTo = plannerVm::clearToStation,
    )
}

@Composable
private fun DeparturesTabSlot(
    departuresVm: DeparturesViewModel,
    container: AppContainer,
    tripControls: JourneyTripControls,
    permissions: ShellPermissionActions,
) {
    val s = currentStrings
    val departuresState by departuresVm.uiState.collectAsStateWithLifecycle()
    val loadDepartureDetails: DepartureDetailsLoader = remember(container) {
        { departure ->
            val number = departure.trainNumber
            val nsDetails = if (number != null) {
                withContext(Dispatchers.IO) {
                    TrainDetails.of(
                        runCatching { container.trainInfo.getJourney(number) }.getOrNull(),
                        runCatching { container.trainInfo.getComposition(number) }.getOrNull(),
                        departure.station.name,
                    )
                }
            } else {
                null
            }
            if (nsDetails != null && nsDetails.stops.isNotEmpty()) {
                nsDetails
            } else {
                val motisDetails = container.transit.departureRouteDetails(departure)
                when {
                    nsDetails != null && motisDetails != null -> nsDetails.copy(stops = motisDetails.stops)
                    nsDetails != null && nsDetails.carriages != null -> nsDetails
                    else -> motisDetails
                }
            }
        }
    }
    val onNearMe = remember(departuresVm, permissions, s.currentLocation, s.locationUnavailable) {
        { departuresVm.showNearMe(s.currentLocation) { permissions.notifyUnavailable(s.locationUnavailable) } }
    }
    DeparturesScreen(
        state = departuresState,
        onSelectStation = departuresVm::selectStation,
        onSelectModeFilter = departuresVm::setModeFilter,
        onSelectBoardMode = departuresVm::setBoardMode,
        onRefresh = departuresVm::refresh,
        onSearchStations = departuresVm::searchStations,
        loadDepartureDetails = loadDepartureDetails,
        onNearMe = onNearMe,
        loadStationFacilities = tripControls.loadStationFacilities,
    )
}

@Composable
private fun SavedTabSlot(
    savedVm: SavedViewModel,
    plannerVm: PlannerViewModel,
    tripsVm: ScheduledTripsViewModel,
    container: AppContainer,
    showAddSheet: Boolean,
    onDismissAddSheet: () -> Unit,
    addButtonOrigin: Rect?,
    requestedTrip: ScheduledTrip?,
    onTripOpened: () -> Unit,
    tripControls: JourneyTripControls,
    permissions: ShellPermissionActions,
    onOpenPlanner: () -> Unit,
) {
    val s = currentStrings
    val savedState by savedVm.uiState.collectAsStateWithLifecycle()
    val alertsHintDismissed by container.settings.alertsHintDismissed.collectAsStateWithLifecycle()
    val onTogglePlatformAlerts = remember(savedVm, permissions) {
        { route: nl.nanartravel.app.data.repository.SavedRoute, enabled: Boolean ->
            if (enabled) permissions.requestNotificationPermissionIfNeeded()
            savedVm.setPlatformAlerts(route, enabled)
        }
    }
    val onAddRoute = remember(savedVm, permissions) {
        { from: Station, to: Station, pinned: Boolean, alerts: Boolean ->
            if (alerts) permissions.requestNotificationPermissionIfNeeded()
            savedVm.addRoute(from, to, pinned, alerts)
        }
    }
    val onOpenInPlanner = remember(plannerVm, onOpenPlanner) {
        { route: nl.nanartravel.app.data.repository.SavedRoute ->
            plannerVm.selectSavedRoute(route)
            onOpenPlanner()
        }
    }
    val onOpenHistoryRoute = remember(plannerVm, onOpenPlanner) {
        { entry: nl.nanartravel.app.data.repository.RouteHistoryEntry ->
            plannerVm.planRoute(entry.from, entry.to)
            onOpenPlanner()
        }
    }
    val onReplanFrom = remember(plannerVm, onOpenPlanner) {
        { station: Station ->
            plannerVm.selectFromStation(station)
            plannerVm.resetToNow(TimeMode.DEPART)
            onOpenPlanner()
        }
    }
    val onReplanFromCurrentLocation = remember(plannerVm, permissions, onOpenPlanner, s.locationUnavailable) {
        { destination: Station ->
            permissions.requestLocationThen {
                plannerVm.replanFromCurrentLocation(destination) {
                    permissions.notifyUnavailable(s.locationUnavailable)
                }
                onOpenPlanner()
            }
        }
    }
    SavedScreen(
        state = savedState,
        showAddSheet = showAddSheet,
        onDismissAddSheet = onDismissAddSheet,
        onTogglePinned = savedVm::togglePinned,
        onTogglePlatformAlerts = onTogglePlatformAlerts,
        onDeleteRoute = savedVm::deleteRoute,
        onSwapRoute = savedVm::swapRoute,
        onAddRoute = onAddRoute,
        onOpenInPlanner = onOpenInPlanner,
        tripControls = tripControls,
        onDeleteTrip = tripsVm::delete,
        requestedTrip = requestedTrip,
        onRequestedTripShown = onTripOpened,
        onRefresh = savedVm::refresh,
        onSearchStations = savedVm::searchStations,
        addButtonOrigin = addButtonOrigin,
        onOpenHistoryRoute = onOpenHistoryRoute,
        onSaveHistoryRoute = savedVm::saveHistoryEntryToMyRoutes,
        onDeleteHistoryEntry = savedVm::deleteHistoryEntry,
        onClearHistory = savedVm::clearHistory,
        onSetHistoryRetention = savedVm::setHistoryRetention,
        onAcceptRouteRecommendation = savedVm::acceptFrequentRouteRecommendation,
        onDismissRouteRecommendation = savedVm::dismissFrequentRouteRecommendation,
        alertsHintDismissed = alertsHintDismissed,
        onDismissAlertsHint = container.settings::dismissAlertsHint,
        onReplanFrom = onReplanFrom,
        onReplanFromCurrentLocation = onReplanFromCurrentLocation,
    )
}

@Immutable
private data class SettingsStationPickerState(
    val stations: List<Station> = emptyList(),
    val searchResults: List<Station> = emptyList(),
    val isSearching: Boolean = false,
    val currentLocation: Station? = null,
)

@Composable
private fun SettingsTabSlot(
    container: AppContainer,
    plannerVm: PlannerViewModel,
    appearanceMode: AppearanceMode,
    permissions: ShellPermissionActions,
) {
    val s = currentStrings
    val pickerStateFlow = remember(plannerVm) {
        plannerVm.uiState.map {
            SettingsStationPickerState(
                stations = it.stations,
                searchResults = it.stationSearchResults,
                isSearching = it.isSearchingStations,
                currentLocation = it.currentLocationStation,
            )
        }.distinctUntilChanged()
    }
    val pickerState by pickerStateFlow.collectAsStateWithLifecycle(initialValue = SettingsStationPickerState())
    val language by container.settings.language.collectAsStateWithLifecycle()
    val glassThemeStyle by container.settings.glassThemeStyle.collectAsStateWithLifecycle()
    val uiDesignStyle by container.settings.uiDesignStyle.collectAsStateWithLifecycle()
    val platformAlerts by container.settings.platformChangeAlertsEnabled.collectAsStateWithLifecycle()
    val departureReminders by container.settings.departureRemindersEnabled.collectAsStateWithLifecycle()
    val disruptionWarnings by container.settings.disruptionWarningsEnabled.collectAsStateWithLifecycle()
    val alightingReminders by container.settings.alightingRemindersEnabled.collectAsStateWithLifecycle()
    val walkingSpeed by container.settings.defaultWalkingSpeed.collectAsStateWithLifecycle()
    val lowPowerCommute by container.settings.lowPowerCommuteMode.collectAsStateWithLifecycle()
    val glassIntensityName by container.settings.glassIntensity.collectAsStateWithLifecycle()
    val glassIntensity = GlassIntensity.entries.firstOrNull { it.name == glassIntensityName } ?: GlassIntensity.BALANCED
    val startAtLocation by container.settings.startAtCurrentLocation.collectAsStateWithLifecycle()
    val homePlace by container.savedPlaces.home.collectAsStateWithLifecycle()
    val workPlace by container.savedPlaces.work.collectAsStateWithLifecycle()
    val extraPlaces by container.savedPlaces.extraPlaces.collectAsStateWithLifecycle()
    val placeLabels by container.savedPlaces.placeLabels.collectAsStateWithLifecycle()
    val routeHistoryState by container.routeHistory.state.collectAsStateWithLifecycle()
    val onSetAlighting = remember(container) {
        { enabled: Boolean ->
            container.settings.setAlightingRemindersEnabled(enabled)
            container.activeTrip.onAlightingPreferenceChanged(enabled)
        }
    }
    val onClearHome = remember(container) { { container.savedPlaces.setHome(null) } }
    val onClearWork = remember(container) { { container.savedPlaces.setWork(null) } }
    val onUseGpsForPlace = remember(plannerVm, permissions, s.locationUnavailable) {
        { slot: nl.nanartravel.app.ui.planner.PlaceSlot, customName: String? ->
            plannerVm.useCurrentLocationForPlace(slot, customName) { permissions.notifyUnavailable(s.locationUnavailable) }
        }
    }
    val onUseGpsForExtra = remember(plannerVm, permissions, s.locationUnavailable) {
        { editIndex: Int?, customName: String? ->
            plannerVm.useCurrentLocationForExtraPlace(editIndex, customName) { permissions.notifyUnavailable(s.locationUnavailable) }
        }
    }
    val onSetGlassIntensity = remember(container) { { intensity: GlassIntensity -> container.settings.setGlassIntensity(intensity.name) } }
    val onSetHistoryRetention = remember(container) { { retention: RouteHistoryRetention -> container.routeHistory.setRetention(retention) } }

    SettingsScreen(
        language = language,
        onSelectLanguage = container.settings::setLanguage,
        appearanceMode = appearanceMode,
        onSelectAppearance = container.settings::setAppearanceMode,
        glassThemeStyle = glassThemeStyle,
        onSelectGlassThemeStyle = container.settings::setGlassThemeStyle,
        uiDesignStyle = uiDesignStyle,
        onSelectUiDesignStyle = container.settings::setUiDesignStyle,
        platformAlertsEnabled = platformAlerts,
        onSetPlatformAlerts = container.settings::setPlatformChangeAlertsEnabled,
        departureRemindersEnabled = departureReminders,
        onSetDepartureReminders = container.settings::setDepartureRemindersEnabled,
        disruptionWarningsEnabled = disruptionWarnings,
        onSetDisruptionWarnings = container.settings::setDisruptionWarningsEnabled,
        alightingRemindersEnabled = alightingReminders,
        onSetAlightingReminders = onSetAlighting,
        defaultWalkingSpeed = walkingSpeed,
        onSetWalkingSpeed = container.settings::setDefaultWalkingSpeed,
        homePlace = homePlace,
        workPlace = workPlace,
        extraPlaces = extraPlaces,
        placeLabels = placeLabels,
        onClearHome = onClearHome,
        onClearWork = onClearWork,
        onAddExtraPlace = plannerVm::addExtraPlace,
        onUpdateExtraPlace = plannerVm::updateExtraPlace,
        onRenamePlace = plannerVm::renamePlace,
        onRemoveExtraPlace = plannerVm::removeExtraPlace,
        stations = pickerState.stations,
        searchResults = pickerState.searchResults,
        isSearchingStations = pickerState.isSearching,
        onSearchStations = plannerVm::searchStations,
        currentLocationStation = pickerState.currentLocation,
        onSetPlace = plannerVm::setPlace,
        onUseCurrentLocationForPlace = onUseGpsForPlace,
        onUseCurrentLocationForExtraPlace = onUseGpsForExtra,
        lowPowerCommuteMode = lowPowerCommute,
        onSetLowPowerCommuteMode = container.settings::setLowPowerCommuteMode,
        glassIntensity = glassIntensity,
        onSetGlassIntensity = onSetGlassIntensity,
        startAtCurrentLocation = startAtLocation,
        onSetStartAtCurrentLocation = container.settings::setStartAtCurrentLocation,
        routeHistoryRetention = routeHistoryState.retention,
        routeHistoryCount = routeHistoryState.count,
        onSetRouteHistoryRetention = onSetHistoryRetention,
        onClearRouteHistory = container.routeHistory::clearAll,
    )
}
