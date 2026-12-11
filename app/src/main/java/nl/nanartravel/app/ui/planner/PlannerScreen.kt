package nl.nanartravel.app.ui.planner

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.displayName
import nl.nanartravel.app.ui.design.LivingCanvasMood
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.design.resolveCanvasFields
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.journey.JourneyDetailSheet
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidEmptyState
import nl.nanartravel.app.ui.kit.LiquidSheetHost
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.LocalLiquidSheetHost
import nl.nanartravel.app.ui.kit.LocalLiquidSnackbar
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.pourIn
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.util.hhmm
import nl.nanartravel.app.util.locationRefusedForGood
import nl.nanartravel.app.util.openAppSettings

private enum class StationPickerTarget { FROM, TO }

@Stable
private class PlannerSheetState(
    pickerTarget: StationPickerTarget? = null,
    showTimeSheet: Boolean = false,
    showOptionsSheet: Boolean = false,
) {
    var pickerTarget by mutableStateOf(pickerTarget)
    var showTimeSheet by mutableStateOf(showTimeSheet)
    var showOptionsSheet by mutableStateOf(showOptionsSheet)
    var dockRect: Rect? = null
    var selectedOrigin: Rect? = null
    var selectedOriginKey: Any? = null
    var openedJourneyId: String? = null
    var openedLayoutKey: Any? = null
    var pickerOrigin: Rect? = null
    var pickerOriginKey: Any? = null
    var pickerOriginCornerRadius: Dp = Dp.Unspecified
    var pickerSourceHandoff: Boolean = true
    var timeOrigin: Rect? = null
    var optionsOrigin: Rect? = null
    var revealScrolled by mutableStateOf(false)
    var targetJourneyId by mutableStateOf<String?>(null)
    var targetOrigin by mutableStateOf<Rect?>(null)
    var targetOriginKey by mutableStateOf<Any?>(null)
    val heroBounds = BoundsCapture()
    val journeyCardBounds = mutableMapOf<String, BoundsCapture>()

    fun openPicker(
        target: StationPickerTarget,
        origin: Rect?,
        originKey: Any?,
        cornerRadius: Dp = Dp.Unspecified,
        sourceHandoff: Boolean = true,
        host: LiquidSheetHost? = null,
    ) {
        if (originKey != null && host?.reopenOrigin(originKey) == true) return
        pickerOrigin = origin
        pickerOriginKey = originKey
        pickerOriginCornerRadius = cornerRadius
        pickerSourceHandoff = sourceHandoff
        pickerTarget = target
    }

    fun openTime(origin: Rect?, host: LiquidSheetHost? = null) {
        if (host?.reopenOrigin("planner_time") == true) return
        timeOrigin = origin
        showTimeSheet = true
    }

    fun openOptions(origin: Rect?, host: LiquidSheetHost? = null) {
        if (host?.reopenOrigin("planner_options") == true) return
        optionsOrigin = origin
        showOptionsSheet = true
    }

    companion object {
        val Saver = listSaver<PlannerSheetState, Any>(
            save = { listOf(it.pickerTarget?.ordinal ?: -1, it.showTimeSheet, it.showOptionsSheet) },
            restore = { saved ->
                val targetIdx = saved[0] as Int
                PlannerSheetState(
                    pickerTarget = StationPickerTarget.entries.getOrNull(targetIdx),
                    showTimeSheet = saved[1] as Boolean,
                    showOptionsSheet = saved[2] as Boolean,
                )
            },
        )
    }
}

@Composable
fun PlannerScreen(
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
    tripControls: JourneyTripControls = JourneyTripControls(),
    onRefresh: (() -> Unit)? = null,
    onUseCurrentLocation: (Boolean) -> Unit = {},
    onReplanFromCurrentLocation: (Station) -> Unit = {},
    onSearchStations: (String) -> Unit = {},
    onSetPlace: (PlaceSlot, Station, String?) -> Unit = { _, _, _ -> },
    onAddExtraPlace: (Station, String?) -> Unit = { _, _ -> },
    onAcceptRouteRecommendation: () -> Unit = {},
    onDismissRouteRecommendation: () -> Unit = {},
    onClearTo: () -> Unit = {},
    tabLiquid: LiquidState? = LocalTabLiquid.current,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val context = LocalContext.current
    val snackbar = LocalLiquidSnackbar.current
    val sheetHost = LocalLiquidSheetHost.current
    val listState = rememberLazyListState()
    val sheets = rememberSaveable(saver = PlannerSheetState.Saver) { PlannerSheetState() }
    var pendingGpsAsOrigin by remember { mutableStateOf(true) }
    var pendingReplanDest by remember { mutableStateOf<Station?>(null) }

    val notifyMsg: (String) -> Unit = remember(snackbar, context) {
        { msg -> snackbar?.show(msg, isError = true) ?: Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    }
    val currentState by rememberUpdatedState(state)
    val currentStringsState by rememberUpdatedState(s)
    val currentOnUseCurrentLocation by rememberUpdatedState(onUseCurrentLocation)
    val currentOnReplanFromCurrentLocation by rememberUpdatedState(onReplanFromCurrentLocation)
    val currentOnSelectJourney by rememberUpdatedState(onSelectJourney)
    val currentOnSelectFrom by rememberUpdatedState(onSelectFrom)
    val currentOnSelectTo by rememberUpdatedState(onSelectTo)
    val (requestCurrentLocation, requestReplanFromHere) = if (LocalInspectionMode.current) {
        remember { Pair({ _: Boolean -> }, { _: Station -> }) }
    } else {
        val launcher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { granted ->
            val replanDest = pendingReplanDest
            pendingReplanDest = null
            if (granted.values.any { it }) {
                if (replanDest != null) {
                    currentOnReplanFromCurrentLocation(replanDest)
                } else {
                    currentOnUseCurrentLocation(pendingGpsAsOrigin)
                }
            } else if (context.locationRefusedForGood()) {
                notifyMsg(currentStringsState.allowLocationInSettings)
                context.openAppSettings()
            } else {
                notifyMsg(currentStringsState.locationUnavailable)
            }
        }
        remember(launcher) {
            Pair(
                { asOrigin: Boolean ->
                    pendingReplanDest = null
                    pendingGpsAsOrigin = asOrigin
                    launcher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                },
                { destination: Station ->
                    pendingReplanDest = destination
                    launcher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                },
            )
        }
    }

    val canvasMood = when {
        state.nextCommute?.isSevere == true -> LivingCanvasMood.SEVERE
        state.nextCommute?.isDisrupted == true ||
            state.dataSource == DataSourceStatus.OFFLINE ||
            state.activeDisruptionSummary != null -> LivingCanvasMood.WARNING
        else -> LivingCanvasMood.CALM
    }
    val footLineColor = remember(state.journeys) {
        state.journeys.firstOrNull()?.legs
            ?.firstOrNull { it.mode != TransitMode.WALK && it.mode != TransitMode.BIKE }
            ?.brandColor?.let(::Color)
    }
    val canvasFields = remember(c, footLineColor, canvasMood, state.queryDateTime.hour) {
        resolveCanvasFields(c, lineColor = footLineColor, mood = canvasMood, hourOfDay = state.queryDateTime.hour)
    }
    val hasEstimatedFare = remember(state.journeys) { state.journeys.any { it.fareIsEstimate } }
    val still = shouldSnapMotion()
    val itemFade = remember(still) { NanarSprings.calm<Float>(still) }
    val itemPlace = remember(still) { NanarSprings.fluidMorph<IntOffset>(still) }

    val selectedJourneyId = state.selectedJourney?.id
    val journeyIdsKey = remember(state.journeys) { state.journeys.map { it.id } }
    val listLayoutKey = remember(
        journeyIdsKey,
        state.dataSource == DataSourceStatus.OFFLINE,
        state.savedRoutes.isNotEmpty(),
        state.frequentRouteRecommendation != null,
        state.toStation.isBlank,
    ) {
        Triple(journeyIdsKey, state.dataSource == DataSourceStatus.OFFLINE, state.savedRoutes.isNotEmpty()) to
            (state.frequentRouteRecommendation != null to state.toStation.isBlank)
    }
    LaunchedEffect(selectedJourneyId, listLayoutKey) {
        if (selectedJourneyId == null) {
            sheets.revealScrolled = false
            sheets.targetJourneyId = null
            sheets.targetOrigin = null
            sheets.targetOriginKey = null
            return@LaunchedEffect
        }
        if (selectedJourneyId == sheets.openedJourneyId && !sheets.revealScrolled && sheets.openedLayoutKey == listLayoutKey) {
            sheets.targetJourneyId = selectedJourneyId
            sheets.targetOrigin = sheets.selectedOrigin
            sheets.targetOriginKey = sheets.selectedOriginKey
            return@LaunchedEffect
        }
        val isHero = selectedJourneyId == sheets.openedJourneyId && sheets.selectedOriginKey == "planner_commute_hero"
        if (isHero) {
            if (currentState.nextCommute?.journey?.id != selectedJourneyId) {
                sheets.targetJourneyId = selectedJourneyId
                sheets.targetOrigin = null
                sheets.targetOriginKey = null
                return@LaunchedEffect
            }
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20) {
                listState.scrollToItem(0, 0)
                sheets.revealScrolled = true
                withFrameNanos { }
            }
            val heroVisible = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 20
            val liveHero = if (heroVisible) {
                sheets.heroBounds.boundsInRoot()?.takeIf { !it.isEmpty } ?: sheets.selectedOrigin
            } else {
                null
            }
            sheets.targetJourneyId = selectedJourneyId
            sheets.targetOrigin = liveHero
            sheets.targetOriginKey = if (liveHero != null) sheets.selectedOriginKey else null
            return@LaunchedEffect
        }
        val targetIndex = plannerJourneyListIndex(currentState, selectedJourneyId)
        if (targetIndex < 0) {
            sheets.targetJourneyId = selectedJourneyId
            sheets.targetOrigin = null
            sheets.targetOriginKey = null
            return@LaunchedEffect
        }
        val info = listState.layoutInfo
        val visible = info.visibleItemsInfo.firstOrNull { it.index == targetIndex }
        val clear = visible != null && isLazyItemUnobstructed(
            itemOffset = visible.offset,
            itemSize = visible.size,
            viewportEndOffset = info.viewportEndOffset,
            afterContentPadding = info.afterContentPadding,
        )
        if (!clear) {
            sheets.targetJourneyId = selectedJourneyId
            sheets.targetOrigin = null
            sheets.targetOriginKey = null
            listState.scrollToItem((targetIndex - 1).coerceAtLeast(0), 0)
            sheets.revealScrolled = true
            withFrameNanos { }
        }
        val freshInfo = listState.layoutInfo
        val freshItem = freshInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
        val freshClear = freshItem != null && isLazyItemUnobstructed(
            itemOffset = freshItem.offset,
            itemSize = freshItem.size,
            viewportEndOffset = freshInfo.viewportEndOffset,
            afterContentPadding = freshInfo.afterContentPadding,
        )
        val liveBounds = if (freshClear) {
            sheets.journeyCardBounds[selectedJourneyId]?.boundsInRoot()?.takeIf { !it.isEmpty && it.height >= 24f }
        } else {
            null
        }
        sheets.targetJourneyId = selectedJourneyId
        sheets.targetOrigin = liveBounds
        sheets.targetOriginKey = if (liveBounds != null) "planner_journey_$selectedJourneyId" else null
    }

    val fromCompact = state.fromStation.displayName(state.placeLabels)
    val toCompact = state.toStation.displayName(state.placeLabels)
    LiquidViewingLayout(
        title = s.tabPlanner,
        compactTitle = if (state.toStation.isBlank) fromCompact else "$fromCompact → $toCompact",
        modifier = modifier,
        itemSpacing = 8.dp,
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        viewingFraction = 0.2f,
        minViewingHeight = 120.dp,
        canvasFields = canvasFields,
        tabLiquid = tabLiquid,
        listState = listState,
        viewingContent = {
            PlannerViewingHeader(
                nextCommute = state.nextCommute,
                fallbackFrom = state.fromStation,
                fallbackTo = state.toStation,
                dataSource = state.dataSource,
                activeDisruptionSummary = state.activeDisruptionSummary,
                activeDisruptions = state.activeDisruptions,
                allDisruptions = state.allDisruptions,
                onClickCommute = remember(sheets, sheetHost, listLayoutKey) {
                    { origin ->
                        currentState.nextCommute?.journey?.let {
                            if (sheetHost?.reopenOrigin("planner_commute_hero") == true) return@let
                            sheets.revealScrolled = false
                            sheets.openedJourneyId = it.id
                            sheets.openedLayoutKey = listLayoutKey
                            sheets.selectedOrigin = origin
                            sheets.selectedOriginKey = "planner_commute_hero"
                            currentOnSelectJourney(it)
                        }
                    }
                },
                heroBounds = sheets.heroBounds,
            )
        },
        bottomDock = { collapsed, expand ->
            PlannerSearchDock(
                collapsed = collapsed,
                onExpand = expand,
                liquidState = tabLiquid,
                onBoundsChanged = remember(sheets) { { sheets.dockRect = it } },
                fromStation = state.fromStation,
                toStation = state.toStation,
                departureLabel = state.queryDateTime.hhmm(),
                timeLabel = plannerTimeLabel(state, s),
                isCustomTime = state.customDateTime != null,
                options = state.options,
                isSaved = state.isCurrentRouteSaved,
                homePlace = state.homePlace,
                workPlace = state.workPlace,
                extraPlaces = state.extraPlaces,
                placeLabels = state.placeLabels,
                onPickFrom = remember(sheets, sheetHost) {
                    { origin ->
                        sheets.openPicker(StationPickerTarget.FROM, origin, "planner_from", NanarRadii.Small, sourceHandoff = false, host = sheetHost)
                    }
                },
                onPickTo = remember(sheets, sheetHost) {
                    { origin ->
                        sheets.openPicker(StationPickerTarget.TO, origin, "planner_to", NanarRadii.Small, sourceHandoff = false, host = sheetHost)
                    }
                },
                onClearTo = onClearTo,
                onUseCurrentLocation = remember(requestCurrentLocation) { { requestCurrentLocation(true) } },
                onQuickSelectPlace = remember(sheets, sheetHost) {
                    { slot, origin ->
                        val sNow = currentState
                        val place = if (slot == PlaceSlot.HOME) sNow.homePlace else sNow.workPlace
                        if (place != null) {
                            val setAsTo = sNow.toStation.isBlank ||
                                sNow.fromStation.isCurrentLocation ||
                                sNow.fromStation.id == place.id ||
                                (slot == PlaceSlot.WORK && sNow.fromStation.id == sNow.homePlace?.id)
                            if (setAsTo) currentOnSelectTo(place) else currentOnSelectFrom(place)
                        } else {
                            sheets.openPicker(
                                target = if (slot == PlaceSlot.WORK) StationPickerTarget.TO else StationPickerTarget.FROM,
                                origin = origin,
                                originKey = if (slot == PlaceSlot.WORK) "planner_work_chip" else "planner_home_chip",
                                host = sheetHost,
                            )
                        }
                    }
                },
                onQuickSelectExtraPlace = remember {
                    { place ->
                        val sNow = currentState
                        val setAsTo = sNow.toStation.isBlank ||
                            sNow.fromStation.id == place.id ||
                            sNow.fromStation.isCurrentLocation ||
                            sNow.fromStation.id == sNow.homePlace?.id
                        if (setAsTo) currentOnSelectTo(place) else currentOnSelectFrom(place)
                    }
                },
                onSwap = onSwapStations,
                onOpenTimeSheet = remember(sheets, sheetHost) { { origin -> sheets.openTime(origin, host = sheetHost) } },
                onOpenOptions = remember(sheets, sheetHost) { { origin -> sheets.openOptions(origin, host = sheetHost) } },
                onStepMinutes = onStepTimeMinutes,
                onToggleSave = onToggleSaveCurrentRoute,
            )
        },
    ) {
        if (state.savedRoutes.isNotEmpty()) {
            item(key = "saved_pills", contentType = "saved_pills") {
                val knownPlaces = remember(state.homePlace, state.workPlace, state.extraPlaces) {
                    buildList {
                        state.homePlace?.let(::add)
                        state.workPlace?.let(::add)
                        addAll(state.extraPlaces)
                    }
                }
                SavedRoutePillsRow(
                    savedRoutes = state.savedRoutes,
                    currentFrom = state.fromStation,
                    currentTo = state.toStation,
                    placeLabels = state.placeLabels,
                    knownPlaces = knownPlaces,
                    expanded = state.toStation.isBlank,
                    onSelectRoute = onSelectSavedRoute,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
                )
            }
        }
        state.frequentRouteRecommendation?.let { recommendation ->
            item(key = "route_recommendation_${recommendation.key}", contentType = "recommendation") {
                FrequentRouteRecommendationCard(
                    recommendation = recommendation,
                    placeLabels = state.placeLabels,
                    onAccept = onAcceptRouteRecommendation,
                    onDismiss = onDismissRouteRecommendation,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
                )
            }
        }
        if (!state.toStation.isBlank) {
            item(key = "results_header", contentType = "section_header") {
                PlannerSectionHeader(title = s.travelAdviceHeader(state.journeys.size))
            }
        }
        if (state.journeys.isEmpty()) {
            when {
                state.dataSource == DataSourceStatus.LOADING || state.isLoading -> {
                    items(4, key = { "skeleton_$it" }, contentType = { "skeleton" }) {
                        CompactJourneySkeletonCard(modifier = Modifier.animateItem(itemFade, itemPlace, itemFade))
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
                            modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
                        )
                    }
                }
                !state.isLoading && state.hasCompletedSearch && state.selectedJourney == null -> {
                    item(key = "no_journeys", contentType = "empty") {
                        LiquidEmptyState(Icons.Rounded.SearchOff, s.noJourneysTitle, s.noJourneysMessage, Modifier.animateItem(itemFade, itemPlace, itemFade))
                    }
                }
            }
        } else {
            if (state.dataSource == DataSourceStatus.OFFLINE) {
                item(key = "stale_notice", contentType = "note") { PlannerStaleNotice(onRefresh, Modifier.animateItem(itemFade, itemPlace, itemFade)) }
            }
            item(key = "load_earlier", contentType = "pager") {
                ResultsPagerButton(s.earlier, Icons.Rounded.KeyboardArrowUp, state.canLoadEarlier, onLoadEarlier, Modifier.animateItem(itemFade, itemPlace, itemFade))
            }
            itemsIndexed(items = state.journeys, key = { _, j -> j.id }, contentType = { _, _ -> "journey" }) { index, journey ->
                val bounds = remember(journey.id) { BoundsCapture() }
                DisposableEffect(sheets, journey.id, bounds) {
                    sheets.journeyCardBounds[journey.id] = bounds
                    onDispose {
                        if (sheets.journeyCardBounds[journey.id] === bounds) {
                            sheets.journeyCardBounds.remove(journey.id)
                        }
                    }
                }
                val originKey = "planner_journey_${journey.id}"
                val onCardClick = remember(journey, onSelectJourney, sheets, sheetHost, bounds, originKey, listLayoutKey) {
                    {
                        if (sheetHost?.reopenOrigin(originKey) != true) {
                            sheets.revealScrolled = false
                            sheets.openedJourneyId = journey.id
                            sheets.openedLayoutKey = listLayoutKey
                            sheets.selectedOrigin = bounds.boundsInRoot()
                            sheets.selectedOriginKey = originKey
                            onSelectJourney(journey)
                        }
                    }
                }
                JourneyOptionCard(
                    journey = journey,
                    onClick = onCardClick,
                    isDeparted = state.customDateTime == null && journey.isDeparted(state.queryDateTime),
                    modifier = Modifier
                        .captureBounds(bounds)
                        .morphSource(originKey)
                        .animateItem(itemFade, itemPlace, itemFade)
                        .pourIn(index),
                )
            }
            item(key = "load_later", contentType = "pager") {
                ResultsPagerButton(s.later, Icons.Rounded.KeyboardArrowDown, state.canLoadLater, onLoadLater, Modifier.animateItem(itemFade, itemPlace, itemFade))
            }
            if (hasEstimatedFare) {
                item(key = "fare_note", contentType = "note") {
                    Text(s.estimatedFareNote, style = MaterialTheme.typography.bodySmall, color = c.textTertiary, modifier = Modifier.animateItem(itemFade, itemPlace, itemFade).padding(horizontal = 8.dp))
                }
            }
        }
    }
    PlannerSheetsHost(
        state = state,
        sheets = sheets,
        tripControls = tripControls,
        onSelectFrom = onSelectFrom,
        onSelectTo = onSelectTo,
        onSetQueryMoment = onSetQueryMoment,
        onResetTimeNow = onResetTimeNow,
        onApplyOptions = onApplyOptions,
        onSelectJourney = onSelectJourney,
        onDismissJourney = onDismissJourney,
        onSearchStations = onSearchStations,
        onSetPlace = onSetPlace,
        onAddExtraPlace = onAddExtraPlace,
        requestCurrentLocation = requestCurrentLocation,
        onRefreshList = onRefresh,
        onReplanFromCurrentLocation = requestReplanFromHere,
    )
}

@Composable
private fun PlannerSheetsHost(
    state: PlannerUiState,
    sheets: PlannerSheetState,
    tripControls: JourneyTripControls,
    onSelectFrom: (Station) -> Unit,
    onSelectTo: (Station) -> Unit,
    onSetQueryMoment: (TimeMode, LocalDateTime) -> Unit,
    onResetTimeNow: (TimeMode) -> Unit,
    onApplyOptions: (JourneyOptions) -> Unit,
    onSelectJourney: (Journey) -> Unit,
    onDismissJourney: () -> Unit,
    onSearchStations: (String) -> Unit,
    onSetPlace: (PlaceSlot, Station, String?) -> Unit,
    onAddExtraPlace: (Station, String?) -> Unit,
    requestCurrentLocation: (Boolean) -> Unit,
    onRefreshList: (() -> Unit)?,
    onReplanFromCurrentLocation: (Station) -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    if (state.selectedJourney != null) {
        val selId = state.selectedJourney.id
        val resolvedOrigin = when {
            sheets.targetJourneyId == selId -> sheets.targetOrigin
            selId == sheets.openedJourneyId && !sheets.revealScrolled -> sheets.selectedOrigin
            else -> null
        }
        val resolvedKey = when {
            sheets.targetJourneyId == selId -> sheets.targetOriginKey
            selId == sheets.openedJourneyId && !sheets.revealScrolled -> sheets.selectedOriginKey
            else -> null
        }
        JourneyDetailSheet(
            journey = state.selectedJourney,
            journeys = state.journeys,
            onSelectJourney = onSelectJourney,
            onDismiss = onDismissJourney,
            tripControls = tripControls,
            origin = resolvedOrigin,
            originKey = resolvedKey,
            sourceHandoff = resolvedKey != null && resolvedKey != "planner_commute_hero",
            onReplanFrom = { station ->
                onSelectFrom(station)
                onResetTimeNow(TimeMode.DEPART)
                onDismissJourney()
            },
            journeyOptions = state.options,
            onRefreshList = onRefreshList,
            onReplanFromCurrentLocation = onReplanFromCurrentLocation,
        )
    }
    if (sheets.showTimeSheet) {
        DateTimePickerSheet(
            initialMode = state.timeMode,
            initialMoment = state.queryDateTime,
            today = state.today,
            onConfirm = onSetQueryMoment,
            onNow = onResetTimeNow,
            onDismiss = { sheets.showTimeSheet = false },
            origin = sheets.timeOrigin ?: sheets.dockRect,
            originKey = if (sheets.timeOrigin != null) "planner_time" else null,
            originTint = if (state.customDateTime != null) c.amberContainer else c.cardElevated,
        )
    }
    if (sheets.showOptionsSheet) {
        JourneyOptionsSheet(
            initial = state.options,
            onApply = onApplyOptions,
            onDismiss = { sheets.showOptionsSheet = false },
            stations = state.stations,
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            origin = sheets.optionsOrigin ?: sheets.dockRect,
            originKey = if (sheets.optionsOrigin != null) "planner_options" else null,
            originTint = if (state.options.changedCount > 0) c.amberContainer else c.cardElevated,
        )
    }
    val target = sheets.pickerTarget
    if (target != null) {
        key(target) {
            val isFrom = target == StationPickerTarget.FROM
            StationPickerSheet(
                title = if (isFrom) s.pickOriginTitle else s.pickDestinationTitle,
                stations = state.stations,
                searchResults = state.stationSearchResults,
                isSearching = state.isSearchingStations,
                onSearchStations = onSearchStations,
                currentLocationStation = state.currentLocationStation,
                homePlace = state.homePlace,
                workPlace = state.workPlace,
                extraPlaces = state.extraPlaces,
                placeLabels = state.placeLabels,
                recentPlaces = state.recentPlaces,
                onSetPlace = onSetPlace,
                onAddExtraPlace = onAddExtraPlace,
                onUseCurrentLocation = {
                    requestCurrentLocation(isFrom)
                    if (sheets.pickerTarget == target) sheets.pickerTarget = null
                },
                onSelect = { station ->
                    if (isFrom) onSelectFrom(station) else onSelectTo(station)
                    if (sheets.pickerTarget == target) sheets.pickerTarget = null
                },
                onDismiss = { if (sheets.pickerTarget == target) sheets.pickerTarget = null },
                origin = sheets.pickerOrigin ?: sheets.dockRect,
                originKey = if (sheets.pickerOrigin != null) sheets.pickerOriginKey else null,
                originCornerRadius = sheets.pickerOriginCornerRadius,
                sourceHandoff = sheets.pickerSourceHandoff,
            )
        }
    }
}
