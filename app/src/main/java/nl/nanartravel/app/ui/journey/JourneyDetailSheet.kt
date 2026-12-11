package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.design.CardShape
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
import nl.nanartravel.app.ui.kit.LiquidSnackbar
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.LocalSheetLiquid
import nl.nanartravel.app.ui.kit.rememberLiquidPopoverHostState
import nl.nanartravel.app.ui.kit.rememberLiquidSnackbarState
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
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.pokeClockRefresh

private const val LIVE_VEHICLE_REFRESH_MS = 15_000L
private const val AUTO_REFRESH_MS = 45_000L
private const val AUTO_REFRESH_LOW_POWER_MS = 90_000L

private data class JourneyMapRequest(val legIndex: Int?, val origin: Rect? = null)

internal data class RefreshedJourneyEntry(
    val refreshed: Journey,
    val baseAtRefresh: Journey,
)

internal fun resolveDisplayedJourney(
    base: Journey,
    running: Journey?,
    refreshedEntry: RefreshedJourneyEntry?,
): Journey = when {
    running != null && running.id == base.id -> running
    refreshedEntry != null && refreshedEntry.baseAtRefresh == base -> refreshedEntry.refreshed
    else -> base
}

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
    journeyOptions: JourneyOptions = JourneyOptions.Default,
    onRefreshList: (() -> Unit)? = null,
    onReplanFromCurrentLocation: ((Station) -> Unit)? = null,
) {
    val s = currentStrings
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val pageJourneys = remember(journeys, journey) {
        val distinct = journeys.distinctBy { it.id }
        if (distinct.any { it.id == journey.id }) distinct else listOf(journey)
    }
    val pageIds = remember(pageJourneys) { pageJourneys.map { it.id } }
    val initialIndex = remember {
        pageJourneys.indexOfFirst { it.id == journey.id }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialIndex) { pageJourneys.size }
    var previousSettled by remember { mutableIntStateOf(initialIndex) }
    var previousReported by remember { mutableIntStateOf(initialIndex) }
    var syncedPageIds by remember { mutableStateOf(pageIds) }
    var syncingPage by remember { mutableStateOf(false) }

    LaunchedEffect(journey.id, pageIds) {
        val target = pageIds.indexOf(journey.id)
        val listChanged = syncedPageIds != pageIds
        if (target >= 0) {
            syncingPage = true
            try {
                previousSettled = target
                previousReported = target
                val needsScroll = if (listChanged) {
                    target != pagerState.currentPage
                } else {
                    target != pagerState.currentPage && target != pagerState.targetPage
                }
                if (needsScroll) pagerState.scrollToPage(target)
            } finally {
                syncedPageIds = pageIds
                syncingPage = false
            }
        } else {
            syncedPageIds = pageIds
        }
    }
    LaunchedEffect(pagerState, pageJourneys) {
        snapshotFlow { pagerState.targetPage }.collect { page ->
            if (syncingPage || syncedPageIds != pageIds) return@collect
            if (page != previousReported && page in pageJourneys.indices) {
                previousReported = page
                onSelectJourney?.invoke(pageJourneys[page])
            }
        }
    }
    LaunchedEffect(pagerState, pageJourneys) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (syncingPage || syncedPageIds != pageIds) return@collect
            if (page != previousSettled && page in pageJourneys.indices) {
                previousSettled = page
                envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
            }
        }
    }
    val activeBase = pageJourneys.getOrElse(pagerState.currentPage) { journey }
    val running = tripControls.activeJourney
    val refreshedById = remember { mutableStateMapOf<String, RefreshedJourneyEntry>() }
    val effectivePageJourneys = pageJourneys.map { base ->
        resolveDisplayedJourney(base, running, refreshedById[base.id])
    }
    val shown = resolveDisplayedJourney(activeBase, running, refreshedById[activeBase.id])
    val currentShown by rememberUpdatedState(shown)
    val currentActiveBase by rememberUpdatedState(activeBase)
    val pageSnackbar = rememberLiquidSnackbarState()
    var refreshing by remember { mutableStateOf(false) }
    var liveNow by remember { mutableStateOf(nlNow()) }
    val onRefresh: (() -> Unit)? = remember(tripControls.refreshJourney, shown, activeBase, journeyOptions, onRefreshList, scope, s) {
        tripControls.refreshJourney?.let { fetch ->
            {
                if (!refreshing) {
                    val target = shown
                    val baseSnapshot = activeBase
                    scope.launch {
                        refreshing = true
                        pokeClockRefresh()
                        liveNow = nlNow()
                        try {
                            val updated = fetch(target, journeyOptions)
                            onRefreshList?.invoke()
                            val finishedNow = nlNow()
                            liveNow = finishedNow
                            if (updated != null) {
                                refreshedById[target.id] = RefreshedJourneyEntry(updated, baseSnapshot)
                                val departed = updated.isDeparted(finishedNow)
                                pageSnackbar.show(
                                    message = if (departed) s.alreadyDepartedLabel else s.liveTimesUpdated,
                                    isError = departed,
                                )
                            } else {
                                val departed = target.isDeparted(finishedNow)
                                pageSnackbar.show(
                                    message = if (departed) s.alreadyDepartedLabel else s.refreshFailedShort,
                                    isError = true,
                                )
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            onRefreshList?.invoke()
                            pageSnackbar.show(s.refreshFailedShort, isError = true)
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
    LaunchedEffect(shown.id, tripControls.refreshJourney, journeyOptions, lowPower) {
        val fetch = tripControls.refreshJourney ?: return@LaunchedEffect
        val intervalMs = if (lowPower) AUTO_REFRESH_LOW_POWER_MS else AUTO_REFRESH_MS
        while (true) {
            delay(intervalMs)
            val now = nlNow()
            liveNow = now
            val target = currentShown
            val baseSnapshot = currentActiveBase
            if (now.isAfter(target.arrival)) break
            if (refreshing) continue
            try {
                fetch(target, journeyOptions)?.let { updated ->
                    refreshedById[target.id] = RefreshedJourneyEntry(updated, baseSnapshot)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent background refresh; manual refresh surfaces errors.
            }
        }
    }
    val liveVehicles by produceState(
        initialValue = emptyList<LiveVehicleMarker>(),
        key1 = mapJourney,
        key2 = tripControls.loadVehicles,
        key3 = lowPower,
    ) {
        val intervalMs = if (lowPower) LIVE_VEHICLE_REFRESH_MS * 2 else LIVE_VEHICLE_REFRESH_MS
        while (true) {
            val now = nlNow()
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
                    val pageShown = effectivePageJourneys.getOrElse(pageIndex) { base }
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
                        onReplanFromCurrentLocation = onReplanFromCurrentLocation,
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
                journeys = effectivePageJourneys,
                currentPage = pagerState.currentPage,
                onSelectPage = onSelectPage,
                onClose = dismissPage,
                pageOffsetFraction = pageOffsetFraction,
                now = liveNow,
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
            LiquidSnackbar(
                state = pageSnackbar,
                liquidState = if (reminderPanelOpen) null else pageLiquid,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = footerClearanceDp),
            )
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
    onReplanFromCurrentLocation: ((Station) -> Unit)?,
) {
    val s = currentStrings
    val rows = remember(shown) { timelineRowsOf(shown) }
    val scrollState = rememberScrollState()
    val isDeparted = remember(shown, liveNow) { shown.isDeparted(liveNow) }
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
        JourneySheetHeader(journey = shown, onClose = onClose, showRouteBar = false, now = liveNow)
        if (isDeparted) {
            DepartedJourneyNoticeCard(
                onReplanFromHere = onReplanFromCurrentLocation?.let { replan ->
                    {
                        onClose()
                        replan(shown.to)
                    }
                },
            )
        }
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
        if (!isDeparted && onReplanFromCurrentLocation != null) {
            LiquidButton(
                text = s.replanFromHere,
                onClick = {
                    onClose()
                    onReplanFromCurrentLocation(shown.to)
                },
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
                icon = Icons.Rounded.MyLocation,
                modifier = Modifier.fillMaxWidth(),
            )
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
        )
    }
}

@Composable
private fun DepartedJourneyNoticeCard(
    onReplanFromHere: (() -> Unit)?,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(c.delayRedContainer)
            .border(1.dp, c.delayRed.copy(alpha = 0.35f), CardShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = c.delayRed,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = s.departedDetailNotice,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = c.onDelayRedContainer,
                modifier = Modifier.weight(1f),
            )
        }
        if (onReplanFromHere != null) {
            LiquidButton(
                text = s.replanFromHere,
                onClick = onReplanFromHere,
                style = LiquidButtonStyle.Ink,
                size = LiquidButtonSize.S,
                icon = Icons.Rounded.MyLocation,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
