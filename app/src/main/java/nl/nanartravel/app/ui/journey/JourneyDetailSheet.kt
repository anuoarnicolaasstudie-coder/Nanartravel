package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.nanarScreenCanvas
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidEdgeBlur
import nl.nanartravel.app.ui.kit.LiquidPage
import nl.nanartravel.app.ui.kit.LiquidPopover
import nl.nanartravel.app.ui.kit.LiquidPopoverPlacement
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.LocalSheetLiquid
import nl.nanartravel.app.ui.kit.rememberLiquidPopoverHostState
import nl.nanartravel.app.ui.liquid.LocalLiquidLight
import nl.nanartravel.app.ui.liquid.liquefiable
import nl.nanartravel.app.ui.liquid.rememberLiquidState
import nl.nanartravel.app.ui.map.LiveVehicleMarker
import nl.nanartravel.app.ui.map.liveVehiclesOf
import nl.nanartravel.app.ui.map.tracksLiveTrains
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.trips.JourneyTripControls

private const val LIVE_VEHICLE_REFRESH_MS = 15_000L

private data class JourneyMapRequest(val legIndex: Int?, val origin: Rect? = null)

@Composable
fun JourneyDetailSheet(
    journey: Journey,
    onDismiss: () -> Unit,
    tripControls: JourneyTripControls = JourneyTripControls(),
    onReplanFrom: ((Station) -> Unit)? = null,
    origin: Rect? = null,
    originKey: Any? = null,
    sourceHandoff: Boolean = originKey != null,
    initialExpandedLegIndex: Int? = null,
    journeys: List<Journey> = listOf(journey),
    onSelectJourney: ((Journey) -> Unit)? = null,
) {
    val s = currentStrings
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val pageJourneys = remember(journeys, journey) {
        if (journeys.any { it.id == journey.id }) journeys else listOf(journey)
    }
    val initialIndex = remember(pageJourneys) {
        pageJourneys.indexOfFirst { it.id == journey.id }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialIndex) { pageJourneys.size }
    var previousSettled by remember(pageJourneys) { mutableIntStateOf(initialIndex) }
    var previousReported by remember(pageJourneys) { mutableIntStateOf(initialIndex) }
    LaunchedEffect(journey.id, pageJourneys) {
        val target = pageJourneys.indexOfFirst { it.id == journey.id }
        if (target >= 0 && target != pagerState.currentPage && target != pagerState.targetPage) {
            previousSettled = target
            previousReported = target
            pagerState.scrollToPage(target)
        }
    }
    LaunchedEffect(pagerState, pageJourneys) {
        snapshotFlow { pagerState.targetPage }.collect { page ->
            if (page != previousReported && page in pageJourneys.indices) {
                previousReported = page
                onSelectJourney?.invoke(pageJourneys[page])
            }
        }
    }
    LaunchedEffect(pagerState, pageJourneys) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (page != previousSettled && page in pageJourneys.indices) {
                previousSettled = page
                envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
            }
        }
    }
    val activeBase = pageJourneys.getOrElse(pagerState.currentPage) { journey }
    val running = tripControls.activeJourney
    val refreshedById = remember { mutableStateMapOf<String, Journey>() }
    val shown = running?.takeIf { it.id == activeBase.id } ?: refreshedById[activeBase.id] ?: activeBase
    var refreshing by remember { mutableStateOf(false) }
    val onRefresh: (() -> Unit)? = remember(tripControls.refreshJourney, shown, scope) {
        tripControls.refreshJourney?.let { fetch ->
            {
                if (!refreshing) {
                    val target = shown
                    scope.launch {
                        refreshing = true
                        try {
                            fetch(target)?.let { refreshedById[target.id] = it }
                        } finally {
                            refreshing = false
                        }
                    }
                }
            }
        }
    }
    val trip = tripControls.tripFor(shown)
    var reminderPanelOpen by remember { mutableStateOf(false) }
    var reminderAnchor by remember { mutableStateOf<Rect?>(null) }
    var mapRequest by remember { mutableStateOf<JourneyMapRequest?>(null) }
    var liveNow by remember { mutableStateOf(LocalDateTime.now()) }

    val mapJourney by produceState(
        initialValue = shown,
        key1 = shown,
        key2 = tripControls.loadLegShape,
        key3 = tripControls.loadTrainComposition,
    ) {
        value = shown
        val loadShape = tripControls.loadLegShape
        val loadComp = tripControls.loadTrainComposition
        val needsWork = shown.legs.any { leg ->
            leg.trainNumber != null && (
                (loadShape != null && leg.shape.isEmpty()) ||
                    (loadComp != null && leg.trainType == null)
                )
        }
        if (!needsWork) return@produceState
        value = shown.copy(
            legs = shown.legs.map { leg ->
                val number = leg.trainNumber ?: return@map leg
                val shape = if (loadShape != null && leg.shape.isEmpty()) loadShape(leg).orEmpty() else leg.shape
                val trainType = if (loadComp != null && leg.trainType == null) {
                    loadComp(number)?.units?.firstOrNull()?.type
                } else {
                    leg.trainType
                }
                leg.copy(shape = shape, trainType = trainType)
            },
        )
    }
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val liveVehicles by produceState(
        initialValue = emptyList<LiveVehicleMarker>(),
        key1 = mapJourney,
        key2 = tripControls.loadVehicles,
        key3 = lowPower,
    ) {
        val intervalMs = if (lowPower) LIVE_VEHICLE_REFRESH_MS * 2 else LIVE_VEHICLE_REFRESH_MS
        while (true) {
            val now = LocalDateTime.now()
            if (Duration.between(liveNow, now).abs().seconds >= 5L) liveNow = now
            val fixes = tripControls.loadVehicles
                ?.takeIf { tracksLiveTrains(shown, now) }
                ?.invoke()
                .orEmpty()
            value = liveVehiclesOf(mapJourney, now, fixes)
            if (now.isAfter(shown.arrival)) break
            delay(intervalMs)
        }
    }
    val livePositions = remember(liveVehicles) { liveVehicles.map { it.position } }
    val snapMotion = shouldSnapMotion()

    val reminderPopoverState = rememberLiquidPopoverHostState()

    LiquidPage(
        onDismissRequest = onDismiss,
        paneTitle = s.stepByStepTitle,
        origin = origin,
        originKey = originKey,
        sourceHandoff = sourceHandoff,
        hasPlatformMap = false,
    ) {
        val dismissPage = LocalLiquidSheetDismiss.current
        val pageLiquid = rememberLiquidState()
        val safeArea = WindowInsets.safeDrawing.asPaddingValues()
        val density = LocalDensity.current
        val liquidLight = LocalLiquidLight.current
        var topBarPx by remember { mutableIntStateOf(0) }
        var footerActionPx by remember { mutableIntStateOf(0) }
        val activeScrollPx = remember { mutableIntStateOf(0) }
        DisposableEffect(liquidLight, pagerState) {
            val prev = liquidLight.scrollSource
            val source = { activeScrollPx.intValue.toFloat() + pagerState.currentPageOffsetFraction * 300f }
            liquidLight.scrollSource = source
            onDispose { if (liquidLight.scrollSource === source) liquidLight.scrollSource = prev }
        }
        val scrollTick = remember(pagerState) {
            {
                activeScrollPx.intValue +
                    pagerState.currentPage * 100_000 +
                    (pagerState.currentPageOffsetFraction * 1000f).toInt()
            }
        }
        val topBarDp = if (topBarPx > 0) {
            with(density) { topBarPx.toDp() }
        } else {
            safeArea.calculateTopPadding() + if (pageJourneys.size > 1) 104.dp else 56.dp
        }
        val footerClearanceDp = safeArea.calculateBottomPadding() +
            (if (footerActionPx > 0) with(density) { footerActionPx.toDp() } else 56.dp) + 20.dp

        val onScrollOffset: (Int) -> Unit = remember { { activeScrollPx.intValue = it } }
        val onOpenMap: (Int?, Rect?) -> Unit = remember {
            { legIdx, bounds ->
                reminderPanelOpen = false
                mapRequest = JourneyMapRequest(legIdx, bounds)
            }
        }
        val onSelectPage: (Int) -> Unit = remember(pageJourneys, pagerState, snapMotion, scope, envelope, haptics, onSelectJourney) {
            { page ->
                if (page in pageJourneys.indices && page != pagerState.currentPage) {
                    previousReported = page
                    onSelectJourney?.invoke(pageJourneys[page])
                    envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
                    scope.launch {
                        if (snapMotion) pagerState.scrollToPage(page) else pagerState.animateScrollToPage(page)
                    }
                }
            }
        }
        val onToggleReminderPanel: (Rect?) -> Unit = remember {
            { bounds ->
                if (bounds != null) reminderAnchor = bounds
                reminderPanelOpen = !reminderPanelOpen
            }
        }
        val onDismissReminder: () -> Unit = remember { { reminderPanelOpen = false } }
        val onActionRowHeight: (Int) -> Unit = remember { { if (footerActionPx != it) footerActionPx = it } }
        val pageOffsetFraction: () -> Float = remember(pagerState) { { pagerState.currentPageOffsetFraction } }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquefiable(pageLiquid)
                    .nanarScreenCanvas(),
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 0,
                    key = { pageJourneys[it].id },
                    modifier = Modifier.fillMaxSize(),
                ) { pageIndex ->
                    val base = pageJourneys[pageIndex]
                    val pageShown = running?.takeIf { it.id == base.id } ?: refreshedById[base.id] ?: base
                    val activeMap = if (base.id == shown.id) mapJourney else pageShown
                    JourneyPlanContent(
                        shown = pageShown,
                        mapJourney = activeMap,
                        liveNow = liveNow,
                        livePositions = if (base.id == shown.id) livePositions else emptyList(),
                        liveVehicles = if (base.id == shown.id) liveVehicles else emptyList(),
                        tripControls = tripControls,
                        initialExpandedLegIndex = if (base.id == journey.id) initialExpandedLegIndex else null,
                        topContentPadding = topBarDp + 12.dp,
                        bottomContentPadding = footerClearanceDp + 12.dp,
                        isCurrentPage = pageIndex == pagerState.currentPage,
                        onScrollOffset = onScrollOffset,
                        onClose = dismissPage,
                        onOpenMap = onOpenMap,
                        onReplanFrom = onReplanFrom,
                    )
                }
            }
            LiquidEdgeBlur(
                tabLiquid = pageLiquid,
                fromTop = true,
                blurRadius = 16.dp,
                veilAlpha = 0.36f,
                scrollTick = scrollTick,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topBarDp + 18.dp),
            )
            JourneyPageTopBar(
                journey = shown,
                journeys = pageJourneys,
                currentPage = pagerState.currentPage,
                onSelectPage = onSelectPage,
                onClose = dismissPage,
                pageOffsetFraction = pageOffsetFraction,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .onSizeChanged { if (topBarPx != it.height) topBarPx = it.height },
            )
            LiquidEdgeBlur(
                tabLiquid = pageLiquid,
                fromTop = false,
                blurRadius = 10.dp,
                veilAlpha = 0.14f,
                scrollTick = scrollTick,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(safeArea.calculateBottomPadding() + 28.dp),
            )
            CompositionLocalProvider(LocalSheetLiquid provides pageLiquid) {
                JourneyFooter(
                    journey = mapJourney,
                    trip = trip,
                    tripControls = tripControls,
                    reminderPanelOpen = reminderPanelOpen,
                    onToggleReminderPanel = onToggleReminderPanel,
                    popoverState = reminderPopoverState,
                    now = liveNow,
                    refreshing = refreshing,
                    onRefresh = onRefresh,
                    onActionRowHeight = onActionRowHeight,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                )
            }
            val c = NanarDesign.colors
            val isUpcoming = remember(mapJourney.id, mapJourney.arrival, liveNow) { mapJourney.arrival.isAfter(liveNow) }
            LiquidPopover(
                visible = reminderPanelOpen,
                anchorBounds = reminderAnchor,
                onDismissRequest = onDismissReminder,
                liquidState = pageLiquid,
                placement = LiquidPopoverPlacement.MorphAbove,
                anchorGap = 0.dp,
                sourceTint = c.dockTint,
                sourceFallbackTint = c.dockFallback,
                paneTitle = s.reminderTitle,
                sourceHandoff = true,
                hostState = reminderPopoverState,
                sourceContent = {
                    JourneyFooterCapsuleSourceGhost(
                        upcoming = isUpcoming,
                        showRefresh = onRefresh != null,
                        saved = trip != null,
                        hasReminder = trip?.reminderMinutes != null,
                        bellHighlighted = reminderPanelOpen,
                    )
                },
            ) {
                JourneyReminderPanelContent(
                    journey = mapJourney,
                    trip = trip,
                    controls = tripControls,
                    now = liveNow,
                    onClose = onDismissReminder,
                )
            }
        }
    }
    mapRequest?.let { request ->
        JourneyMapPage(
            journey = mapJourney,
            initialLegIndex = request.legIndex,
            onDismiss = { mapRequest = null },
            livePositions = livePositions,
            liveVehicles = liveVehicles,
            origin = request.origin,
        )
    }
}

@Composable
private fun JourneyPlanContent(
    shown: Journey,
    mapJourney: Journey,
    liveNow: LocalDateTime,
    livePositions: List<nl.nanartravel.app.data.model.GeoPoint>,
    liveVehicles: List<LiveVehicleMarker>,
    tripControls: JourneyTripControls,
    initialExpandedLegIndex: Int?,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    isCurrentPage: Boolean,
    onScrollOffset: (Int) -> Unit,
    onClose: () -> Unit,
    onOpenMap: (Int?, Rect?) -> Unit,
    onReplanFrom: ((Station) -> Unit)?,
) {
    val s = currentStrings
    val rows = remember(shown) { timelineRowsOf(shown) }
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollState, isCurrentPage) {
        if (isCurrentPage) snapshotFlow { scrollState.value }.collect(onScrollOffset)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 12.dp, end = 12.dp, top = topContentPadding, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        JourneySheetHeader(journey = shown, onClose = onClose, showRouteBar = false)
        shown.disruptions.forEach { disruption ->
            InlineJourneyDisruptionCard(disruption = disruption)
        }
        if (rows.isNotEmpty()) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    rows.forEach { row ->
                        when (row) {
                            is TimelineRow.Stop -> StopRowView(row = row)
                            is TimelineRow.Ride -> RideRowView(
                                row = row,
                                now = liveNow,
                                loadTrainComposition = tripControls.loadTrainComposition,
                                initiallyExpanded = initialExpandedLegIndex == row.legIndex,
                            )
                            is TimelineRow.Walk -> WalkRowView(
                                row = row,
                                loadStationFacilities = tripControls.loadStationFacilities,
                                onShowRoute = row.legIndex?.takeIf { row.showRouteOnMap }?.let { idx ->
                                    { bounds -> onOpenMap(idx, bounds) }
                                },
                                onReplanFrom = onReplanFrom,
                            )
                            is TimelineRow.StationTransfer -> StationTransferRowView(
                                row = row,
                                onReplanFrom = onReplanFrom,
                            )
                        }
                    }
                }
            }
        }
        val context = LocalContext.current
        val onShare = remember(context, shown, s) { { shareJourney(context, shown, s) } }
        val onAddCalendar = remember(context, shown, s) { { addJourneyToCalendar(context, shown, s) } }
        val onExpandMap: (Rect?) -> Unit = remember(onOpenMap) { { bounds -> onOpenMap(null, bounds) } }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidButton(
                text = s.shareTrip,
                onClick = onShare,
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
                icon = Icons.Rounded.Share,
                modifier = Modifier.weight(1f),
            )
            LiquidButton(
                text = s.addToCalendar,
                onClick = onAddCalendar,
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
                icon = Icons.Rounded.CalendarToday,
                modifier = Modifier.weight(1f),
            )
        }
        JourneyMapCard(
            journey = mapJourney,
            onExpand = onExpandMap,
            livePositions = livePositions,
            liveVehicles = liveVehicles,
        )
    }
}
