package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.StationFacilities
import nl.nanartravel.app.data.model.TransferInfo
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.euro
import nl.nanartravel.app.ui.kit.DelayChip
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.map.LiveVehicleMarker
import nl.nanartravel.app.ui.map.liveVehiclesOf
import nl.nanartravel.app.ui.map.tracksLiveTrains
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.util.hhmm

private const val LIVE_VEHICLE_REFRESH_MS = 15_000L

private data class JourneyMapRequest(val legIndex: Int?)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JourneyDetailSheet(
    journey: Journey,
    onDismiss: () -> Unit,
    tripControls: JourneyTripControls = JourneyTripControls(),
    onReplanFrom: ((Station) -> Unit)? = null,
    origin: Rect? = null,
) {
    val c = NanarDesign.colors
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
            val fixes = tripControls.loadVehicles
                ?.takeIf { tracksLiveTrains(shown, now) }
                ?.invoke()
                .orEmpty()
            value = liveVehiclesOf(mapJourney, LocalDateTime.now(), fixes)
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.stepByStepTitle, style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                    Text("${shown.from.shortName} → ${shown.to.shortName}", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                }
                LiquidIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = s.close,
                    onClick = dismissSheet,
                )
            }
            LiquidCard(modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JourneyRollingText(
                            text = "${shown.departure.hhmm()} → ${shown.arrival.hhmm()}",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary,
                        )
                        DelayChip(delayMin = shown.maxDelayMin, showOnTime = true)
                    }
                    Text(
                        text = buildString {
                            append(s.duration(shown.durationMin))
                            append(" · ")
                            append(if (shown.transfers == 0) s.directShort else s.transfersShort(shown.transfers))
                            shown.fareCents?.let { cents ->
                                append(" · ")
                                append(s.euro(cents))
                                if (shown.fareIsEstimate) append("*")
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textSecondary,
                    )
                }
            }
            val context = LocalContext.current
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidButton(
                    text = s.shareTrip,
                    onClick = { shareJourney(context, shown, s) },
                    style = LiquidButtonStyle.Glass,
                    icon = Icons.Rounded.Share,
                    modifier = Modifier.weight(1f),
                )
                LiquidButton(
                    text = s.addToCalendar,
                    onClick = { addJourneyToCalendar(context, shown, s) },
                    style = LiquidButtonStyle.Glass,
                    icon = Icons.Rounded.CalendarToday,
                    modifier = Modifier.weight(1f),
                )
            }
            shown.disruptions.forEach { disruption ->
                InlineJourneyDisruptionCard(disruption = disruption)
            }
            shown.firstMile?.let { leg ->
                val fac by produceState<StationFacilities?>(null, leg.to.id, tripControls.loadStationFacilities) {
                    value = if (leg.mode == TransitMode.BIKE) tripControls.loadStationFacilities?.invoke(leg.to) else null
                }
                JourneyAccessLegCard(
                    leg = leg,
                    onShowRoute = { mapRequest = JourneyMapRequest(shown.legs.indexOf(leg)) },
                    ovFietsBikes = fac?.ovFietsBikes,
                )
            }
            val transitLegs = shown.transitLegs
            transitLegs.forEachIndexed { index, leg ->
                TransitLegCard(leg = leg, loadTrainComposition = tripControls.loadTrainComposition)
                if (index < transitLegs.lastIndex) {
                    val nextLeg = transitLegs[index + 1]
                    val walkLeg = shown.legs.firstOrNull { it.mode == TransitMode.WALK && it.from.id == leg.to.id }
                    val walkMin = walkLeg?.durationMin?.toInt()?.coerceAtLeast(1) ?: leg.to.transferWalkMinutes
                    val windowMin = Duration.between(leg.actualArrival, nextLeg.actualDeparture).toMinutes()
                    TransferWalkCard(
                        transfer = TransferInfo(
                            station = leg.to,
                            walkMinutes = walkMin,
                            windowMinutes = windowMin,
                            fromPlatform = leg.arrivalPlatform,
                            toPlatform = nextLeg.departurePlatform,
                            fromMode = leg.mode,
                            toMode = nextLeg.mode,
                            connectionMissed = nextLeg.connectionMissed,
                        ),
                        navigationTarget = nextLeg.from.location.takeIf { leg.to.id != nextLeg.from.id },
                        onReplan = onReplanFrom?.let { replan -> { replan(leg.to) } },
                    )
                }
            }
            shown.lastMile?.let { leg ->
                val fac by produceState<StationFacilities?>(null, leg.from.id, tripControls.loadStationFacilities) {
                    value = if (leg.mode == TransitMode.BIKE) tripControls.loadStationFacilities?.invoke(leg.from) else null
                }
                JourneyAccessLegCard(
                    leg = leg,
                    onShowRoute = { mapRequest = JourneyMapRequest(shown.legs.indexOf(leg)) },
                    ovFietsBikes = fac?.ovFietsBikes,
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
