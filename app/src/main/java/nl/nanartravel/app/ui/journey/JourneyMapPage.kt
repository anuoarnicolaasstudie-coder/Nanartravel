package nl.nanartravel.app.ui.journey

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.legName
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidPage
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.modeIcon
import nl.nanartravel.app.ui.map.LiveVehicleMarker
import nl.nanartravel.app.ui.map.MapViewMode
import nl.nanartravel.app.ui.map.TransitRouteMap
import nl.nanartravel.app.ui.map.routeSegments
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.util.hhmm

private val LegStripHeight = 160.dp
private val FoldedStripHeight = 88.dp
private val FoldDistance = 36.dp
private const val FOLD_VELOCITY = 900f

@Composable
fun JourneyMapPage(
    journey: Journey,
    initialLegIndex: Int?,
    onDismiss: () -> Unit,
    livePositions: List<GeoPoint> = emptyList(),
    liveVehicles: List<LiveVehicleMarker> = emptyList(),
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val segments = remember(journey) { routeSegments(journey) }
    var focusedLeg by remember { mutableStateOf(initialLegIndex) }
    var viewMode by remember { mutableStateOf(MapViewMode.OVERVIEW_2D) }
    var stripFolded by rememberSaveable { mutableStateOf(false) }
    val stripState = rememberLazyListState()
    val safeArea = WindowInsets.safeDrawing.asPaddingValues()
    // GoogleMap draws outside Compose so backdrop blur cannot sample it; use opaque tinted solids.
    val solidSurface = if (c.isDark) Color(0xFF141418) else Color(0xFFF6F6F9)

    LaunchedEffect(focusedLeg) {
        val index = focusedLeg ?: return@LaunchedEffect
        if (index in journey.legs.indices) stripState.animateScrollToItem(index)
    }

    LiquidPage(onDismissRequest = onDismiss, paneTitle = s.mapTitle) {
        val dismiss = LocalLiquidSheetDismiss.current
        Box(modifier = Modifier.fillMaxSize()) {
            if (segments.isNotEmpty()) {
                TransitRouteMap(
                    segments = segments,
                    modifier = Modifier.fillMaxSize(),
                    interactive = true,
                    focusedLegIndex = focusedLeg,
                    livePositions = livePositions,
                    liveVehicles = liveVehicles,
                    viewMode = viewMode,
                    contentPadding = PaddingValues(
                        top = safeArea.calculateTopPadding() + 16.dp,
                        bottom = safeArea.calculateBottomPadding() +
                            if (stripFolded) FoldedStripHeight else LegStripHeight,
                    ),
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
                    .legStripFold(stripFolded) { stripFolded = it },
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LegStripHandle(stripFolded, solidSurface) { stripFolded = !stripFolded }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LiquidIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = s.back,
                        onClick = dismiss,
                        glass = false,
                        liquidState = null,
                        modifier = Modifier
                            .clip(Capsule)
                            .background(solidSurface, Capsule)
                            .border(0.75.dp, c.hairline, Capsule),
                    )
                    LiquidSegmented(
                        options = MapViewMode.entries,
                        selected = viewMode,
                        label = { if (it == MapViewMode.CHASE_3D) s.mapChase3d else s.mapOverview2d },
                        onSelect = { viewMode = it },
                        liquidState = null,
                        modifier = Modifier
                            .weight(1f)
                            .clip(Capsule)
                            .background(solidSurface, Capsule)
                            .border(0.75.dp, c.hairline, Capsule),
                    )
                }
                FoldingLegs(folded = stripFolded) {
                    LazyRow(
                        state = stripState,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = journey.legs,
                            key = { index, leg -> "$index-${leg.tripId}" },
                            contentType = { _, _ -> "leg" },
                        ) { index, leg ->
                            RouteLegCard(
                                leg = leg,
                                focused = focusedLeg == index,
                                solidSurface = solidSurface,
                                onClick = { focusedLeg = index },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteLegCard(
    leg: JourneyLeg,
    focused: Boolean,
    solidSurface: Color,
    onClick: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val target = leg.to.location
    LiquidCard(
        onClick = onClick,
        color = if (focused) solidSurface else solidSurface.copy(alpha = 0.94f),
        modifier = Modifier
            .width(272.dp)
            .then(if (focused) Modifier.border(1.25.dp, c.signal, nl.nanartravel.app.ui.design.CardShape) else Modifier),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(modeIcon(leg.mode), contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${leg.actualDeparture.hhmm()} → ${leg.actualArrival.hhmm()} · ${s.duration(leg.durationMin)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${s.legName(leg)} · ${leg.from.shortName} → ${leg.to.shortName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!leg.isTransit && target != null && leg.from.location != target) {
            NavigateInMapsButton(
                target = target,
                mode = leg.mode,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun LegStripHandle(folded: Boolean, solidSurface: Color, onToggle: () -> Unit) {
    val c = NanarDesign.colors
    val s = currentStrings
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 24.dp)
            .clickable(
                onClickLabel = if (folded) s.mapShowLegs else s.mapHideLegs,
                role = Role.Button,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 40.dp, height = 5.dp)
                .background(solidSurface, Capsule)
                .border(0.75.dp, c.hairline, Capsule),
        )
    }
}

@Composable
private fun FoldingLegs(folded: Boolean, content: @Composable () -> Unit) {
    val reduced = NanarDesign.reducedMotion
    AnimatedVisibility(
        visible = !folded,
        enter = expandVertically(NanarSprings.fluidMorph(reduced)) + fadeIn(NanarSprings.calm(reduced)),
        exit = shrinkVertically(NanarSprings.fluidMorph(reduced)) + fadeOut(NanarSprings.calm(reduced)),
    ) { content() }
}

@Composable
private fun Modifier.legStripFold(folded: Boolean, onFold: (Boolean) -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val threshold = with(LocalDensity.current) { FoldDistance.toPx() }
    val travelled = remember { floatArrayOf(0f) }
    val current = rememberUpdatedState(folded)
    val state = rememberDraggableState { travelled[0] += it }
    return draggable(
        state = state,
        orientation = Orientation.Vertical,
        onDragStarted = { travelled[0] = 0f },
        onDragStopped = { velocity ->
            val down = travelled[0] > threshold || velocity > FOLD_VELOCITY
            val up = travelled[0] < -threshold || velocity < -FOLD_VELOCITY
            val next = if (down) true else if (up) false else current.value
            if (next != current.value) {
                envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
                onFold(next)
            }
        },
    )
}
