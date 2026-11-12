package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.components.OneUiButtonStyle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.Duration
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransferInfo
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.components.CardShape
import nl.nanartravel.app.ui.components.ChipShape
import nl.nanartravel.app.ui.components.CrowdIndicator
import nl.nanartravel.app.ui.components.DelayChip
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.InnerCardShape
import nl.nanartravel.app.ui.components.LocalOneUiSheetDismiss
import nl.nanartravel.app.ui.components.LiquidSheet
import nl.nanartravel.app.ui.components.sheetInsets
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.OneUiProgressBar
import nl.nanartravel.app.ui.components.OneUiRollingText
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.components.PlatformBadge
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.components.frostedCapsule
import nl.nanartravel.app.ui.components.oneUiBouncyClickable
import nl.nanartravel.app.ui.map.NavigateInMapsPill
import nl.nanartravel.app.ui.map.TransitRouteMapCard
import nl.nanartravel.app.ui.map.TransitRouteMapDialog
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.euro
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion
import nl.nanartravel.app.ui.trips.JourneyTripControls
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.util.hhmm

/** How often the live dot moves. Often enough to follow a train, light enough for a feed of every train in the country. */
private const val LIVE_VEHICLE_REFRESH_MS = 15_000L

/** Which part of the journey the full-screen map should show. Null means all of it. */
private data class MapRequest(val legIndex: Int?)

/**
 * The journey's sheet. Its times can be brought up to date with the refresh button, as in 9292, and a trip in progress
 * follows its live notification: what the sheet shows is always the newest of the three.
 */
@Composable
fun JourneyDetailSheet(
    journey: Journey,
    onDismiss: () -> Unit,
    tripControls: JourneyTripControls = JourneyTripControls(),
    /** Plans again from a station, for a connection that can no longer be made. Null hides the option. */
    onReplanFrom: ((Station) -> Unit)? = null,
    /** The route card the sheet grows out of, in root coordinates; null rises from below. */
    origin: androidx.compose.ui.geometry.Rect? = null,
) {
    val s = currentStrings
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var refreshed by remember(journey.id) { mutableStateOf<Journey?>(null) }
    var refreshing by remember(journey.id) { mutableStateOf(false) }
    val running = tripControls.activeJourney?.takeIf { it.id == journey.id }
    val refresh = tripControls.refreshJourney
    JourneyDetailSheetBody(
        journey = running ?: refreshed ?: journey,
        onDismiss = onDismiss,
        tripControls = tripControls,
        onReplanFrom = onReplanFrom,
        origin = origin,
        refreshing = refreshing,
        onRefresh = if (refresh == null) null else {
            {
                if (!refreshing) scope.launch {
                    refreshing = true
                    val live = try { refresh(running ?: refreshed ?: journey) } finally { refreshing = false }
                    if (live != null) refreshed = live
                    haptics.perform(if (live != null) NanarHaptic.Commit else NanarHaptic.Reject)
                    val message = if (live != null) s.tripLive.refreshed(java.time.LocalDateTime.now().hhmm()) else s.tripLive.refreshFailed
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
    )
}

@Composable
private fun JourneyDetailSheetBody(
    journey: Journey,
    onDismiss: () -> Unit,
    tripControls: JourneyTripControls,
    onReplanFrom: ((Station) -> Unit)?,
    origin: androidx.compose.ui.geometry.Rect?,
    refreshing: Boolean,
    onRefresh: (() -> Unit)?,
) {
    val c = Nanar.colors
    val s = currentStrings
    val trip = tripControls.tripFor(journey)
    var reminderPanelOpen by remember(journey.id) { mutableStateOf(trip?.reminderMinutes != null) }
    var mapRequest by remember { mutableStateOf<MapRequest?>(null) }
    // The journey as the map draws it: NS trains come without their track, so it is looked up once the sheet is open.
    // Until it is in (or when NS has none) the map shows straight lines from stop to stop.
    val mapJourney by androidx.compose.runtime.produceState(journey, journey, tripControls.loadLegShape) {
        value = journey
        val load = tripControls.loadLegShape ?: return@produceState
        if (journey.legs.none { it.shape.isEmpty() && it.trainNumber != null }) return@produceState
        value = journey.copy(
            legs = journey.legs.map { leg ->
                if (leg.shape.isEmpty() && leg.trainNumber != null) leg.copy(shape = load(leg).orEmpty()) else leg
            },
        )
    }
    // Real positions only: a train where the feed says it is, any other ride along its path while it is underway.
    // Refreshed while the sheet is open, and the feed is only asked when a train of this journey can be running.
    val liveVehicles by androidx.compose.runtime.produceState(
        initialValue = emptyList<nl.nanartravel.app.ui.map.LiveVehicleMarker>(),
        mapJourney,
        tripControls.loadVehicles,
    ) {
        while (true) {
            val now = java.time.LocalDateTime.now()
            val fixes = tripControls.loadVehicles
                ?.takeIf { nl.nanartravel.app.ui.map.tracksLiveTrains(journey, now) }
                ?.invoke()
                .orEmpty()
            value = nl.nanartravel.app.ui.map.liveVehiclesOf(mapJourney, java.time.LocalDateTime.now(), fixes)
            kotlinx.coroutines.delay(LIVE_VEHICLE_REFRESH_MS)
        }
    }
    val livePositions = remember(liveVehicles) { liveVehicles.map { it.position } }

    // An in-window sheet: the planner behind blurs and shrinks with every pixel it is dragged.
    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = s.stepByStepTitle,
        origin = origin,
        // The actions float at the foot, over the timeline scrolling under them.
        footer = {
            JourneySheetActions(
                journey = journey,
                trip = trip,
                tripControls = tripControls,
                reminderPanelOpen = reminderPanelOpen,
                onToggleReminderPanel = { reminderPanelOpen = !reminderPanelOpen },
                refreshing = refreshing,
                onRefresh = onRefresh,
            )
        },
    ) {
        val dismissSheet = LocalOneUiSheetDismiss.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Takes no more than its content needs, and scrolls under the floating handle and actions.
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.stepByStepTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textSecondary,
                    )
                    Text(
                        text = "${journey.from.shortName} → ${journey.to.shortName}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.textPrimary,
                    )
                }
                // Saving, the reminder and starting the trip are in JourneySheetActions, at the bottom of the sheet.
                OneUiIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = s.close,
                    onClick = dismissSheet,
                    container = c.cardElevated,
                )
            }

            // Summary
            SquircleCard {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OneUiRollingText(
                            text = "${journey.departure.hhmm()} → ${journey.arrival.hhmm()}",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary,
                        )
                        DelayChip(delayMin = journey.maxDelayMin, showOnTime = true)
                    }
                    Text(
                        text = buildString {
                            append(s.duration(journey.durationMin))
                            append(" · ")
                            append(if (journey.transfers == 0) s.directShort else s.transfersShort(journey.transfers))
                            journey.fareCents?.let { cents ->
                                append(" · ")
                                append(s.euro(cents))
                                if (journey.fareIsEstimate) append("*")
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textSecondary,
                    )
                }
            }

            val context = androidx.compose.ui.platform.LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OneUiButton(
                    text = s.shareTrip,
                    onClick = { shareJourney(context, journey, s) },
                    style = OneUiButtonStyle.Tonal,
                    modifier = Modifier.weight(1f),
                )
                OneUiButton(
                    text = s.addToCalendar,
                    onClick = { addJourneyToCalendar(context, journey, s) },
                    style = OneUiButtonStyle.Tonal,
                    modifier = Modifier.weight(1f),
                )
            }

            // Inline NS Disruption / Maintenance warning cards
            journey.disruptions.forEach { disruption ->
                nl.nanartravel.app.ui.components.InlineTripDisruptionCard(
                    disruption = disruption,
                    compact = false,
                )
            }

            // Step-by-step legs and transfer walk timers
            journey.firstMile?.let { leg ->
                val fac by androidx.compose.runtime.produceState<nl.nanartravel.app.data.model.StationFacilities?>(
                    initialValue = null,
                    key1 = leg.to.id,
                    key2 = tripControls.loadStationFacilities,
                ) {
                    value = if (leg.mode == TransitMode.BIKE) tripControls.loadStationFacilities?.invoke(leg.to) else null
                }
                AccessLegCard(
                    leg = leg,
                    onShowRoute = { mapRequest = MapRequest(journey.legs.indexOf(leg)) },
                    ovFietsBikes = fac?.ovFietsBikes,
                )
            }
            val transitLegs = journey.transitLegs
            transitLegs.forEachIndexed { index, leg ->
                TransitLegTimelineCard(
                    leg = leg,
                    loadTrainComposition = tripControls.loadTrainComposition,
                )

                if (index < transitLegs.lastIndex) {
                    val nextLeg = transitLegs[index + 1]
                    val walkLeg = journey.legs.firstOrNull {
                        it.mode == TransitMode.WALK &&
                            it.from.id == leg.to.id
                    }
                    val walkMin = walkLeg?.durationMin?.toInt()?.coerceAtLeast(1)
                        ?: leg.to.transferWalkMinutes
                    val windowMin = Duration.between(leg.actualArrival, nextLeg.actualDeparture).toMinutes()

                    TransferWalkTimerCard(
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
                        // Navigating is only useful when the next stop is somewhere else.
                        navigationTarget = nextLeg.from.location.takeIf { leg.to.id != nextLeg.from.id },
                        onReplan = onReplanFrom?.let { replan -> { replan(leg.to) } },
                    )
                }
            }
            journey.lastMile?.let { leg ->
                val fac by androidx.compose.runtime.produceState<nl.nanartravel.app.data.model.StationFacilities?>(
                    initialValue = null,
                    key1 = leg.from.id,
                    key2 = tripControls.loadStationFacilities,
                ) {
                    value = if (leg.mode == TransitMode.BIKE) tripControls.loadStationFacilities?.invoke(leg.from) else null
                }
                AccessLegCard(
                    leg = leg,
                    onShowRoute = { mapRequest = MapRequest(journey.legs.indexOf(leg)) },
                    ovFietsBikes = fac?.ovFietsBikes,
                )
            }

            // After the itinerary: what to take matters first, where it goes second.
            TransitRouteMapCard(
                journey = mapJourney,
                onExpand = { mapRequest = MapRequest(null) },
                livePositions = livePositions,
                liveVehicles = liveVehicles,
            )
        }

        mapRequest?.let { request ->
            TransitRouteMapDialog(
                journey = mapJourney,
                initialLegIndex = request.legIndex,
                onDismiss = { mapRequest = null },
                livePositions = livePositions,
                liveVehicles = liveVehicles,
            )
        }
    }
}

@Composable
private fun TransitLegTimelineCard(
    leg: JourneyLeg,
    loadTrainComposition: (suspend (String) -> nl.nanartravel.app.data.model.TrainDetails?)? = null,
) {
    val c = Nanar.colors
    val s = currentStrings
    var stopsExpanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (stopsExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "IntermediateStopsChevron",
    )
    val lineColor = leg.brandColor?.let(::Color) ?: c.accent
    val trainDetails by androidx.compose.runtime.produceState<nl.nanartravel.app.data.model.TrainDetails?>(
        initialValue = null,
        key1 = leg.trainNumber,
        key2 = loadTrainComposition,
    ) {
        val number = leg.trainNumber
        value = if (number != null && loadTrainComposition != null) loadTrainComposition(number) else null
    }

    SquircleCard {
        LegHeader(leg)

        Spacer(Modifier.height(10.dp))

        // Crowd and platforms. They wrap rather than squeeze each other on narrow screens.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            CrowdIndicator(level = leg.crowd, showLabel = true)

            // Explicit "Spoor 15 -> Spoor 5" summary
            if (leg.departurePlatform != null && leg.arrivalPlatform != null) {
                val anyChanged = leg.departurePlatformChanged || leg.arrivalPlatformChanged
                val summaryColor = if (anyChanged) c.onAmberContainer else c.textPrimary
                Row(
                    modifier = Modifier
                        .frostedCapsule(if (anyChanged) c.amberContainer else c.cardElevated, ChipShape)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = s.platformLabel(leg.mode, leg.departurePlatform),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = summaryColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = s.toWord,
                        tint = summaryColor,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = s.platformLabel(leg.mode, leg.arrivalPlatform),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = summaryColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        trainDetails?.takeIf { it.carriages != null }?.let { details ->
            Spacer(Modifier.height(12.dp))
            TrainStrip(details = details, accentColor = lineColor)
        }

        Spacer(Modifier.height(14.dp))

        // Vertical timeline with departure, intermediate stops, and arrival (drawn via drawBehind without IntrinsicSize.Min)
        val liveProgress = nl.nanartravel.app.ui.map.legProgressAt(leg, java.time.LocalDateTime.now())
        val arrivalDotColor = c.accent
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val timelineX = 11.dp.toPx()
                    val topNodeY = 6.dp.toPx()
                    val bottomNodeY = (size.height - 6.dp.toPx()).coerceAtLeast(topNodeY)
                    val lineTop = (topNodeY + 6.dp.toPx()).coerceAtMost(bottomNodeY)
                    val lineBottom = (bottomNodeY - 6.dp.toPx()).coerceAtLeast(lineTop)
                    if (liveProgress != null) {
                        val splitY = lineTop + (lineBottom - lineTop) * liveProgress.coerceIn(0.05f, 0.95f)
                        drawLine(
                            color = lineColor,
                            start = Offset(timelineX, lineTop),
                            end = Offset(timelineX, splitY),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = lineColor.copy(alpha = 0.35f),
                            start = Offset(timelineX, splitY),
                            end = Offset(timelineX, lineBottom),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawCircle(color = lineColor.copy(alpha = 0.28f), radius = 8.dp.toPx(), center = Offset(timelineX, splitY))
                        drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = Offset(timelineX, splitY))
                        drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(timelineX, splitY))
                    } else {
                        drawLine(
                            color = lineColor.copy(alpha = 0.65f),
                            start = Offset(timelineX, lineTop),
                            end = Offset(timelineX, lineBottom),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                    drawCircle(color = lineColor, radius = 6.dp.toPx(), center = Offset(timelineX, topNodeY))
                    drawCircle(color = arrivalDotColor, radius = 6.dp.toPx(), center = Offset(timelineX, bottomNodeY))
                }
                .padding(start = 34.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
                // Departure node
                TimelineStopRow(
                    stationName = leg.from.name,
                    plannedTime = leg.plannedDeparture.hhmm(),
                    actualTime = leg.actualDeparture.hhmm(),
                    delayMin = leg.departureDelayMin,
                    mode = leg.mode,
                    platform = leg.departurePlatform,
                    plannedPlatform = leg.plannedDeparturePlatform,
                )

                // Intermediate stops toggle
                if (leg.intermediateStops.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .oneUiBouncyClickable(
                                onClick = { stopsExpanded = !stopsExpanded },
                                shape = InnerCardShape,
                                pressedScale = OneUiMotion.CardPressedScale,
                            )
                            .frostedCapsule(c.cardElevated, InnerCardShape)
                            .semantics { stateDescription = if (stopsExpanded) s.expanded else s.collapsed }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = s.intermediateStopsLabel(
                                    leg.intermediateStops.size,
                                    leg.mode == TransitMode.INTERCITY || leg.mode == TransitMode.SPRINTER,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = c.textSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer { rotationZ = chevronRotation },
                            )
                        }
                        AnimatedVisibility(
                            visible = stopsExpanded,
                            enter = expandVertically(
                                expandFrom = Alignment.Top,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            ) + fadeIn(animationSpec = spring(dampingRatio = 1f, stiffness = 500f)),
                            exit = shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            ) + fadeOut(animationSpec = spring(dampingRatio = 1f, stiffness = 500f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                leg.intermediateStops.forEach { stopName ->
                                    Text(
                                        text = "· $stopName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Arrival node
                TimelineStopRow(
                    stationName = leg.to.name,
                    plannedTime = leg.plannedArrival.hhmm(),
                    actualTime = leg.actualArrival.hhmm(),
                    delayMin = leg.arrivalDelayMin,
                    mode = leg.mode,
                    platform = leg.arrivalPlatform,
                    plannedPlatform = leg.plannedArrivalPlatform,
                )
        }
    }
}

@Composable
private fun TimelineStopRow(
    stationName: String,
    plannedTime: String,
    actualTime: String,
    delayMin: Int,
    mode: TransitMode,
    platform: String?,
    plannedPlatform: String?,
) {
    val c = Nanar.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stationName,
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (delayMin > 0) {
                    Text(
                        text = plannedTime,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textTertiary,
                        textDecoration = TextDecoration.LineThrough,
                    )
                    Text(
                        text = actualTime,
                        style = MaterialTheme.typography.titleSmall,
                        color = c.delayRed,
                        fontWeight = FontWeight.Bold,
                    )
                    DelayChip(delayMin = delayMin)
                } else {
                    Text(
                        text = plannedTime,
                        style = MaterialTheme.typography.titleSmall,
                        color = c.textSecondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (platform != null) {
            PlatformBadge(
                mode = mode,
                platform = platform,
                plannedPlatform = plannedPlatform,
            )
        }
    }
}

/**
 * Visual transfer-walk timer card displayed between transit legs.
 * Shows exact walk minutes vs total transfer window with a progress bar and platform-to-platform guidance.
 */
@Composable
fun TransferWalkTimerCard(
    transfer: TransferInfo,
    modifier: Modifier = Modifier,
    navigationTarget: GeoPoint? = null,
    onReplan: (() -> Unit)? = null,
) {
    val c = Nanar.colors
    val s = currentStrings
    val ratio = (transfer.walkMinutes.toFloat() / transfer.windowMinutes.coerceAtLeast(1L).toFloat())
        .coerceIn(0.1f, 1f)
    val slack = transfer.slackMinutes
    val barColor = when {
        transfer.isMissed || slack <= 1L -> c.delayRed
        slack <= 3L -> c.amber
        else -> c.accent
    }
    val statusLabel = when {
        transfer.isMissed -> s.missedConnection
        slack <= 1L -> s.tightTransfer
        slack <= 3L -> s.smoothTransfer
        else -> s.relaxedTransfer(slack)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(c.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconDisc(
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                tint = c.accent,
                container = c.accentContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${s.transferAtPrefix} ${transfer.station.name}",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                )
                Text(
                    text = s.transferWalkSummary(transfer.walkMinutes, transfer.windowMinutes.coerceAtLeast(0)),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        }

        if (transfer.fromPlatform != null && transfer.toPlatform != null) {
            Row(
                modifier = Modifier
                    .clip(PillShape)
                    .background(c.cardElevated)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = barColor, modifier = Modifier.size(13.dp))
                Text(
                    text = "${s.platformLabel(transfer.fromMode, transfer.fromPlatform)} → " +
                        s.platformLabel(transfer.toMode, transfer.toPlatform),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        OneUiProgressBar(progress = ratio, color = barColor)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = s.walkingTime(transfer.walkMinutes),
                style = MaterialTheme.typography.labelSmall,
                color = barColor,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
            )
        }

        if (transfer.isMissed && onReplan != null) {
            OneUiButton(
                text = s.replanFrom(transfer.station.shortName),
                onClick = onReplan,
                style = OneUiButtonStyle.Amber,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (navigationTarget != null) {
            NavigateInMapsPill(
                target = navigationTarget,
                mode = TransitMode.WALK,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
