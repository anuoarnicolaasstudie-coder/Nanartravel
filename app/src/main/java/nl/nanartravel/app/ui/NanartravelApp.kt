package nl.nanartravel.app.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.components.LocalDockHeightSink
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import nl.nanartravel.app.data.model.TrainDetails
import kotlinx.coroutines.flow.map
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.ui.components.LocalNanarPowerState
import nl.nanartravel.app.ui.components.rememberNanarPowerState
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.components.AppTab
import nl.nanartravel.app.ui.components.FloatingBarEdgeFade
import nl.nanartravel.app.ui.components.OneUiFloatingBar
import nl.nanartravel.app.ui.components.PlatformAlertBanner
import nl.nanartravel.app.ui.glass.backdropSource
import nl.nanartravel.app.ui.glass.rememberBackdropState
import nl.nanartravel.app.ui.departures.DeparturesScreen
import nl.nanartravel.app.ui.departures.DeparturesViewModel
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.ui.map.VehicleFix
import nl.nanartravel.app.ui.planner.PlannerScreen
import nl.nanartravel.app.ui.planner.PlannerViewModel
import nl.nanartravel.app.ui.saved.SavedScreen
import nl.nanartravel.app.ui.saved.SavedViewModel
import nl.nanartravel.app.ui.settings.SettingsScreen
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.oneUiTabFadeThrough
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.ui.trips.ScheduledTripsViewModel
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station

@Composable
fun NanartravelApp(
    container: AppContainer,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    openTripId: Long? = null,
    onTripOpened: () -> Unit = {},
    openTab: AppTab? = null,
    onTabOpened: () -> Unit = {},
    openRouteId: Long? = null,
    onRouteOpened: () -> Unit = {},
    openPlan: Pair<Station, Station>? = null,
    onPlanOpened: () -> Unit = {},
) {
    val c = Nanar.colors
    val s = currentStrings
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(AppTab.PLANNER) }
    var showAddRouteSheet by rememberSaveable { mutableStateOf(false) }

    val plannerVm: PlannerViewModel = viewModel(
        factory = PlannerViewModel.Factory(
            transit = container.transit,
            savedRepo = container.savedRoutes,
            locationTracker = container.locationTracker,
            settings = container.settings,
            places = container.savedPlaces,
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
        factory = SavedViewModel.Factory(container.transit, container.savedRoutes),
    )

    val tripsVm: ScheduledTripsViewModel = viewModel(
        factory = ScheduledTripsViewModel.Factory(container.scheduledTrips, container.notifier) {
            stringsFor(container.settings.language.value)
        },
    )
    val scheduledTrips by tripsVm.trips.collectAsStateWithLifecycle()
    val activeJourney by container.activeTrip.active.collectAsStateWithLifecycle()
    // The journey whose test reminder waits for the answer to the notification permission.
    var pendingTestReminder by remember { mutableStateOf<Journey?>(null) }

    val savedAlertCountFlow = remember(container.savedRoutes) {
        container.savedRoutes.routes
            .map { routes -> routes.count { it.platformAlerts } }
            .distinctUntilChanged()
    }
    val savedAlertCount by savedAlertCountFlow.collectAsStateWithLifecycle(initialValue = 0)
    val activeAlert by container.alertWatcher.activeAlert.collectAsStateWithLifecycle()

    // Request POST_NOTIFICATIONS on Android 13+ when needed
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            pendingTestReminder?.let { journey ->
                if (granted) {
                    tripsVm.testReminder(journey)
                } else {
                    Toast.makeText(context, s.notificationsOff, Toast.LENGTH_SHORT).show()
                }
            }
            pendingTestReminder = null
        },
    )

    // Asked when the traveller turns on an alert or reminder, when it is clear what it is for.
    val requestNotificationPermissionIfNeeded = {
        if (!container.notifier.canNotify()) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Back goes home first, so only the Planner tab leaves the app. Open sheets handle Back themselves.
    BackHandler(enabled = currentTab != AppTab.PLANNER) { currentTab = AppTab.PLANNER }

    // Built once: the sheet restarts its loaders when one of these changes, and they never need to.
    val tripActions = remember(container, tripsVm) {
        JourneyTripControls(
            onStartTrip = { journey ->
                requestNotificationPermissionIfNeeded()
                container.activeTrip.start(journey)
            },
            onStopTrip = container.activeTrip::stop,
            onToggleSaved = tripsVm::toggleSaved,
            onSetReminder = { journey, minutes ->
                if (minutes != null) requestNotificationPermissionIfNeeded()
                tripsVm.setReminder(journey, minutes)
            },
            onSetTransferAlerts = { journey, enabled ->
                if (enabled) requestNotificationPermissionIfNeeded()
                tripsVm.setTransferAlerts(journey, enabled)
            },
            onTestReminder = { journey ->
                if (container.notifier.canNotify()) {
                    tripsVm.testReminder(journey)
                } else {
                    pendingTestReminder = journey
                    requestNotificationPermissionIfNeeded()
                }
            },
            loadTrainComposition = { trainNumber ->
                withContext(Dispatchers.IO) {
                    runCatching { container.trainInfo.getComposition(trainNumber) }.getOrNull()?.let(TrainDetails::ofComposition)
                }
            },
            // One request gives both the position and the heading of every train.
            loadVehicles = {
                withContext(Dispatchers.IO) {
                    runCatching { container.trainInfo.getVehicles() }.getOrNull()
                        ?.payload?.treinen.orEmpty()
                        .mapNotNull { v ->
                            val num = v.treinNummer?.toString() ?: return@mapNotNull null
                            val lat = v.lat ?: return@mapNotNull null
                            val lng = v.lng ?: return@mapNotNull null
                            num to VehicleFix(nl.nanartravel.app.data.model.GeoPoint(lat, lng), v.richting?.toFloat())
                        }
                        .toMap()
                }
            },
            loadLegShape = { leg -> withContext(Dispatchers.IO) { container.trackShapes.shapeOf(leg) } },
            refreshJourney = { journey ->
                // Asked for by hand: the sources are asked again, whatever the cache holds.
                container.transit.expireJourneys()
                nl.nanartravel.app.alerts.liveVersionOf(journey, container)?.also { live ->
                    if (container.activeTrip.active.value?.id == journey.id) {
                        container.activeTrip.showLive(live, java.time.LocalDateTime.now())
                    }
                }
            },
            loadStationFacilities = { station ->
                val code = (station.nsCode ?: station.id.takeIf { it.length <= 5 && it.all(Char::isLetter) })?.uppercase()
                if (code == null) {
                    null
                } else {
                    withContext(Dispatchers.IO) {
                        nl.nanartravel.app.data.model.StationFacilities.of(
                            runCatching { container.trainInfo.getOvFiets(code) }.getOrNull(),
                            runCatching { container.trainInfo.getStationPlaces(query = station.name) }.getOrNull(),
                        )
                    }
                }
            },
        )
    }
    val activeJourneyId = activeJourney?.id
    val tripControls = remember(tripActions, scheduledTrips, activeJourney) {
        tripActions.copy(trips = scheduledTrips, activeJourneyId = activeJourneyId, activeJourney = activeJourney)
    }

    StartAtCurrentLocationEffect(
        container = container,
        plannerVm = plannerVm,
        arrivedWithDestination = openTripId != null || openRouteId != null || openPlan != null ||
            (openTab != null && openTab != AppTab.PLANNER),
    )

    // Arriving from an app shortcut.
    LaunchedEffect(openTab) {
        if (openTab != null) {
            currentTab = openTab
            onTabOpened()
        }
    }

    // Arriving from the Next trip widget: plan its route.
    LaunchedEffect(openRouteId) {
        val id = openRouteId ?: return@LaunchedEffect
        container.savedRoutes.routes.first().firstOrNull { it.id == id }?.let { route ->
            plannerVm.selectSavedRoute(route)
            currentTab = AppTab.PLANNER
        }
        onRouteOpened()
    }

    // Arriving from a missed-ride notification: the other trips from where the traveller is.
    LaunchedEffect(openPlan) {
        val (from, to) = openPlan ?: return@LaunchedEffect
        plannerVm.planRoute(from, to)
        currentTab = AppTab.PLANNER
        onPlanOpened()
    }

    // Arriving from a reminder notification: show that trip in the Opgeslagen tab.
    LaunchedEffect(openTripId) {
        if (openTripId != null) currentTab = AppTab.SAVED
    }
    val requestedTrip = openTripId?.let { id -> scheduledTrips.firstOrNull { it.id == id } }

    val backdrop = rememberBackdropState()
    // Keeps each tab's scroll position when switching between them.
    val tabStates = rememberSaveableStateHolder()
    val lowPowerCommute by container.settings.lowPowerCommuteMode.collectAsStateWithLifecycle()
    val powerState = rememberNanarPowerState(manualLowPower = lowPowerCommute)
    val glassIntensityName by container.settings.glassIntensity.collectAsStateWithLifecycle()
    val glassIntensity = nl.nanartravel.app.ui.glass.GlassIntensity.entries
        .firstOrNull { it.name == glassIntensityName } ?: nl.nanartravel.app.ui.glass.GlassIntensity.BALANCED

    // The Planner and Departures dock their main controls above the navigation bar. The alert banner has to clear them.
    val dockHeightPx = remember { mutableIntStateOf(0) }
    val bannerLift by animateDpAsState(
        targetValue = if (currentTab == AppTab.PLANNER || currentTab == AppTab.DEPARTURES) {
            with(LocalDensity.current) { dockHeightPx.intValue.toDp() } + 8.dp
        } else {
            0.dp
        },
        label = "alertBannerLift",
    )

    // Everything that moves by itself runs on this one clock, and stops with low power or the app off screen.
    val ambientClock = nl.nanartravel.app.ui.motion.rememberAmbientClock(lowPower = powerState.isLowPowerEffective)
    val glassLight = remember { nl.nanartravel.app.ui.glass.GlassLight() }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalNanarPowerState provides powerState,
        LocalDockHeightSink provides dockHeightPx,
        nl.nanartravel.app.ui.motion.LocalAmbientClock provides ambientClock,
        nl.nanartravel.app.ui.glass.LocalGlassLight provides glassLight,
        nl.nanartravel.app.ui.glass.LocalGlassIntensity provides glassIntensity,
    ) {
    // Sheets open in this window, over everything below; the app behind follows them.
    nl.nanartravel.app.ui.components.LiquidSheetScene {
        // Screens draw edge to edge and scroll under the floating elements below, which blur them.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdropSource(backdrop)
                .background(c.canvas),
        ) {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = { oneUiTabFadeThrough() },
                label = "activeTab",
            ) { tab ->
                tabStates.SaveableStateProvider(tab.name) {
                    when (tab) {
                        AppTab.PLANNER -> {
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
                                    plannerVm.useCurrentLocation(asOrigin) {
                                        Toast.makeText(context, s.locationUnavailable, Toast.LENGTH_LONG).show()
                                    }
                                },
                                onSearchStations = plannerVm::searchStations,
                                onSetPlace = plannerVm::setPlace,
                            )
                        }

                        AppTab.DEPARTURES -> {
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
                                    departuresVm.showNearMe(s.currentLocation) {
                                        Toast.makeText(context, s.locationUnavailable, Toast.LENGTH_LONG).show()
                                    }
                                },
                                loadStationFacilities = tripControls.loadStationFacilities,
                            )
                        }

                        AppTab.SAVED -> {
                            val savedState by savedVm.uiState.collectAsStateWithLifecycle()
                            SavedScreen(
                                state = savedState,
                                themeMode = themeMode,
                                onCycleTheme = onCycleTheme,
                                showAddSheet = showAddRouteSheet,
                                onDismissAddSheet = { showAddRouteSheet = false },
                                onTogglePinned = savedVm::togglePinned,
                                onTogglePlatformAlerts = { route, enabled ->
                                    if (enabled) requestNotificationPermissionIfNeeded()
                                    savedVm.setPlatformAlerts(route, enabled)
                                },
                                onDeleteRoute = savedVm::deleteRoute,
                                onAddRoute = { from, to, pinned, alerts ->
                                    if (alerts) requestNotificationPermissionIfNeeded()
                                    savedVm.addRoute(from, to, pinned, alerts)
                                },
                                onOpenInPlanner = { route ->
                                    plannerVm.selectSavedRoute(route)
                                    currentTab = AppTab.PLANNER
                                },
                                tripControls = tripControls,
                                onDeleteTrip = tripsVm::delete,
                                requestedTrip = requestedTrip,
                                onRequestedTripShown = onTripOpened,
                                onRefresh = savedVm::refresh,
                                onSearchStations = savedVm::searchStations,
                            )
                        }

                        AppTab.SETTINGS -> {
                            val plannerState by plannerVm.uiState.collectAsStateWithLifecycle()
                            val startAtLocation by container.settings.startAtCurrentLocation.collectAsStateWithLifecycle()
                            val language by container.settings.language.collectAsStateWithLifecycle()
                            val platformAlerts by container.settings.platformChangeAlertsEnabled.collectAsStateWithLifecycle()
                            val departureReminders by container.settings.departureRemindersEnabled.collectAsStateWithLifecycle()
                            val disruptionWarnings by container.settings.disruptionWarningsEnabled.collectAsStateWithLifecycle()
                            val walkingSpeed by container.settings.defaultWalkingSpeed.collectAsStateWithLifecycle()
                            val homePlace by container.savedPlaces.home.collectAsStateWithLifecycle()
                            val workPlace by container.savedPlaces.work.collectAsStateWithLifecycle()
                            SettingsScreen(
                                language = language,
                                onSelectLanguage = container.settings::setLanguage,
                                themeMode = themeMode,
                                onSelectTheme = container.settings::setThemeMode,
                                onCycleTheme = onCycleTheme,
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
                                onClearHome = { container.savedPlaces.setHome(null) },
                                onClearWork = { container.savedPlaces.setWork(null) },
                                stations = plannerState.stations,
                                searchResults = plannerState.stationSearchResults,
                                isSearchingStations = plannerState.isSearchingStations,
                                onSearchStations = plannerVm::searchStations,
                                currentLocationStation = plannerState.currentLocationStation,
                                onSetPlace = plannerVm::setPlace,
                                onUseCurrentLocationForPlace = { slot ->
                                    plannerVm.useCurrentLocationForPlace(slot) {
                                        Toast.makeText(context, s.locationUnavailable, Toast.LENGTH_LONG).show()
                                    }
                                },
                                lowPowerCommuteMode = lowPowerCommute,
                                onSetLowPowerCommuteMode = container.settings::setLowPowerCommuteMode,
                                glassIntensity = glassIntensity,
                                onSetGlassIntensity = { container.settings.setGlassIntensity(it.name) },
                                startAtCurrentLocation = startAtLocation,
                                onSetStartAtCurrentLocation = container.settings::setStartAtCurrentLocation,
                            )
                        }
                    }
                }
            }
        }

        FloatingBarEdgeFade(
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            // Amber in-app banner when a platform change occurs on an alert-enabled route
            PlatformAlertBanner(
                alert = activeAlert,
                onDismiss = container.alertWatcher::dismiss,
                backdrop = backdrop,
                modifier = Modifier.padding(bottom = bannerLift),
            )

            OneUiFloatingBar(
                currentTab = currentTab,
                savedAlertCount = savedAlertCount,
                onSelectTab = { currentTab = it },
                backdrop = backdrop,
                showAddRoute = currentTab == AppTab.SAVED,
                onAddRoute = { showAddRouteSheet = true },
            )
        }
    }
    }
}
