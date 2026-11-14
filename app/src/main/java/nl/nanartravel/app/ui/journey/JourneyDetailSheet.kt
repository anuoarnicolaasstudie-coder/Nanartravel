package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.map.LiveVehicleMarker
import nl.nanartravel.app.ui.map.liveVehiclesOf
import nl.nanartravel.app.ui.map.tracksLiveTrains
import nl.nanartravel.app.ui.trips.JourneyTripControls

private const val LIVE_VEHICLE_REFRESH_MS = 15_000L

private data class JourneyMapRequest(val legIndex: Int?)

@Composable
fun JourneyDetailSheet(
    journey: Journey,
    onDismiss: () -> Unit,
    tripControls: JourneyTripControls = JourneyTripControls(),
    onReplanFrom: ((Station) -> Unit)? = null,
    origin: Rect? = null,
    initialExpandedLegIndex: Int? = null,
) {
    val s = currentStrings
    val scope = rememberCoroutineScope()
    val running = tripControls.activeJourney
    var refreshed by remember(journey) { mutableStateOf<Journey?>(null) }
    val shown = running?.takeIf { it.id == journey.id } ?: refreshed ?: journey
    var refreshing by remember { mutableStateOf(false) }
    val onRefresh: (() -> Unit)? = tripControls.refreshJourney?.let { fetch ->
        {
            if (!refreshing) {
                scope.launch {
                    refreshing = true
                    try {
                        fetch(shown)?.let { refreshed = it }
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

    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = s.stepByStepTitle,
        origin = origin,
        footer = {
            JourneyFooter(
                journey = shown,
                trip = trip,
                tripControls = tripControls,
                reminderPanelOpen = reminderPanelOpen,
                onToggleReminderPanel = { reminderPanelOpen = !reminderPanelOpen },
                refreshing = refreshing,
                onRefresh = onRefresh,
            )
        },
    ) {
        val dismissSheet = LocalLiquidSheetDismiss.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            JourneySheetHeader(journey = shown, onClose = dismissSheet)
            shown.disruptions.forEach { disruption ->
                InlineJourneyDisruptionCard(disruption = disruption)
            }
            val rows = remember(shown) { timelineRowsOf(shown) }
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
                                        { mapRequest = JourneyMapRequest(idx) }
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
                onExpand = { mapRequest = JourneyMapRequest(null) },
                livePositions = livePositions,
                liveVehicles = liveVehicles,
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
