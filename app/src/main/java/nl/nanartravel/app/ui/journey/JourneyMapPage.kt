package nl.nanartravel.app.ui.journey

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.CardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.nanarCardShape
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
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.util.hhmm

private val CompactLegStripHeight = 164.dp
private val TallLegStripHeight = 204.dp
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
    origin: Rect? = null,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val s = currentStrings
    val snapMotion = shouldSnapMotion()
    val pillBorderColor = if (isBlurred) {
        if (c.isDark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.12f)
    } else {
        c.hairline
    }
    val pillBorderWidth = if (isBlurred) 1.dp else 0.75.dp
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val segments = remember(journey) { routeSegments(journey) }
    var focusedLeg by remember { mutableStateOf(initialLegIndex) }
    var viewMode by remember { mutableStateOf(MapViewMode.OVERVIEW_2D) }
    var cameraRequest by remember { mutableIntStateOf(0) }
    var stripFolded by rememberSaveable { mutableStateOf(false) }
    val stripState = rememberLazyListState()
    val safeArea = WindowInsets.safeDrawing.asPaddingValues()
    val hasExternalNav = remember(journey) {
        journey.legs.any { !it.isTransit && it.to.location != null && it.from.location != it.to.location }
    }
    val expandedStripHeight = if (hasExternalNav) TallLegStripHeight else CompactLegStripHeight
    // GoogleMap draws outside Compose so backdrop blur cannot sample it; use opaque tinted solids.
    val solidSurface = c.sheetFallback

    LaunchedEffect(focusedLeg, snapMotion) {
        val index = focusedLeg ?: return@LaunchedEffect
        if (index !in journey.legs.indices) return@LaunchedEffect
        val info = stripState.layoutInfo
        val viewportWidth = info.viewportEndOffset - info.viewportStartOffset
        val cardWidth = info.visibleItemsInfo.firstOrNull { it.index == index }?.size
            ?: info.visibleItemsInfo.firstOrNull()?.size
            ?: 0
        val offset = planStripCenterOffsetPx(viewportWidth, cardWidth)
        if (snapMotion) stripState.scrollToItem(index, offset) else stripState.animateScrollToItem(index, offset)
    }

    val controlsReveal = remember { Animatable(if (snapMotion) 1f else 0f) }
    LaunchedEffect(snapMotion) {
        if (snapMotion) {
            controlsReveal.snapTo(1f)
        } else {
            kotlinx.coroutines.delay(45L)
            controlsReveal.animateTo(1f, NanarSprings.fluidMorph(designStyle))
        }
    }

    LiquidPage(onDismissRequest = onDismiss, paneTitle = s.mapTitle, origin = origin, hasPlatformMap = true) {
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
                    focusedPoint = focusedLeg?.let { journey.legs.getOrNull(it)?.from?.location },
                    cameraRequest = cameraRequest,
                    contentPadding = PaddingValues(
                        top = safeArea.calculateTopPadding() + 16.dp,
                        bottom = safeArea.calculateBottomPadding() +
                            if (stripFolded) FoldedStripHeight else expandedStripHeight,
                    ),
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = controlsReveal.value
                        alpha = p.coerceIn(0f, 1f)
                        translationY = (1f - p) * 24.dp.toPx()
                    }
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
                            .border(pillBorderWidth, pillBorderColor, Capsule),
                    )
                    LiquidSegmented(
                        options = MapViewMode.entries,
                        selected = viewMode,
                        label = { if (it == MapViewMode.CHASE_3D) s.mapChase3d else s.mapOverview2d },
                        onSelect = {
                            envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
                            viewMode = it
                            cameraRequest++
                        },
                        onReselect = { mode ->
                            envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
                            if (mode == MapViewMode.OVERVIEW_2D) focusedLeg = null
                            cameraRequest++
                        },
                        liquidState = null,
                        modifier = Modifier
                            .weight(1f)
                            .clip(Capsule)
                            .background(solidSurface, Capsule)
                            .border(0.75.dp, c.hairline, Capsule),
                    )
                    LiquidIconButton(
                        icon = Icons.Rounded.MyLocation,
                        contentDescription = s.showRouteOnMap,
                        onClick = {
                            envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
                            if (viewMode == MapViewMode.OVERVIEW_2D) focusedLeg = null
                            cameraRequest++
                        },
                        glass = false,
                        liquidState = null,
                        modifier = Modifier
                            .clip(Capsule)
                            .background(solidSurface, Capsule)
                            .border(pillBorderWidth, pillBorderColor, Capsule),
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
                                hasFocusedLeg = focusedLeg != null,
                                solidSurface = solidSurface,
                                onClick = {
                                    envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
                                    focusedLeg = if (focusedLeg == index) null else index
                                    cameraRequest++
                                },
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
    hasFocusedLeg: Boolean,
    solidSurface: Color,
    onClick: () -> Unit,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val s = currentStrings
    val snapMotion = shouldSnapMotion()
    val pillBorderColor = if (isBlurred) {
        if (c.isDark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.12f)
    } else {
        c.hairline
    }
    val pillBorderWidth = if (isBlurred) 1.dp else 0.75.dp
    val target = leg.to.location
    val cardColor by animateColorAsState(
        targetValue = if (focused) solidSurface else solidSurface.copy(alpha = 0.94f),
        animationSpec = NanarSprings.calm(designStyle, snapMotion),
        label = "legCardColor",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) c.signal else pillBorderColor,
        animationSpec = NanarSprings.calm(designStyle, snapMotion),
        label = "legCardBorderColor",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (focused) 1.5.dp else pillBorderWidth,
        animationSpec = NanarSprings.fluidMorph(designStyle, snapMotion),
        label = "legCardBorderWidth",
    )
    val iconTint by animateColorAsState(
        targetValue = if (focused) c.signal else c.textPrimary,
        animationSpec = NanarSprings.calm(designStyle, snapMotion),
        label = "legCardIconTint",
    )
    val targetScale = when {
        snapMotion -> 1f
        focused -> 1.02f
        hasFocusedLeg -> 0.985f
        else -> 1f
    }
    val focusScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = NanarSprings.fluidMorph(designStyle, snapMotion),
        label = "legCardScale",
    )
    LiquidCard(
        onClick = onClick,
        color = cardColor,
        modifier = Modifier
            .width(272.dp)
            .graphicsLayer {
                scaleX = focusScale
                scaleY = focusScale
            }
            .border(borderWidth, borderColor, nanarCardShape()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(modeIcon(leg.mode), contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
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
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val s = currentStrings
    val snapMotion = shouldSnapMotion()
    val pillBorderColor = if (isBlurred) {
        if (c.isDark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.12f)
    } else {
        c.hairline
    }
    val pillBorderWidth = if (isBlurred) 1.dp else 0.75.dp
    val interaction = remember { MutableInteractionSource() }
    val pillWidth by animateDpAsState(
        targetValue = if (folded) 52.dp else 40.dp,
        animationSpec = NanarSprings.fluidMorph(snapMotion),
        label = "legHandleWidth",
    )
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 24.dp)
            .tactile(interaction, TactileSize.Control, NanarHaptic.Press)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = if (folded) s.mapShowLegs else s.mapHideLegs,
                role = Role.Button,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = pillWidth, height = 5.dp)
                .background(solidSurface, Capsule)
                .border(0.75.dp, c.hairline, Capsule),
        )
    }
}

@Composable
private fun FoldingLegs(folded: Boolean, content: @Composable () -> Unit) {
    val snapMotion = shouldSnapMotion()
    AnimatedVisibility(
        visible = !folded,
        enter = expandVertically(NanarSprings.fluidMorph(snapMotion)) +
            slideInVertically(NanarSprings.fluidMorph(snapMotion)) { if (snapMotion) 0 else it / 3 } +
            fadeIn(NanarSprings.calm(snapMotion)),
        exit = shrinkVertically(NanarSprings.fluidMorph(snapMotion)) +
            slideOutVertically(NanarSprings.fluidMorph(snapMotion)) { if (snapMotion) 0 else it / 3 } +
            fadeOut(NanarSprings.calm(snapMotion)),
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
