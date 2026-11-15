package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidPage
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.map.LiveVehicleMarker
import nl.nanartravel.app.ui.map.liveVehiclesOf
import nl.nanartravel.app.ui.map.tracksLiveTrains
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.trips.JourneyTripControls

private const val LIVE_VEHICLE_REFRESH_MS = 15_000L

private data class JourneyMapRequest(val legIndex: Int?)

@Composable
fun JourneyDetailSheet(
    journey: Journey,
    onDismiss: () -> Unit,
    tripControls: JourneyTripControls = JourneyTripControls(),
    onReplanFrom: ((Station) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") origin: Rect? = null,
    initialExpandedLegIndex: Int? = null,
    journeys: List<Journey> = listOf(journey),
    onSelectJourney: ((Journey) -> Unit)? = null,
) {
    val c = NanarDesign.colors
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
    LaunchedEffect(journey.id, pageJourneys) {
        val target = pageJourneys.indexOfFirst { it.id == journey.id }
        if (target >= 0 && target != pagerState.currentPage && target != pagerState.targetPage) {
            previousSettled = target
            pagerState.scrollToPage(target)
        }
    }
    LaunchedEffect(pagerState, pageJourneys) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (page != previousSettled && page in pageJourneys.indices) {
                previousSettled = page
                envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
                onSelectJourney?.invoke(pageJourneys[page])
            }
        }
    }
    val activeBase = pageJourneys.getOrElse(pagerState.currentPage) { journey }
    val running = tripControls.activeJourney
    val refreshedById = remember { mutableStateMapOf<String, Journey>() }
    val shown = running?.takeIf { it.id == activeBase.id } ?: refreshedById[activeBase.id] ?: activeBase
    var refreshing by remember { mutableStateOf(false) }
    val onRefresh: (() -> Unit)? = tripControls.refreshJourney?.let { fetch ->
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
    val trip = tripControls.tripFor(shown)
    var reminderPanelOpen by remember { mutableStateOf(false) }
    var mapRequest by remember { mutableStateOf<JourneyMapRequest?>(null) }
    var liveNow by remember { mutableStateOf(LocalDateTime.now()) }

    val mapJourney by produceState(initialValue = shown, key1 = shown, key2 = tripControls.loadLegShape) {
        value = shown
        val load = tripControls.loadLegShape ?: return@produceState
        if (shown.legs.none { it.shape.isEmpty() && it.trainNumber != null }) return@produceState
        value = shown.copy(
            legs = shown.legs.map { leg ->
                if (leg.shape.isEmpty() && leg.trainNumber != null) leg.copy(shape = load(leg).orEmpty()) else leg
            },
        )
    }
    val liveVehicles by produceState(
        initialValue = emptyList<LiveVehicleMarker>(),
        key1 = mapJourney,
        key2 = tripControls.loadVehicles,
    ) {
        while (true) {
            val now = LocalDateTime.now()
            liveNow = now
            val fixes = tripControls.loadVehicles
                ?.takeIf { tracksLiveTrains(shown, now) }
                ?.invoke()
                .orEmpty()
            value = liveVehiclesOf(mapJourney, now, fixes)
            delay(LIVE_VEHICLE_REFRESH_MS)
        }
    }
    val livePositions = remember(liveVehicles) { liveVehicles.map { it.position } }

    LiquidPage(onDismissRequest = onDismiss, paneTitle = s.stepByStepTitle) {
        val dismissPage = LocalLiquidSheetDismiss.current
        Column(modifier = Modifier.fillMaxSize().background(c.canvas)) {
            JourneyPageTopBar(
                journey = shown,
                journeys = pageJourneys,
                currentPage = pagerState.currentPage,
                onSelectPage = { page ->
                    if (page in pageJourneys.indices && page != pagerState.currentPage) {
                        envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
                        scope.launch { pagerState.animateScrollToPage(page) }
                    }
                },
                onClose = dismissPage,
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                        onClose = dismissPage,
                        onOpenMap = { mapRequest = JourneyMapRequest(it) },
                        onReplanFrom = onReplanFrom,
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(Brush.verticalGradient(listOf(c.canvas, Color.Transparent))),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, c.canvas))),
                )
            }
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(c.hairline))
            JourneyFooter(
                journey = shown,
                trip = trip,
                tripControls = tripControls,
                reminderPanelOpen = reminderPanelOpen,
                onToggleReminderPanel = { reminderPanelOpen = !reminderPanelOpen },
                refreshing = refreshing,
                onRefresh = onRefresh,
                modifier = Modifier.background(c.canvas).navigationBarsPadding().padding(top = 6.dp),
            )
        }
    }
    mapRequest?.let { request ->
        JourneyMapPage(
            journey = mapJourney,
            initialLegIndex = request.legIndex,
            onDismiss = { mapRequest = null },
            livePositions = livePositions,
            liveVehicles = liveVehicles,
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
    onClose: () -> Unit,
    onOpenMap: (Int?) -> Unit,
    onReplanFrom: ((Station) -> Unit)?,
) {
    val s = currentStrings
    val rows = remember(shown) { timelineRowsOf(shown) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 12.dp),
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
                                    { onOpenMap(idx) }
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidButton(
                text = s.shareTrip,
                onClick = { shareJourney(context, shown, s) },
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
                icon = Icons.Rounded.Share,
                modifier = Modifier.weight(1f),
            )
            LiquidButton(
                text = s.addToCalendar,
                onClick = { addJourneyToCalendar(context, shown, s) },
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
                icon = Icons.Rounded.CalendarToday,
                modifier = Modifier.weight(1f),
            )
        }
        JourneyMapCard(
            journey = mapJourney,
            onExpand = { onOpenMap(null) },
            livePositions = livePositions,
            liveVehicles = liveVehicles,
        )
    }
}
