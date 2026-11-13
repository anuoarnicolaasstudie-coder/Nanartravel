package nl.nanartravel.app.ui.planner2

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.LivingCanvasMood
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.resolveCanvasFields
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.journey.JourneyDetailSheet
import nl.nanartravel.app.ui.kit.LiquidEmptyState
import nl.nanartravel.app.ui.kit.LiquidSkeletonCard
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.LocalLiquidSnackbar
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.pourIn
import nl.nanartravel.app.ui.planner.PlaceSlot
import nl.nanartravel.app.ui.planner.PlannerUiState
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.util.hhmm
import nl.nanartravel.app.util.locationRefusedForGood
import nl.nanartravel.app.util.openAppSettings

private enum class StationPickerTarget2 { FROM, TO }

private class PlannerDockBounds {
    var rect: Rect? = null
}

@Composable
fun PlannerScreen2(
    state: PlannerUiState,
    onSwapStations: () -> Unit,
    onSelectFrom: (Station) -> Unit,
    onSelectTo: (Station) -> Unit,
    onSelectSavedRoute: (SavedRoute) -> Unit,
    onSetQueryMoment: (TimeMode, LocalDateTime) -> Unit,
    onStepTimeMinutes: (Long) -> Unit,
    onResetTimeNow: (TimeMode) -> Unit,
    onApplyOptions: (JourneyOptions) -> Unit,
    onLoadEarlier: () -> Unit,
    onLoadLater: () -> Unit,
    onToggleSaveCurrentRoute: () -> Unit,
    onSelectJourney: (Journey) -> Unit,
    onDismissJourney: () -> Unit,
    modifier: Modifier = Modifier,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onCycleTheme: () -> Unit = {},
    tripControls: JourneyTripControls = JourneyTripControls(),
    onRefresh: (() -> Unit)? = null,
    onUseCurrentLocation: (Boolean) -> Unit = {},
    onSearchStations: (String) -> Unit = {},
    onSetPlace: (PlaceSlot, Station) -> Unit = { _, _ -> },
    tabLiquid: LiquidState? = LocalTabLiquid.current,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val context = LocalContext.current
    val snackbar = LocalLiquidSnackbar.current
    var pickerTarget by rememberSaveable { mutableStateOf<StationPickerTarget2?>(null) }
    var showTimeSheet by rememberSaveable { mutableStateOf(false) }
    var showOptionsSheet by rememberSaveable { mutableStateOf(false) }
    val dockAt = remember { PlannerDockBounds() }
    val cardAt = remember { HashMap<String, Rect>() }
    var pendingGpsAsOrigin by remember { mutableStateOf(true) }

    val notifyMsg: (String) -> Unit = remember(snackbar, context) {
        { msg -> snackbar?.show(msg, isError = true) ?: Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    }
    val requestCurrentLocation: (Boolean) -> Unit = if (LocalInspectionMode.current) {
        { _ -> }
    } else {
        val launcher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { granted ->
            if (granted.values.any { it }) {
                onUseCurrentLocation(pendingGpsAsOrigin)
            } else if (context.locationRefusedForGood()) {
                notifyMsg(s.allowLocationInSettings)
                context.openAppSettings()
            } else {
                notifyMsg(s.locationUnavailable)
            }
        }
        val fn: (Boolean) -> Unit = { asOrigin ->
            pendingGpsAsOrigin = asOrigin
            launcher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
        fn
    }

    val canvasMood = when {
        state.nextCommute?.isSevere == true -> LivingCanvasMood.SEVERE
        state.nextCommute?.isDisrupted == true ||
            state.dataSource == DataSourceStatus.OFFLINE ||
            state.activeDisruptionSummary != null -> LivingCanvasMood.WARNING
        else -> LivingCanvasMood.CALM
    }
    val footLineColor = state.journeys.firstOrNull()?.legs
        ?.firstOrNull { it.mode != TransitMode.WALK && it.mode != TransitMode.BIKE }
        ?.brandColor?.let(::Color)
    val canvasFields = resolveCanvasFields(c, lineColor = footLineColor, mood = canvasMood, hourOfDay = state.queryDateTime.hour)

    LiquidViewingLayout(
        title = s.tabPlanner,
        compactTitle = "${state.fromStation.shortName} → ${state.toStation.shortName}",
        modifier = modifier,
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        viewingFraction = 0.2f,
        minViewingHeight = 120.dp,
        canvasFields = canvasFields,
        tabLiquid = tabLiquid,
        viewingContent = {
            PlannerViewingHeader2(
                nextCommute = state.nextCommute,
                fallbackFrom = state.fromStation,
                fallbackTo = state.toStation,
                dataSource = state.dataSource,
                activeDisruptionSummary = state.activeDisruptionSummary,
                activeDisruptions = state.activeDisruptions,
                allDisruptions = state.allDisruptions,
                onClickCommute = { state.nextCommute?.journey?.let(onSelectJourney) },
            )
        },
        bottomDock = { collapsed, expand ->
            PlannerSearchDock(
                collapsed = collapsed,
                onExpand = expand,
                liquidState = tabLiquid,
                onBoundsChanged = { dockAt.rect = it },
                fromStation = state.fromStation,
                toStation = state.toStation,
                departureLabel = state.queryDateTime.hhmm(),
                timeLabel = plannerTimeLabel(state, s),
                isCustomTime = state.customDateTime != null,
                options = state.options,
                isSaved = state.isCurrentRouteSaved,
                homePlace = state.homePlace,
                workPlace = state.workPlace,
                onPickFrom = { pickerTarget = StationPickerTarget2.FROM },
                onPickTo = { pickerTarget = StationPickerTarget2.TO },
                onUseCurrentLocation = { requestCurrentLocation(true) },
                onQuickSelectPlace = { slot ->
                    val place = if (slot == PlaceSlot.HOME) state.homePlace else state.workPlace
                    if (place != null) {
                        val setAsTo = state.fromStation.id == place.id ||
                            (slot == PlaceSlot.WORK && (state.fromStation.isCurrentLocation || state.fromStation.id == state.homePlace?.id))
                        if (setAsTo) onSelectTo(place) else onSelectFrom(place)
                    } else {
                        pickerTarget = if (slot == PlaceSlot.WORK) StationPickerTarget2.TO else StationPickerTarget2.FROM
                    }
                },
                onSwap = onSwapStations,
                onOpenTimeSheet = { showTimeSheet = true },
                onOpenOptions = { showOptionsSheet = true },
                onStepMinutes = onStepTimeMinutes,
                onToggleSave = onToggleSaveCurrentRoute,
            )
        },
    ) {
        if (state.savedRoutes.isNotEmpty()) {
            item(key = "saved_pills", contentType = "saved_pills") {
                SavedRoutePillsRow2(state.savedRoutes, state.fromStation.id, state.toStation.id, onSelectSavedRoute)
            }
        }
        item(key = "results_header", contentType = "section_header") {
            PlannerSectionHeader2(title = s.travelAdviceHeader(state.journeys.size))
        }
        if (state.journeys.isEmpty()) {
            when {
                state.dataSource == DataSourceStatus.LOADING || state.isLoading -> {
                    items(3, key = { "skeleton_$it" }, contentType = { "skeleton" }) {
                        LiquidSkeletonCard(modifier = Modifier.animateItem())
                    }
                }
                state.dataSource == DataSourceStatus.OFFLINE -> {
                    item(key = "no_journeys", contentType = "empty") {
                        LiquidEmptyState(
                            icon = Icons.Rounded.CloudOff,
                            title = s.offlineTitle,
                            message = s.offlineMessage,
                            actionLabel = onRefresh?.let { s.retry },
                            onAction = onRefresh,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                !state.isLoading && state.hasCompletedSearch && state.selectedJourney == null -> {
                    item(key = "no_journeys", contentType = "empty") {
                        LiquidEmptyState(Icons.Rounded.SearchOff, s.noJourneysTitle, s.noJourneysMessage, Modifier.animateItem())
                    }
                }
            }
        } else {
            if (state.dataSource == DataSourceStatus.OFFLINE) {
                item(key = "stale_notice", contentType = "note") { PlannerStaleNotice2(onRefresh, Modifier.animateItem()) }
            }
            item(key = "load_earlier", contentType = "pager") {
                ResultsPagerButton2(s.earlier, Icons.Rounded.KeyboardArrowUp, state.canLoadEarlier, onLoadEarlier, Modifier.animateItem())
            }
            itemsIndexed(items = state.journeys, key = { _, j -> j.id }, contentType = { _, _ -> "journey" }) { index, journey ->
                DisposableEffect(journey.id) { onDispose { cardAt.remove(journey.id) } }
                JourneyOptionCard2(
                    journey = journey,
                    onClick = { onSelectJourney(journey) },
                    modifier = Modifier
                        .onGloballyPositioned { cardAt[journey.id] = it.boundsInRoot() }
                        .animateItem()
                        .pourIn(index),
                )
            }
            item(key = "load_later", contentType = "pager") {
                ResultsPagerButton2(s.later, Icons.Rounded.KeyboardArrowDown, state.canLoadLater, onLoadLater, Modifier.animateItem())
            }
            if (state.journeys.any { it.fareIsEstimate }) {
                item(key = "fare_note", contentType = "note") {
                    Text(s.estimatedFareNote, style = MaterialTheme.typography.bodySmall, color = c.textTertiary, modifier = Modifier.animateItem().padding(horizontal = 8.dp))
                }
            }
        }
    }
    if (state.selectedJourney != null) {
        JourneyDetailSheet(
            journey = state.selectedJourney,
            onDismiss = onDismissJourney,
            tripControls = tripControls,
            origin = cardAt[state.selectedJourney.id],
            onReplanFrom = { station ->
                onSelectFrom(station)
                onResetTimeNow(TimeMode.DEPART)
                onDismissJourney()
            },
        )
    }

    if (showTimeSheet) {
        DateTimePickerSheet2(
            initialMode = state.timeMode,
            initialMoment = state.queryDateTime,
            today = state.today,
            onConfirm = onSetQueryMoment,
            onNow = onResetTimeNow,
            onDismiss = { showTimeSheet = false },
            origin = dockAt.rect,
        )
    }

    if (showOptionsSheet) {
        JourneyOptionsSheet2(
            initial = state.options,
            onApply = onApplyOptions,
            onDismiss = { showOptionsSheet = false },
            stations = state.stations,
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            origin = dockAt.rect,
        )
    }

    if (pickerTarget != null) {
        val isFrom = pickerTarget == StationPickerTarget2.FROM
        StationPickerSheet2(
            title = if (isFrom) s.pickOriginTitle else s.pickDestinationTitle,
            stations = state.stations,
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            currentLocationStation = state.currentLocationStation,
            homePlace = state.homePlace,
            workPlace = state.workPlace,
            recentPlaces = state.recentPlaces,
            onSetPlace = onSetPlace,
            onUseCurrentLocation = {
                requestCurrentLocation(isFrom)
                pickerTarget = null
            },
            onSelect = { station ->
                if (isFrom) onSelectFrom(station) else onSelectTo(station)
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null },
            origin = dockAt.rect,
        )
    }
}
